import { Link } from 'react-router-dom'
import type { Order } from '../api/types'
import { formatDeliveryDate, formatPrice } from '../lib/format'

interface ConfirmationModalProps {
  order: Order
  onClose: () => void
}

function CheckmarkIcon() {
  return (
    <div className="confirmation-check" aria-hidden="true">
      <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="#fff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
        <polyline points="20 6 9 17 4 12" />
      </svg>
    </div>
  )
}

function BookIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
      <rect x="3" y="4" width="18" height="16" rx="1" />
      <path d="M12 4v16M6 8h3M6 12h3M15 8h3M15 12h3" />
    </svg>
  )
}

export function ConfirmationModal({ order, onClose }: ConfirmationModalProps) {
  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="confirmation-title">
      <div className="confirmation-dialog">
        <CheckmarkIcon />
        <h2 id="confirmation-title" className="confirmation-heading">
          Your purchase of the following reads is successful
        </h2>

        <div className="confirmation-meta">
          <p>
            Order #{order.id} • Total Paid: <strong>{formatPrice(order.total)}</strong>
          </p>
          <p>
            Estimated Delivery: <strong>{formatDeliveryDate(order.estimatedDeliveryDate)}</strong>
          </p>
        </div>

        <div className="confirmation-items" aria-label="Purchased books">
          {order.items.map((item) => (
            <div key={item.bookId} className="confirmation-item-card">
              <div className="confirmation-item-cover">
                <span>{item.title}</span>
              </div>
              <div className="confirmation-item-info">
                <h3 className="confirmation-item-title">{item.title}</h3>
                <p className="confirmation-item-price">
                  {formatPrice(item.unitPrice)} × {item.quantity} = <strong>{formatPrice(item.lineTotal)}</strong>
                </p>
                <p className="delivery">
                  Delivery by <strong>{formatDeliveryDate(order.estimatedDeliveryDate)}</strong>
                </p>
              </div>
            </div>
          ))}
        </div>

        <div className="confirmation-actions">
          <Link to="/" className="btn btn-primary btn-large" onClick={onClose}>
            <span>Continue your Shopping</span>
            <BookIcon />
          </Link>
        </div>
      </div>
    </div>
  )
}
