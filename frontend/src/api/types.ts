// Types copied from docs/openapi.yaml (only the parts used by this part of the interface).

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

export interface ApiErrorDetail {
  field: string
  message: string
}
