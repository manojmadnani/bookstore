import { useState } from 'react'
import { api, ApiError } from '../api/client'
import type { Order, PaymentMethod, PaymentResult } from '../api/types'
import { formatPrice } from '../lib/format'

interface PaymentModalProps {
  order: Order
  onSuccess: (result: PaymentResult) => void
  onClose: () => void
}

const METHODS: { id: PaymentMethod; label: string }[] = [
  { id: 'CREDIT_CARD', label: 'Credit Card' },
  { id: 'DEBIT_CARD', label: 'Debit card' },
  { id: 'UPI', label: 'UPI' },
  { id: 'WALLET', label: 'Wallet' },
]

export function PaymentModal({ order, onSuccess, onClose }: PaymentModalProps) {
  const [method, setMethod] = useState<PaymentMethod>('CREDIT_CARD')
  const [testToken, setTestToken] = useState<'tok_success' | 'tok_decline'>('tok_success')
  const [paying, setPaying] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handlePay = async (e: React.FormEvent) => {
    e.preventDefault()
    setPaying(true)
    setError(null)

    try {
      const result = await api.payOrder(order.id, {
        method,
        token: testToken,
      })

      if (result.payment.status === 'SUCCESS') {
        onSuccess(result)
      } else {
        // tok_decline returns 201 with payment status DECLINED
        setError('Payment was declined by the simulated provider. Please try again.')
      }
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('Payment failed. Please try again.')
      }
    } finally {
      setPaying(false)
    }
  }

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="payment-modal-title">
      <div className="payment-dialog">
        <div className="payment-dialog-header">
          <h2 id="payment-modal-title">Complete Payment</h2>
          <span className="payment-amount">Payable Amount: {formatPrice(order.total)}</span>
        </div>

        <div className="payment-simulated-banner" role="status">
          <strong>Simulated Payment:</strong> No real bank, card, or CVV details are collected or processed.
        </div>

        <form onSubmit={handlePay} className="payment-dialog-body">
          <div className="payment-method-tabs" role="tablist" aria-label="Payment Methods">
            {METHODS.map((m) => (
              <button
                key={m.id}
                type="button"
                role="tab"
                aria-selected={method === m.id}
                className={`payment-tab ${method === m.id ? 'payment-tab-active' : ''}`}
                onClick={() => setMethod(m.id)}
              >
                {m.label}
              </button>
            ))}
          </div>

          <div className="payment-method-content">
            <p className="payment-method-desc">
              Paying with <strong>{METHODS.find((m) => m.id === method)?.label}</strong>
            </p>

            <fieldset className="payment-simulation-fieldset">
              <legend>Test Simulation Outcome</legend>
              <label className="radio-label">
                <input
                  type="radio"
                  name="testToken"
                  value="tok_success"
                  checked={testToken === 'tok_success'}
                  onChange={() => setTestToken('tok_success')}
                  disabled={paying}
                />
                <span>Test Success (tok_success)</span>
              </label>
              <label className="radio-label">
                <input
                  type="radio"
                  name="testToken"
                  value="tok_decline"
                  checked={testToken === 'tok_decline'}
                  onChange={() => setTestToken('tok_decline')}
                  disabled={paying}
                />
                <span>Test Decline (tok_decline)</span>
              </label>
            </fieldset>

            {error && (
              <div className="message message-error" role="alert" style={{ marginTop: '1rem' }}>
                <p>{error}</p>
              </div>
            )}

            <div className="payment-actions">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={onClose}
                disabled={paying}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={paying}
              >
                {paying ? (
                  <>
                    <span className="spinner" aria-hidden="true" style={{ marginRight: '0.5rem' }} />
                    Processing Payment…
                  </>
                ) : (
                  <>
                    <span>Pay Now</span>
                    <svg
                      width="18"
                      height="18"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2"
                      aria-hidden="true"
                      style={{ marginLeft: '0.5rem' }}
                    >
                      <rect x="2" y="5" width="20" height="14" rx="2" />
                      <line x1="2" y1="10" x2="22" y2="10" />
                    </svg>
                  </>
                )}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  )
}
