import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api/client'
import { AuthProvider } from '../auth/AuthContext'
import { getStoredUser, saveSession } from '../auth/session'
import { Header } from '../components/Header'
import { CartProvider } from '../context/CartContext'
import { CartPage } from '../pages/CartPage'
import { OrdersPage } from '../pages/OrdersPage'
import { formatDeliveryDate, formatPrice } from '../lib/format'
import type { Address, Book, Cart, Order, OrderPage, PaymentResult, Quote, User } from '../api/types'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    api: {
      ...actual.api,
      getCart: vi.fn(),
      updateCartItem: vi.fn(),
      deleteCartItem: vi.fn(),
      listAddresses: vi.fn(),
      quoteCheckout: vi.fn(),
      createOrder: vi.fn(),
      getOrder: vi.fn(),
      payOrder: vi.fn(),
      listOrders: vi.fn(),
      cancelOrder: vi.fn(),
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

function makeBook(id: number, title: string, price: number): Book {
  return {
    id,
    isbn: `97800000000${id.toString().padStart(2, '0')}`,
    title,
    author: 'An Author',
    description: 'A description',
    brand: { id: 1, name: 'ABC' },
    categories: [{ id: 1, name: 'Self Help' }],
    language: 'English',
    format: 'PAPERBACK',
    price,
    stock: 10,
    copiesSold: 50,
    deliveryDays: 3,
    estimatedDeliveryDate: '2026-07-21',
    launchDate: '2026-01-01',
  }
}

const sampleCart: Cart = {
  items: [
    { id: 10, book: makeBook(1, 'Joy of Minimalism', 149), quantity: 1, lineTotal: 149 },
    { id: 11, book: makeBook(2, 'The Path to Success', 359), quantity: 1, lineTotal: 359 },
  ],
  subtotal: 508,
}

const emptyCart: Cart = { items: [], subtotal: 0 }

const address: Address = {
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
}

function quote(total: number, extra: Partial<Quote> = {}): Quote {
  return {
    items: sampleCart.items,
    subtotal: 508,
    taxRate: 0.12,
    tax: 60.96,
    deliveryCharge: 0,
    couponCode: null,
    discount: 0,
    pointsUsed: 0,
    total,
    giftPointsAvailable: 100,
    estimatedDeliveryDate: '2026-07-21',
    ...extra,
  }
}

function order(extra: Partial<Order> = {}): Order {
  return {
    id: 42,
    status: 'PENDING_PAYMENT',
    shippingAddress: {
      firstName: 'Asha',
      lastName: 'Rao',
      email: 'asha@example.com',
      phone: '+919876543210',
      addressLine: '123 Main Street',
      city: 'Bengaluru',
      state: 'Karnataka',
      country: 'India',
      pinCode: '560001',
    },
    items: [{ bookId: 1, title: 'Joy of Minimalism', unitPrice: 149, quantity: 1, lineTotal: 149 }],
    subtotal: 149,
    tax: 17.88,
    deliveryCharge: 0,
    couponCode: null,
    discount: 0,
    pointsUsed: 0,
    total: 166.88,
    estimatedDeliveryDate: '2026-07-21',
    createdAt: '2026-01-01T12:00:00Z',
    confirmedAt: null,
    cancelledAt: null,
    ...extra,
  }
}

/** A promise that is settled by the test, to control the order in which the answers arrive. */
function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function renderCart() {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <CartProvider>
          <Header />
          <CartPage />
        </CartProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function renderOrders() {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <CartProvider>
          <Header />
          <OrdersPage />
        </CartProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function waitForPayNowEnabled() {
  await waitFor(() => expect(screen.getByRole('button', { name: /pay now/i })).toBeEnabled())
}

/** Opens the user menu (if it is not open) and returns the gift points line. */
async function menuText(user: ReturnType<typeof userEvent.setup>) {
  if (!screen.queryByText(/gift points: \d+/i)) {
    await user.click(screen.getByRole('button', { name: /user menu for asha/i }))
  }
  return screen.getByText(/gift points: \d+/i).textContent
}

beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
  saveSession('valid-token', dummyUser)
  vi.mocked(api.getCart).mockResolvedValue(sampleCart)
  vi.mocked(api.listAddresses).mockResolvedValue([address])
  vi.mocked(api.quoteCheckout).mockResolvedValue(quote(568.96))
})

describe('1. A wrong coupon or too many gift points do not lock the checkout', () => {
  it('keeps the coupon box, Remove and Pay Now, shows the error, and lets the customer remove the coupon', async () => {
    const user = userEvent.setup()
    vi.mocked(api.quoteCheckout).mockImplementation(async (body) => {
      if (body?.couponCode === 'WRONG') {
        throw new ApiError(400, 'INVALID_COUPON', 'This coupon is not valid or has expired.')
      }
      return quote(568.96)
    })
    renderCart()
    await waitForPayNowEnabled()

    await user.type(screen.getByPlaceholderText(/apply coupon/i), 'wrong')
    await user.click(screen.getByRole('button', { name: /^apply$/i }))

    // The server's message is shown ...
    expect(await screen.findByText('This coupon is not valid or has expired.')).toBeInTheDocument()
    // ... the coupon box and its Remove button are still there ...
    const couponForm = screen.getByPlaceholderText(/apply coupon/i).closest('form') as HTMLElement
    const removeCoupon = within(couponForm).getByRole('button', { name: /^remove$/i })
    // ... and Pay Now is still there, but switched off (there is no valid total to pay)
    expect(screen.getByRole('button', { name: /pay now/i })).toBeDisabled()

    await user.click(removeCoupon)

    await waitForPayNowEnabled()
    expect(screen.queryByText('This coupon is not valid or has expired.')).not.toBeInTheDocument()
    expect(screen.getByText('₹568.96')).toBeInTheDocument()
    expect(screen.getByPlaceholderText(/apply coupon/i)).toBeEnabled()
  })

  it('lets the customer correct or remove gift points that are too many', async () => {
    const user = userEvent.setup()
    // The page thinks the customer has 100 points (so the input accepts up to 100), but the server says 50,
    // for example because 50 points were used in another window.
    vi.mocked(api.quoteCheckout).mockImplementation(async (body) => {
      if ((body?.pointsToUse ?? 0) > 50) {
        throw new ApiError(400, 'INSUFFICIENT_GIFT_POINTS', 'You have only 50 gift points.')
      }
      return quote(568.96 - (body?.pointsToUse ?? 0), { pointsUsed: body?.pointsToUse ?? 0 })
    })
    renderCart()
    await waitForPayNowEnabled()

    // Too many for the server
    await user.type(screen.getByPlaceholderText(/gift points/i), '70')
    await user.click(screen.getByRole('button', { name: /use points/i }))

    expect(await screen.findByText('You have only 50 gift points.')).toBeInTheDocument()
    expect(screen.getByPlaceholderText(/gift points/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /remove points/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /pay now/i })).toBeDisabled()

    // Correct the number
    await user.clear(screen.getByPlaceholderText(/gift points/i))
    await user.type(screen.getByPlaceholderText(/gift points/i), '50')
    await user.click(screen.getByRole('button', { name: /use points/i }))
    await waitForPayNowEnabled()
    expect(screen.queryByText('You have only 50 gift points.')).not.toBeInTheDocument()
    expect(screen.getByText('₹518.96')).toBeInTheDocument()

    // Too many again, then remove the points
    await user.clear(screen.getByPlaceholderText(/gift points/i))
    await user.type(screen.getByPlaceholderText(/gift points/i), '90')
    await user.click(screen.getByRole('button', { name: /use points/i }))
    expect(await screen.findByText('You have only 50 gift points.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /remove points/i }))
    await waitForPayNowEnabled()
    expect(screen.getByText('₹568.96')).toBeInTheDocument()
  })
})

describe('2. An old quote answer does not replace a newer one', () => {
  it('ignores a slow answer that arrives after a newer request was answered', async () => {
    const user = userEvent.setup()
    const slow = deferred<Quote>()
    vi.mocked(api.quoteCheckout)
      .mockResolvedValueOnce(quote(568.96)) // the cart opens
      .mockReturnValueOnce(slow.promise) // coupon FIRST: the answer is slow
      .mockResolvedValueOnce(quote(570)) // coupon removed: answered at once
    renderCart()
    await waitForPayNowEnabled()

    await user.type(screen.getByPlaceholderText(/apply coupon/i), 'first')
    await user.click(screen.getByRole('button', { name: /^apply$/i }))
    const couponForm = screen.getByPlaceholderText(/apply coupon/i).closest('form') as HTMLElement
    await user.click(within(couponForm).getByRole('button', { name: /^remove$/i }))
    await waitFor(() => expect(screen.getByText('₹570.00')).toBeInTheDocument())

    // The old answer (with a discount) arrives last
    await act(async () => {
      slow.resolve(quote(468.96, { couponCode: 'FIRST', discount: 100 }))
    })

    expect(api.quoteCheckout).toHaveBeenCalledTimes(3)
    expect(screen.getByText('₹570.00')).toBeInTheDocument()
    expect(screen.queryByText('₹468.96')).not.toBeInTheDocument()
    expect(screen.queryByText('−₹100.00')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /pay now/i })).toBeEnabled()
  })

  it('ignores a slow error that arrives after a newer request was answered', async () => {
    const user = userEvent.setup()
    const slow = deferred<Quote>()
    vi.mocked(api.quoteCheckout)
      .mockResolvedValueOnce(quote(568.96))
      .mockReturnValueOnce(slow.promise)
      .mockResolvedValueOnce(quote(570))
    renderCart()
    await waitForPayNowEnabled()

    await user.type(screen.getByPlaceholderText(/apply coupon/i), 'first')
    await user.click(screen.getByRole('button', { name: /^apply$/i }))
    const couponForm = screen.getByPlaceholderText(/apply coupon/i).closest('form') as HTMLElement
    await user.click(within(couponForm).getByRole('button', { name: /^remove$/i }))
    await waitFor(() => expect(screen.getByText('₹570.00')).toBeInTheDocument())

    await act(async () => {
      slow.reject(new ApiError(400, 'INVALID_COUPON', 'This coupon is not valid or has expired.'))
    })

    expect(screen.queryByText('This coupon is not valid or has expired.')).not.toBeInTheDocument()
    expect(screen.getByText('₹570.00')).toBeInTheDocument()
  })
})

