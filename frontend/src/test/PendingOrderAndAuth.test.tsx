import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi, beforeEach } from 'vitest'
import { api, ApiError } from '../api/client'
import { AuthProvider } from '../auth/AuthContext'
import { getToken, saveSession } from '../auth/session'
import { CartProvider } from '../context/CartContext'
import { CartPage } from '../pages/CartPage'
import type { Book, Cart, Order, User } from '../api/types'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    api: {
      ...actual.api,
      getCart: vi.fn(),
      listAddresses: vi.fn(),
      quoteCheckout: vi.fn(),
      createOrder: vi.fn(),
      getOrder: vi.fn(),
    },
  }
})

const dummyUser: User = {
  id: 1,
  firstName: 'Asha',
  lastName: 'Rao',
  email: 'asha@example.com',
  role: 'CUSTOMER',
  giftPoints: 100,
  createdAt: '2026-01-01T00:00:00Z',
}

const book1: Book = {
  id: 1,
  isbn: '9780000000001',
  title: 'Joy of Minimalism',
  author: 'Daniel Reed',
  description: 'Declutter your life',
  brand: { id: 1, name: 'ABC' },
  categories: [{ id: 1, name: 'Self Help' }],
  language: 'English',
  format: 'PAPERBACK',
  price: 149.0,
  stock: 10,
  copiesSold: 50,
  deliveryDays: 3,
  estimatedDeliveryDate: '2026-07-21',
  launchDate: '2026-01-01',
}

const sampleCart: Cart = {
  items: [{ id: 10, book: book1, quantity: 1, lineTotal: 149.0 }],
  subtotal: 149.0,
}

const sampleOrder: Order = {
  id: 42,
  status: 'PENDING_PAYMENT',
  shippingAddress: {
    firstName: 'Asha',
    lastName: 'Rao',
    email: 'asha@example.com',
    phone: '+919876543210',
    addressLine: '123 Main St',
    city: 'Bengaluru',
    state: 'Karnataka',
    country: 'India',
    pinCode: '560001',
  },
  items: [
    {
      bookId: 1,
      title: 'Joy of Minimalism',
      unitPrice: 149.0,
      quantity: 1,
      lineTotal: 149.0,
    },
  ],
  subtotal: 149.0,
  tax: 17.88,
  deliveryCharge: 0.0,
  couponCode: null,
  discount: 0.0,
  pointsUsed: 0,
  total: 166.88,
  estimatedDeliveryDate: '2026-07-21',
  createdAt: '2026-01-01T12:00:00Z',
  confirmedAt: null,
  cancelledAt: null,
}

