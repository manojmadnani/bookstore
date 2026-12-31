import { useEffect, useState, useCallback } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { api, ApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { ConfirmationModal } from '../components/ConfirmationModal'
import { PaymentModal } from '../components/PaymentModal'
import { Empty, ErrorMessage, Loading } from '../components/Status'
import { useCart } from '../context/CartContext'
import { formatDeliveryDate, formatPrice } from '../lib/format'
import type { Order, OrderPage, PaymentResult } from '../api/types'

const CANCEL_WINDOW_HOURS = 48

function isCancelable(order: Order): boolean {
  if (order.status !== 'CONFIRMED' || !order.confirmedAt) return false
  const confirmedTime = new Date(order.confirmedAt).getTime()
  const now = Date.now()
  const diffHours = (now - confirmedTime) / (1000 * 60 * 60)
  return diffHours <= CANCEL_WINDOW_HOURS
}

export function OrdersPage() {
  const { user, setGiftPoints } = useAuth()
  const { refreshCart } = useCart()
  const location = useLocation()
  // Only the id is used in the effects: a change of the gift points must not reload the orders.
  const userId = user?.id ?? null

  const [ordersData, setOrdersData] = useState<OrderPage | null>(null)
  const [page, setPage] = useState(1)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // Action states
  const [actionMessage, setActionMessage] = useState<{ text: string; error: boolean } | null>(null)
  const [activePaymentOrder, setActivePaymentOrder] = useState<Order | null>(null)
  const [completedPaymentOrder, setCompletedPaymentOrder] = useState<Order | null>(null)
  const [processingId, setProcessingId] = useState<number | null>(null)

  const loadOrders = useCallback(async (p = 1) => {
    if (userId === null) return
    setLoading(true)
    setError(null)
    try {
      const data = await api.listOrders(p, 10)
      setOrdersData(data)
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('Could not load orders. Please try again.')
      }
    } finally {
      setLoading(false)
    }
  }, [userId])

  useEffect(() => {
    if (userId !== null) {
      void loadOrders(page)
    }
  }, [userId, page, loadOrders])

  if (!user) {
    return (
      <div className="page">
        <div className="message" role="status" style={{ margin: '2rem 0' }}>
          <h2>Sign in to view your orders</h2>
          <p>Please sign in to view your order history and manage your purchases.</p>
          <div style={{ marginTop: '1rem' }}>
            <Link
              to="/login"
              state={{ from: location.pathname }}
              className="btn btn-primary"
            >
              Sign In
            </Link>
          </div>
        </div>
      </div>
    )
  }

  const handleCancelOrder = async (orderId: number) => {
    if (!window.confirm('Are you sure you want to cancel this order?')) return
    setProcessingId(orderId)
    setActionMessage(null)
    try {
      const cancelled = await api.cancelOrder(orderId)
      // The gift points of the order are given back
      setGiftPoints((user.giftPoints ?? 0) + cancelled.pointsUsed)
      setActionMessage({ text: `Order #${orderId} was cancelled. Any gift points and payments have been refunded.`, error: false })
      await loadOrders(page)
    } catch (err) {
      const text = err instanceof ApiError ? err.message : 'Could not cancel order.'
      setActionMessage({ text, error: true })
    } finally {
      setProcessingId(null)
    }
  }

  const handleBuyAgain = async (orderId: number) => {
    setProcessingId(orderId)
    setActionMessage(null)
    try {
      const result = await api.buyAgain(orderId)
      await refreshCart()
      let msg = `Added ${result.added.length} item(s) from Order #${orderId} to your cart.`
      if (result.skipped && result.skipped.length > 0) {
        const skippedNames = result.skipped.map((s) => s.title).join(', ')
        msg += ` Skipped out of stock or unavailable book(s): ${skippedNames}.`
      }
      setActionMessage({ text: msg, error: false })
    } catch (err) {
      const text = err instanceof ApiError ? err.message : 'Could not add items to cart.'
      setActionMessage({ text, error: true })
    } finally {
      setProcessingId(null)
    }
  }

  const handlePaymentSuccess = async (result: PaymentResult) => {
    setActivePaymentOrder(null)
    setCompletedPaymentOrder(result.order)
    // The points of the order were taken from the balance
    setGiftPoints(Math.max(0, (user.giftPoints ?? 0) - result.order.pointsUsed))
    await refreshCart()
    await loadOrders(page)
  }

  return (
    <div className="page">
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <ol>
          <li>
            <Link to="/">Home</Link>
          </li>
          <li aria-current="page">My Orders</li>
        </ol>
      </nav>

      <h1>My Orders</h1>

      {actionMessage && (
        <div
          className={actionMessage.error ? 'message message-error' : 'message message-ok'}
          role={actionMessage.error ? 'alert' : 'status'}
          style={{ margin: '1rem 0' }}
        >
          <p>{actionMessage.text}</p>
          {!actionMessage.error && (
            <p style={{ marginTop: '0.5rem' }}>
              <Link to="/cart">View Shopping Cart</Link>
            </p>
          )}
        </div>
      )}

      {loading && !ordersData && <Loading label="Loading orders…" />}
      {error && <ErrorMessage message={error} onRetry={() => loadOrders(page)} />}

      {ordersData && ordersData.items.length === 0 && (
        <div style={{ marginTop: '1.5rem' }}>
          <Empty>You have not placed any orders yet.</Empty>
          <p>
            <Link to="/" className="btn btn-primary">
              Browse Books
            </Link>
          </p>
        </div>
      )}

      {ordersData && ordersData.items.length > 0 && (
        <div className="orders-list">
          {ordersData.items.map((order) => {
            const cancelable = isCancelable(order)
            const isProcessing = processingId === order.id

            return (
              <article key={order.id} className="order-card">
                <header className="order-card-header">
                  <div className="order-header-meta">
                    <h2>Order #{order.id}</h2>
                    <span className="order-date">Placed on {new Date(order.createdAt).toLocaleDateString('en-IN', { dateStyle: 'medium' })}</span>
                  </div>
                  <div className="order-header-status">
                    <span className={`status-badge status-badge-${order.status.toLowerCase()}`}>
                      {order.status === 'PENDING_PAYMENT'
                        ? 'Waiting for Payment'
                        : order.status === 'CONFIRMED'
                          ? 'Confirmed'
                          : 'Cancelled'}
                    </span>
                  </div>
                </header>

                <div className="order-card-body">
                  <div className="order-items-table">
                    {order.items.map((item) => (
                      <div key={item.bookId} className="order-item-row">
                        <div className="order-item-title">
                          <Link to={`/books/${item.bookId}`}>{item.title}</Link>
                        </div>
                        <div className="order-item-qty">Qty: {item.quantity}</div>
                        <div className="order-item-price">{formatPrice(item.unitPrice)}</div>
                        <div className="order-item-total">{formatPrice(item.lineTotal)}</div>
                      </div>
                    ))}
                  </div>

                  <div className="order-summary-grid">
                    <div className="order-shipping-info">
                      <h3>Shipping Address</h3>
                      <p>
                        {order.shippingAddress.firstName} {order.shippingAddress.lastName}
                      </p>
                      <p>{order.shippingAddress.addressLine}</p>
                      <p>
                        {order.shippingAddress.city}, {order.shippingAddress.state} - {order.shippingAddress.pinCode}
                      </p>
                      <p>{order.shippingAddress.country}</p>
                      <p>Phone: {order.shippingAddress.phone}</p>
                    </div>

                    <div className="order-totals-info">
                      <h3>Order Summary</h3>
                      <p>Subtotal: {formatPrice(order.subtotal)}</p>
                      <p>Tax: {formatPrice(order.tax)}</p>
                      {order.discount > 0 && <p>Discount: −{formatPrice(order.discount)}</p>}
                      {order.pointsUsed > 0 && <p>Gift Points Used: −{formatPrice(order.pointsUsed)}</p>}
                      <p className="order-grand-total">
                        Total: <strong>{formatPrice(order.total)}</strong>
                      </p>
                      <p className="delivery">
                        Delivery by <strong>{formatDeliveryDate(order.estimatedDeliveryDate)}</strong>
                      </p>
                    </div>
                  </div>
                </div>

                <footer className="order-card-actions">
                  {order.status === 'PENDING_PAYMENT' && (
                    <button
                      type="button"
                      className="btn btn-primary btn-small"
                      onClick={() => setActivePaymentOrder(order)}
                      disabled={isProcessing}
                    >
                      Continue to Pay ({formatPrice(order.total)})
                    </button>
                  )}

                  {order.status === 'CONFIRMED' && cancelable && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-small"
                      onClick={() => handleCancelOrder(order.id)}
                      disabled={isProcessing}
                    >
                      {isProcessing ? 'Cancelling…' : 'Cancel Order'}
                    </button>
                  )}

                  <button
                    type="button"
                    className="btn btn-secondary btn-small"
                    onClick={() => handleBuyAgain(order.id)}
                    disabled={isProcessing}
                  >
                    {isProcessing ? 'Adding…' : 'Buy Again'}
                  </button>
                </footer>
              </article>
            )
          })}

          {ordersData.totalPages > 1 && (
            <nav className="pager" aria-label="Orders pagination">
              <button
                type="button"
                className="btn btn-secondary btn-small"
                disabled={page <= 1}
                onClick={() => setPage((p) => p - 1)}
              >
                Previous
              </button>
              <span>
                Page {ordersData.page} of {ordersData.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-small"
                disabled={page >= ordersData.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </nav>
          )}
        </div>
      )}

      {/* Payment Modal */}
      {activePaymentOrder && (
        <PaymentModal
          order={activePaymentOrder}
          onSuccess={handlePaymentSuccess}
          onClose={() => setActivePaymentOrder(null)}
        />
      )}

      {/* Confirmation Modal */}
      {completedPaymentOrder && (
        <ConfirmationModal
          order={completedPaymentOrder}
          onClose={() => setCompletedPaymentOrder(null)}
        />
      )}
    </div>
  )
}