describe('3. Changing the quantity or removing a book can fail', () => {
  it('shows the server message and keeps the buttons of that book off while the request runs', async () => {
    const user = userEvent.setup()
    const pending = deferred<never>()
    vi.mocked(api.updateCartItem).mockReturnValueOnce(pending.promise)
    renderCart()
    await waitForPayNowEnabled()

    const [firstPlus, secondPlus] = screen.getAllByRole('button', { name: /increase quantity/i })
    await user.click(firstPlus)

    // While the request runs, all three buttons of the first book are off; the second book is not affected
    const firstCard = firstPlus.closest('article') as HTMLElement
    for (const button of within(firstCard).getAllByRole('button')) {
      expect(button).toBeDisabled()
    }
    expect(secondPlus).toBeEnabled()

    await act(async () => {
      pending.reject(new ApiError(409, 'INSUFFICIENT_STOCK', 'Only 10 copies are in stock.'))
    })

    expect(await within(firstCard).findByText('Only 10 copies are in stock.')).toBeInTheDocument()
    for (const button of within(firstCard).getAllByRole('button')) {
      expect(button).toBeEnabled()
    }
    // No other book shows the message
    const secondCard = secondPlus.closest('article') as HTMLElement
    expect(within(secondCard).queryByText('Only 10 copies are in stock.')).not.toBeInTheDocument()
  })

  it('shows the server message when removing a book fails, and clears it on the next try', async () => {
    const user = userEvent.setup()
    vi.mocked(api.deleteCartItem)
      .mockRejectedValueOnce(new ApiError(404, 'CART_ITEM_NOT_FOUND', 'No cart line with this id.'))
      .mockResolvedValueOnce(undefined)
    renderCart()
    await waitForPayNowEnabled()

    const [firstRemove] = screen.getAllByRole('button', { name: /^remove$/i })
    const firstCard = firstRemove.closest('article') as HTMLElement
    await user.click(firstRemove)
    expect(await within(firstCard).findByText('No cart line with this id.')).toBeInTheDocument()

    await user.click(within(firstCard).getByRole('button', { name: /^remove$/i }))
    await waitFor(() => expect(api.deleteCartItem).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(within(firstCard).queryByText('No cart line with this id.')).not.toBeInTheDocument())
  })
})

