// The only place that talks to the backend. All paths are relative to /api (see docs/openapi.yaml).
import { clearSession, getToken } from '../auth/session'
import type {
  Address,
  AddressInput,
  ApiErrorDetail,
  Book,
  BookPage,
  BookSearch,
  Brand,
  BuyAgainResult,
  Cart,
  CartItem,
  Category,
  LoginRequest,
  LoginResponse,
  Order,
  OrderCreate,
  OrderPage,
  PaymentRequest,
  PaymentResult,
  Quote,
  QuoteRequest,
  RegisterRequest,
  User,
} from './types'

export const SIGNED_OUT_EVENT = 'bookworm:signed-out'

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: ApiErrorDetail[]

  constructor(status: number, code: string, message: string, details: ApiErrorDetail[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

type Query = Record<string, string | number | undefined>

function toQuery(params: Query): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== '') search.set(key, String(value))
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

async function request<T>(
  method: string,
  path: string,
  options: { body?: unknown; query?: Query; signal?: AbortSignal } = {},
): Promise<T> {
  const token = getToken()
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (token) headers['Authorization'] = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(`/api${path}${toQuery(options.query ?? {})}`, {
      method,
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: options.signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new ApiError(0, 'NETWORK_ERROR', 'Cannot reach the server. Check your connection and try again.')
  }

  if (!response.ok) {
    let code = 'UNKNOWN_ERROR'
    let message = 'Something went wrong. Please try again.'
    let details: ApiErrorDetail[] = []
    try {
      const data = await response.json()
      code = data.code ?? code
      message = data.message ?? message
      details = data.details ?? []
    } catch {
      // The body was not JSON; keep the general message.
    }
    // A stored token that the server no longer accepts: forget it.
    if (response.status === 401 && token) {
      clearSession()
      window.dispatchEvent(new Event(SIGNED_OUT_EVENT))
    }
    throw new ApiError(response.status, code, message, details)
  }

  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export const api = {
  // Auth
  register: (body: RegisterRequest) => request<User>('POST', '/auth/register', { body }),
  login: (body: LoginRequest) => request<LoginResponse>('POST', '/auth/login', { body }),
  logout: () => request<void>('POST', '/auth/logout'),

  // Catalogue
  listCategories: (signal?: AbortSignal) => request<Category[]>('GET', '/categories', { signal }),
  listBrands: (signal?: AbortSignal) => request<Brand[]>('GET', '/brands', { signal }),

  // Books
  searchBooks: (search: BookSearch, signal?: AbortSignal) =>
    request<BookPage>('GET', '/books', { query: { ...search }, signal }),
  listBestsellers: (size: number, signal?: AbortSignal) =>
    request<BookPage>('GET', '/books/bestsellers', { query: { size }, signal }),
  listNewLaunches: (size: number, signal?: AbortSignal) =>
    request<BookPage>('GET', '/books/new-launches', { query: { size }, signal }),
  listRecommendations: (size: number, signal?: AbortSignal) =>
    request<BookPage>('GET', '/recommendations', { query: { size }, signal }),
  getBook: (id: number, signal?: AbortSignal) => request<Book>('GET', `/books/${id}`, { signal }),
  listRelatedBooks: (id: number, size: number, signal?: AbortSignal) =>
    request<BookPage>('GET', `/books/${id}/related`, { query: { size }, signal }),

  // Cart
  getCart: (signal?: AbortSignal) => request<Cart>('GET', '/cart', { signal }),
  addCartItem: (bookId: number, quantity: number) =>
    request<CartItem>('POST', '/cart/items', { body: { bookId, quantity } }),
  updateCartItem: (id: number, quantity: number) =>
    request<CartItem>('PUT', `/cart/items/${id}`, { body: { quantity } }),
  deleteCartItem: (id: number) => request<void>('DELETE', `/cart/items/${id}`),

  // Addresses
  listAddresses: (signal?: AbortSignal) => request<Address[]>('GET', '/addresses', { signal }),
  createAddress: (body: AddressInput) => request<Address>('POST', '/addresses', { body }),
  updateAddress: (id: number, body: AddressInput) => request<Address>('PUT', `/addresses/${id}`, { body }),
  deleteAddress: (id: number) => request<void>('DELETE', `/addresses/${id}`),

  // Checkout
  quoteCheckout: (body?: QuoteRequest, signal?: AbortSignal) =>
    request<Quote>('POST', '/checkout/quote', { body: body ?? {}, signal }),

  // Orders
  createOrder: (body: OrderCreate) => request<Order>('POST', '/orders', { body }),
  listOrders: (page = 1, size = 10, signal?: AbortSignal) =>
    request<OrderPage>('GET', '/orders', { query: { page, size }, signal }),
  getOrder: (id: number, signal?: AbortSignal) => request<Order>('GET', `/orders/${id}`, { signal }),
  payOrder: (id: number, body: PaymentRequest) =>
    request<PaymentResult>('POST', `/orders/${id}/payments`, { body }),
  cancelOrder: (id: number) => request<Order>('POST', `/orders/${id}/cancel`),
  buyAgain: (id: number) => request<BuyAgainResult>('POST', `/orders/${id}/buy-again`),
}
