// Types copied from docs/openapi.yaml.

export type BookFormat = 'PAPERBACK' | 'HARDCOVER' | 'EBOOK'

export type BookSort =
  | 'launch_date_desc'
  | 'price_asc'
  | 'price_desc'
  | 'title_asc'
  | 'title_desc'
  | 'copies_sold_desc'

export interface Category {
  id: number
  name: string
}

export interface Brand {
  id: number
  name: string
}

export interface Book {
  id: number
  isbn: string
  title: string
  author: string
  description: string
  brand: Brand
  categories: Category[]
  language: string
  format: BookFormat
  price: number
  stock: number
  copiesSold: number
  deliveryDays: number
  estimatedDeliveryDate: string // yyyy-mm-dd
  launchDate: string
}

export interface BookPage {
  items: Book[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface BookSearch {
  q?: string
  categoryId?: number
  brandId?: number
  language?: string
  format?: BookFormat
  minPrice?: number
  maxPrice?: number
  sort?: BookSort
  page?: number
  size?: number
}

export interface User {
  id: number
  firstName: string
  lastName: string
  email: string
  role: 'CUSTOMER' | 'ADMIN'
  giftPoints: number
  createdAt: string
}

export interface LoginResponse {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
  user: User
}

export interface RegisterRequest {
  firstName: string
  lastName: string
  email: string
  password: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface CartItem {
  id: number
  book: Book
  quantity: number
  lineTotal: number
}

export interface Cart {
  items: CartItem[]
  subtotal: number
}

export interface AddressInput {
  firstName: string
  lastName: string
  email: string
  phoneCountryCode: string
  phoneNumber: string
  addressLine: string
  city: string
  state: string
  country: string
  pinCode: string
}

export interface Address extends AddressInput {
  id: number
}

export interface QuoteRequest {
  couponCode?: string
  pointsToUse?: number
}

export interface Quote {
  items: CartItem[]
  subtotal: number
  taxRate: number
  tax: number
  deliveryCharge: number
  couponCode: string | null
  discount: number
  pointsUsed: number
  total: number
  giftPointsAvailable: number
  estimatedDeliveryDate: string
}

export interface OrderCreate {
  addressId: number
  couponCode?: string
  pointsToUse?: number
}

export interface ShippingAddress {
  firstName: string
  lastName: string
  email: string
  phone: string
  addressLine: string
  city: string
  state: string
  country: string
  pinCode: string
}

export interface OrderItem {
  bookId: number
  title: string
  unitPrice: number
  quantity: number
  lineTotal: number
}

export type OrderStatus = 'PENDING_PAYMENT' | 'CONFIRMED' | 'CANCELLED'

export interface Order {
  id: number
  status: OrderStatus
  shippingAddress: ShippingAddress
  items: OrderItem[]
  subtotal: number
  tax: number
  deliveryCharge: number
  couponCode: string | null
  discount: number
  pointsUsed: number
  total: number
  estimatedDeliveryDate: string
  createdAt: string
  confirmedAt?: string | null
  cancelledAt?: string | null
}

export interface OrderPage {
  items: Order[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export type PaymentMethod = 'CREDIT_CARD' | 'DEBIT_CARD' | 'UPI' | 'WALLET'

export type PaymentStatus = 'SUCCESS' | 'DECLINED' | 'REFUNDED'

export interface PaymentRequest {
  method: PaymentMethod
  token: 'tok_success' | 'tok_decline'
}

export interface Payment {
  id: number
  orderId: number
  method: PaymentMethod
  status: PaymentStatus
  amount: number
  reference: string
  createdAt: string
  refundedAt?: string | null
}

export interface PaymentResult {
  payment: Payment
  order: Order
}

export interface BuyAgainSkipped {
  bookId: number
  title: string
  reason?: string
}

export interface BuyAgainResult {
  added: CartItem[]
  skipped: BuyAgainSkipped[]
  cart?: Cart
}

export interface ApiErrorDetail {
  field: string
  message: string
}