describe('4. Saved addresses fail to load', () => {
  it('shows an error with Retry, not the empty address form, and Retry loads the addresses', async () => {
    const user = userEvent.setup()
    vi.mocked(api.listAddresses)
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', 'Something went wrong. Please try again later.'))
      .mockResolvedValueOnce([address])
    renderCart()

    expect(await screen.findByText('Something went wrong. Please try again later.')).toBeInTheDocument()
    // No empty address form, and no way to pay without an address
    expect(screen.queryByLabelText(/first name/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /save address/i })).not.toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('₹568.96')).toBeInTheDocument())
    expect(screen.getByRole('button', { name: /pay now/i })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: /try again/i }))

    expect(await screen.findByLabelText(/select delivery address/i)).toBeInTheDocument()
    expect(screen.queryByText('Something went wrong. Please try again later.')).not.toBeInTheDocument()
    expect(api.listAddresses).toHaveBeenCalledTimes(2)
    expect(screen.getByRole('button', { name: /pay now/i })).toBeEnabled()
  })

  it('still shows the form for a customer who really has no saved address', async () => {
    vi.mocked(api.listAddresses).mockResolvedValue([])
    renderCart()

    expect(await screen.findByLabelText(/first name/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /try again/i })).not.toBeInTheDocument()
  })
})