describe('Pending Order Reuse, Double-click, and Expired Token', () => {
  beforeEach(() => {
    sessionStorage.clear()
    saveSession('valid-token', dummyUser)
    vi.mocked(api.getCart).mockResolvedValue(sampleCart)
    vi.mocked(api.listAddresses).mockResolvedValue([
      {
        id: 1,
        firstName: 'Asha',
        lastName: 'Rao',
        email: 'asha@example.com',
        phoneCountryCode: '+91',
        phoneNumber: '9876543210',
        addressLine: '123 Main Street',
        city: 'Bengaluru',
        state: 'Karnataka',
        country: 'India',
        pinCode: '560001',
      },
    ])
    vi.mocked(api.quoteCheckout).mockResolvedValue({
      items: sampleCart.items,
      subtotal: 149.0,
      taxRate: 0.12,
      tax: 17.88,
      deliveryCharge: 0.0,
      couponCode: null,
      discount: 0.0,
      pointsUsed: 0,
      total: 166.88,
      giftPointsAvailable: 100,
      estimatedDeliveryDate: '2026-07-21',
    })
    vi.mocked(api.createOrder).mockResolvedValue(sampleOrder)
    vi.mocked(api.getOrder).mockResolvedValue(sampleOrder)
  })

  it('reuses existing unpaid order when clicking Pay Now, closing, and clicking Pay Now again', async () => {
    const user = userEvent.setup()

    render(
      <MemoryRouter>
        <AuthProvider>
          <CartProvider>
            <CartPage />
          </CartProvider>
        </AuthProvider>
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /pay now/i })).toBeInTheDocument()
    })

    // Click Pay Now first time -> creates order 42
    await user.click(screen.getByRole('button', { name: /pay now/i }))

    await waitFor(() => {
      expect(api.createOrder).toHaveBeenCalledTimes(1)
      expect(screen.getByText(/complete payment/i)).toBeInTheDocument()
    })

    // Close the payment window without paying
    const cancelBtn = screen.getByRole('button', { name: /cancel/i })
    await user.click(cancelBtn)

    // Should show notice that order is saved in My Orders and can be paid later
    await waitFor(() => {
      expect(screen.getByText(/saved in my orders and you can pay later/i)).toBeInTheDocument()
    })

    // Click Pay Now second time without changes
    const payNowBtn = screen.getByRole('button', { name: /pay now/i })
    await user.click(payNowBtn)

    await waitFor(() => {
      // Must check with server that order 42 is still waiting for payment
      expect(api.getOrder).toHaveBeenCalledWith(42)
      // Must NOT create a second order
      expect(api.createOrder).toHaveBeenCalledTimes(1)
      // Payment modal reopens for order 42
      expect(screen.getByText(/complete payment/i)).toBeInTheDocument()
    })
  })

  it('creates a new order when cart or coupon or points changed', async () => {
    const user = userEvent.setup()

    render(
      <MemoryRouter>
        <AuthProvider>
          <CartProvider>
            <CartPage />
          </CartProvider>
        </AuthProvider>
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /pay now/i })).toBeInTheDocument()
    })

    // Click Pay Now first time
    await user.click(screen.getByRole('button', { name: /pay now/i }))
    await waitFor(() => expect(api.createOrder).toHaveBeenCalledTimes(1))

    // Close payment window
    await user.click(screen.getByRole('button', { name: /cancel/i }))

    // Now change coupon
    const couponInput = screen.getByPlaceholderText(/apply coupon/i)
    await user.type(couponInput, 'BOOK100')
    await user.click(screen.getByRole('button', { name: /^apply$/i }))

    const newOrder: Order = { ...sampleOrder, id: 43, couponCode: 'BOOK100' }
    vi.mocked(api.createOrder).mockResolvedValueOnce(newOrder)

    // Click Pay Now again after change
    await user.click(screen.getByRole('button', { name: /pay now/i }))

    await waitFor(() => {
      // Because state changed, it must create a new order
      expect(api.createOrder).toHaveBeenCalledTimes(2)
      expect(api.createOrder).toHaveBeenLastCalledWith(
        expect.objectContaining({ couponCode: 'BOOK100' }),
      )
    })
  })

  it('prevents double-click from creating two orders', async () => {
    let resolveOrder: (order: Order) => void
    const delayedOrderPromise = new Promise<Order>((resolve) => {
      resolveOrder = resolve
    })
    vi.mocked(api.createOrder).mockReturnValueOnce(delayedOrderPromise)

    render(
      <MemoryRouter>
        <AuthProvider>
          <CartProvider>
            <CartPage />
          </CartProvider>
        </AuthProvider>
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /pay now/i })).toBeInTheDocument()
    })

    const payBtn = screen.getByRole('button', { name: /pay now/i })
    // Rapid clicks
    act(() => {
      payBtn.click()
      payBtn.click()
      payBtn.click()
    })

    expect(api.createOrder).toHaveBeenCalledTimes(1)

    // Resolve the order once, outside waitFor (waitFor may run its callback many times)
    await act(async () => {
      resolveOrder!(sampleOrder)
    })
    await waitFor(() => {
      expect(screen.getByText(/complete payment/i)).toBeInTheDocument()
    })

    // At the end: still only one order was created
    expect(api.createOrder).toHaveBeenCalledTimes(1)
  })

  it('clears expired token and prompts user to sign in again on 401', async () => {
    vi.mocked(api.getCart).mockRejectedValueOnce(
      new ApiError(401, 'UNAUTHORIZED', 'Sign in to continue.'),
    )

    render(
      <MemoryRouter>
        <AuthProvider>
          <CartProvider>
            <CartPage />
          </CartProvider>
        </AuthProvider>
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText(/sign in to view your cart/i)).toBeInTheDocument()
      expect(getToken()).toBeNull()
    })
  })
})
