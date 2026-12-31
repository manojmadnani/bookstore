import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi, beforeEach } from 'vitest'
import { api } from '../api/client'
import { AuthProvider } from '../auth/AuthContext'
import { saveSession } from '../auth/session'
import { CartProvider } from '../context/CartContext'
import { CartPage } from '../pages/CartPage'
import type { Book, Cart, User } from '../api/types'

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

const book2: Book = {
  id: 2,
  isbn: '9780000000002',
  title: 'The Path to Success',
  author: 'James Wright',
  description: 'Achieve your goals',
  brand: { id: 1, name: 'ABC' },
  categories: [{ id: 1, name: 'Self Help' }],
  language: 'English',
  format: 'PAPERBACK',
  price: 359.0,
  stock: 5,
  copiesSold: 80,
  deliveryDays: 2,
  estimatedDeliveryDate: '2026-07-21',
  launchDate: '2026-01-01',
}

const sampleCart: Cart = {
  items: [
    { id: 10, book: book1, quantity: 1, lineTotal: 149.0 },
    { id: 11, book: book2, quantity: 1, lineTotal: 359.0 },
  ],
  subtotal: 508.0,
}

describe('CartPage Totals & Server Quoting', () => {
  beforeEach(() => {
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
  })

  it('renders grand totals directly from server quote', async () => {
    vi.mocked(api.quoteCheckout).mockResolvedValueOnce({
      items: sampleCart.items,
      subtotal: 508.0,
      taxRate: 0.12,
      tax: 60.96,
      deliveryCharge: 0.0,
      couponCode: null,
      discount: 0.0,
      pointsUsed: 0,
      total: 568.96,
      giftPointsAvailable: 100,
      estimatedDeliveryDate: '2026-07-21',
    })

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
      expect(screen.getAllByText('Joy of Minimalism')[0]).toBeInTheDocument()
      expect(screen.getAllByText('The Path to Success')[0]).toBeInTheDocument()
    })

    // Check that Grand Total displays server returned amounts
    expect(screen.getByText('₹508.00')).toBeInTheDocument()
    expect(screen.getByText('₹60.96')).toBeInTheDocument()
    expect(screen.getByText('Free')).toBeInTheDocument()
    expect(screen.getByText('₹568.96')).toBeInTheDocument()
  })

  it('applies coupon and updates totals with server discount and new total', async () => {
    const user = userEvent.setup()

    vi.mocked(api.quoteCheckout)
      .mockResolvedValueOnce({
        items: sampleCart.items,
        subtotal: 508.0,
        taxRate: 0.12,
        tax: 60.96,
        deliveryCharge: 0.0,
        couponCode: null,
        discount: 0.0,
        pointsUsed: 0,
        total: 568.96,
        giftPointsAvailable: 100,
        estimatedDeliveryDate: '2026-07-21',
      })
      .mockResolvedValueOnce({
        items: sampleCart.items,
        subtotal: 508.0,
        taxRate: 0.12,
        tax: 60.96,
        deliveryCharge: 0.0,
        couponCode: 'BOOK100',
        discount: 100.0,
        pointsUsed: 0,
        total: 468.96,
        giftPointsAvailable: 100,
        estimatedDeliveryDate: '2026-07-21',
      })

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
      expect(screen.getByText('₹568.96')).toBeInTheDocument()
    })

    const couponInput = screen.getByPlaceholderText(/apply coupon/i)
    await user.type(couponInput, 'BOOK100')
    await user.click(screen.getByRole('button', { name: /^apply$/i }))

    await waitFor(() => {
      expect(api.quoteCheckout).toHaveBeenCalledWith(
        expect.objectContaining({ couponCode: 'BOOK100' }),
      )
      expect(screen.getByText('−₹100.00')).toBeInTheDocument()
      expect(screen.getByText('₹468.96')).toBeInTheDocument()
    })
  })
})