describe('5. The gift points in the user menu are right after payment, cancel and a page reload', () => {
  it('shows the lower balance after a payment, and keeps it after a reload', async () => {
    const user = userEvent.setup()
    vi.mocked(api.getCart).mockResolvedValueOnce(sampleCart).mockResolvedValue(emptyCart)
    vi.mocked(api.quoteCheckout).mockResolvedValue(quote(526.96, { pointsUsed: 40 }))
    vi.mocked(api.createOrder).mockResolvedValue(order({ pointsUsed: 40 }))
    const paid: PaymentResult = {
      payment: {
        id: 7,
        orderId: 42,
        method: 'CREDIT_CARD',
        status: 'SUCCESS',
        amount: 126.88,
        reference: 'PAY-1',
        createdAt: '2026-01-01T12:05:00Z',
        refundedAt: null,
      },
      order: order({ status: 'CONFIRMED', pointsUsed: 40, confirmedAt: '2026-01-01T12:05:00Z' }),
    }
    vi.mocked(api.payOrder).mockResolvedValue(paid)
    const view = renderCart()
    await waitForPayNowEnabled()
    expect(await menuText(user)).toBe('Gift Points: 100')

    await user.type(screen.getByPlaceholderText(/gift points/i), '40')
    await user.click(screen.getByRole('button', { name: /use points/i }))
    await waitFor(() => expect(api.quoteCheckout).toHaveBeenLastCalledWith(expect.objectContaining({ pointsToUse: 40 })))
    await waitForPayNowEnabled()
    await user.click(screen.getByRole('button', { name: /pay now/i }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: /pay now/i }))

    await waitFor(() => expect(getStoredUser()?.giftPoints).toBe(60))
    expect(await menuText(user)).toBe('Gift Points: 60')

    // A page reload: a new app reads the stored user
    view.unmount()
    vi.mocked(api.getCart).mockResolvedValue(emptyCart)
    renderCart()
    expect(await menuText(user)).toBe('Gift Points: 60')
  })

  it('shows the higher balance after a cancel, and keeps it after a reload', async () => {
    const user = userEvent.setup()
    saveSession('valid-token', { ...dummyUser, giftPoints: 60 })
    vi.mocked(api.getCart).mockResolvedValue(emptyCart)
    const confirmed = order({ status: 'CONFIRMED', pointsUsed: 40, confirmedAt: new Date().toISOString() })
    const page: OrderPage = { items: [confirmed], page: 1, size: 10, totalItems: 1, totalPages: 1 }
    vi.mocked(api.listOrders).mockResolvedValue(page)
    vi.mocked(api.cancelOrder).mockResolvedValue({ ...confirmed, status: 'CANCELLED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const view = renderOrders()

    expect(await menuText(user)).toBe('Gift Points: 60')
    await user.click(await screen.findByRole('button', { name: /cancel order/i }))

    await waitFor(() => expect(getStoredUser()?.giftPoints).toBe(100))
    expect(await menuText(user)).toBe('Gift Points: 100')
    // The orders were loaded once at the start and once after the cancel, not again for the new balance
    expect(api.listOrders).toHaveBeenCalledTimes(2)

    view.unmount()
    renderOrders()
    expect(await menuText(user)).toBe('Gift Points: 100')
  })

  it('takes the balance from the server quote when the stored one is old', async () => {
    const user = userEvent.setup()
    vi.mocked(api.quoteCheckout).mockResolvedValue(quote(568.96, { giftPointsAvailable: 55 }))
    renderCart()
    await waitForPayNowEnabled()

    await waitFor(() => expect(getStoredUser()?.giftPoints).toBe(55))
    expect(await menuText(user)).toBe('Gift Points: 55')
    // Updating the balance did not ask the server for a new cart or a new quote
    expect(api.getCart).toHaveBeenCalledTimes(1)
    expect(api.quoteCheckout).toHaveBeenCalledTimes(1)
  })
})

describe('6. The confirmation screen stays after a payment, even when the cart becomes empty', () => {
  const paidOrder = order({ status: 'CONFIRMED', confirmedAt: '2026-01-01T12:05:00Z' })
  const paid: PaymentResult = {
    payment: {
      id: 7,
      orderId: 42,
      method: 'CREDIT_CARD',
      status: 'SUCCESS',
      amount: paidOrder.total,
      reference: 'PAY-1',
      createdAt: '2026-01-01T12:05:00Z',
      refundedAt: null,
    },
    order: paidOrder,
  }

  async function expectConfirmation() {
    const heading = await screen.findByRole('heading', { name: /your purchase of the following reads is successful/i })
    const dialog = heading.closest('[role="dialog"]') as HTMLElement
    expect(within(dialog).getByText('Joy of Minimalism', { selector: 'h3' })).toBeInTheDocument()
    expect(within(dialog).getByText(formatPrice(paidOrder.total))).toBeInTheDocument()
    expect(within(dialog).getAllByText(formatDeliveryDate(paidOrder.estimatedDeliveryDate)).length).toBeGreaterThan(0)
    return dialog
  }

  it('shows the books, total and delivery date from the cart page, and keeps them until Continue your Shopping', async () => {
    const user = userEvent.setup()
    vi.mocked(api.getCart).mockResolvedValueOnce(sampleCart).mockResolvedValue(emptyCart)
    vi.mocked(api.createOrder).mockResolvedValue(order())
    vi.mocked(api.payOrder).mockResolvedValue(paid)
    renderCart()
    await waitForPayNowEnabled()
    await user.click(screen.getByRole('button', { name: /pay now/i }))
    const paymentDialog = await screen.findByRole('dialog')
    await user.click(within(paymentDialog).getByRole('button', { name: /pay now/i }))

    // The cart is empty now, but the confirmation is on the screen
    const dialog = await expectConfirmation()
    await waitFor(() => expect(api.getCart).toHaveBeenCalledTimes(2))
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(dialog).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /your purchase of the following reads is successful/i })).toBeInTheDocument()

    // Only the button closes it; then the cart page shows the empty message
    await user.click(within(dialog).getByRole('link', { name: /continue your shopping/i }))
    await waitFor(() => expect(screen.queryByRole('heading', { name: /your purchase/i })).not.toBeInTheDocument())
    expect(screen.getByText('Your cart is empty.')).toBeInTheDocument()
  })

  it('shows it also when the cart could not be read again after the payment', async () => {
    const user = userEvent.setup()
    vi.mocked(api.getCart)
      .mockResolvedValueOnce(sampleCart)
      .mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', 'Something went wrong. Please try again later.'))
    vi.mocked(api.createOrder).mockResolvedValue(order())
    vi.mocked(api.payOrder).mockResolvedValue(paid)
    renderCart()
    await waitForPayNowEnabled()
    await user.click(screen.getByRole('button', { name: /pay now/i }))
    const paymentDialog = await screen.findByRole('dialog')
    await user.click(within(paymentDialog).getByRole('button', { name: /pay now/i }))

    await expectConfirmation()
  })

  it('shows it from Continue to Pay in My Orders, and keeps it until Continue your Shopping', async () => {
    const user = userEvent.setup()
    vi.mocked(api.getCart).mockResolvedValue(emptyCart)
    const pending: OrderPage = { items: [order()], page: 1, size: 10, totalItems: 1, totalPages: 1 }
    const done: OrderPage = { items: [paidOrder], page: 1, size: 10, totalItems: 1, totalPages: 1 }
    vi.mocked(api.listOrders).mockResolvedValueOnce(pending).mockResolvedValue(done)
    vi.mocked(api.payOrder).mockResolvedValue(paid)
    renderOrders()

    await user.click(await screen.findByRole('button', { name: /continue to pay/i }))
    const paymentDialog = await screen.findByRole('dialog')
    await user.click(within(paymentDialog).getByRole('button', { name: /pay now/i }))

    const dialog = await expectConfirmation()
    await waitFor(() => expect(api.listOrders).toHaveBeenCalledTimes(2))
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(dialog).toBeInTheDocument()

    await user.click(within(dialog).getByRole('link', { name: /continue your shopping/i }))
    await waitFor(() => expect(screen.queryByRole('heading', { name: /your purchase/i })).not.toBeInTheDocument())
  })
})
