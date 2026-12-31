const PENDING_ORDER_KEY = 'bookworm.pending_order'

export interface PendingOrderSnapshot {
  orderId: number
  userId: number
  addressId: number
  couponCode: string | null
  pointsToUse: number
  itemsSignature: string
}

export function computeCartSignature(items: { book: { id: number }; quantity: number }[]): string {
  return items
    .map((i) => `${i.book.id}:${i.quantity}`)
    .sort()
    .join(',')
}

export function getSavedPendingOrder(): PendingOrderSnapshot | null {
  const raw = sessionStorage.getItem(PENDING_ORDER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as PendingOrderSnapshot
  } catch {
    return null
  }
}

export function savePendingOrder(snapshot: PendingOrderSnapshot): void {
  sessionStorage.setItem(PENDING_ORDER_KEY, JSON.stringify(snapshot))
}

export function clearPendingOrder(): void {
  sessionStorage.removeItem(PENDING_ORDER_KEY)
}
