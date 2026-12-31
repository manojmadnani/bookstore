import type { BookFormat } from '../api/types'

const priceFormat = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

// 399 -> "₹399.00"
export function formatPrice(amount: number): string {
  return priceFormat.format(amount)
}

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']

// "2026-07-21" -> "Mon, 21 Jul" (no time zone shift, because the API sends a plain date)
export function formatDeliveryDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  return `${WEEKDAYS[date.getDay()]}, ${date.getDate()} ${MONTHS[date.getMonth()]}`
}

const FORMAT_LABELS: Record<BookFormat, string> = {
  PAPERBACK: 'Paperback',
  HARDCOVER: 'Hardcover',
  EBOOK: 'eBook',
}

export function formatLabel(format: BookFormat): string {
  return FORMAT_LABELS[format]
}

export const FORMATS: BookFormat[] = ['PAPERBACK', 'HARDCOVER', 'EBOOK']

// Plain cover colours with enough contrast for white text.
const COVER_COLOURS = ['#a2191f', '#0e6027', '#00539a', '#6929c4', '#9f1853', '#8a3800', '#005d5d', '#4d5358']

export function coverColour(bookId: number): string {
  return COVER_COLOURS[bookId % COVER_COLOURS.length]
}
