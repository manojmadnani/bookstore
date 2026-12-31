import { useEffect, useState, useCallback, useRef } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { api, ApiError, SIGNED_OUT_EVENT } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import {
  clearPendingOrder,
  computeCartSignature,
  getSavedPendingOrder,
  savePendingOrder,
} from '../cart/pendingOrder'
import { ConfirmationModal } from '../components/ConfirmationModal'
import { Cover } from '../components/Cover'
import { PaymentModal } from '../components/PaymentModal'
import { Empty, ErrorMessage, Loading } from '../components/Status'
import { useCart } from '../context/CartContext'
import { formatDeliveryDate, formatLabel, formatPrice } from '../lib/format'
import type { Address, AddressInput, Order, PaymentResult, Quote } from '../api/types'

const DEFAULT_ADDRESS_INPUT: AddressInput = {
  firstName: '',
  lastName: '',
  email: '',
  phoneCountryCode: '+91',
  phoneNumber: '',
  addressLine: '',
  city: '',
  state: '',
  country: 'India',
  pinCode: '',
}

export function CartPage() {
  const { user } = useAuth()
  const { cart, loading: cartLoading, updateItem, removeItem, refreshCart } = useCart()
  const navigate = useNavigate()
  const location = useLocation()

  // Addresses
  const [addresses, setAddresses] = useState<Address[]>([])
  const [selectedAddressId, setSelectedAddressId] = useState<number | null>(null)
  const [useSavedAddress, setUseSavedAddress] = useState(true)
  const [addressInput, setAddressInput] = useState<AddressInput>(DEFAULT_ADDRESS_INPUT)
  const [savingAddress, setSavingAddress] = useState(false)
  const [addressError, setAddressError] = useState<string | null>(null)

  // Checkout Quote
  const [couponCodeInput, setCouponCodeInput] = useState('')
  const [appliedCoupon, setAppliedCoupon] = useState<string | null>(null)
  const [pointsInput, setPointsInput] = useState<number>(0)
  const [pointsToUse, setPointsToUse] = useState<number>(0)
  const [quote, setQuote] = useState<Quote | null>(null)
  const [quoteLoading, setQuoteLoading] = useState(false)
  const [quoteError, setQuoteError] = useState<string | null>(null)

  // Order & Payment
  const [creatingOrder, setCreatingOrder] = useState(false)
  const [orderError, setOrderError] = useState<string | null>(null)
  const [orderSavedNotice, setOrderSavedNotice] = useState<string | null>(null)
  const [currentOrder, setCurrentOrder] = useState<Order | null>(null)
  const [completedOrder, setCompletedOrder] = useState<Order | null>(null)

  const isSubmittingRef = useRef(false)

  // Clear pending order on sign-out
  useEffect(() => {
    const onSignedOut = () => {
      clearPendingOrder()
      setCurrentOrder(null)
      setOrderSavedNotice(null)
    }
    window.addEventListener(SIGNED_OUT_EVENT, onSignedOut)
    return () => window.removeEventListener(SIGNED_OUT_EVENT, onSignedOut)
  }, [])

  // Load addresses
  const loadAddresses = useCallback(async () => {
    if (!user) return
    try {
      const list = await api.listAddresses()
      setAddresses(list)
      if (list.length > 0) {
        setSelectedAddressId((prev) => (prev && list.some((a) => a.id === prev) ? prev : list[0].id))
        setUseSavedAddress(true)
      } else {
        setUseSavedAddress(false)
      }
    } catch {
      // Ignored
    }
  }, [user])

  useEffect(() => {
    if (user) {
      void loadAddresses()
      setAddressInput((prev) => ({
        ...prev,
        firstName: prev.firstName || user.firstName,
        lastName: prev.lastName || user.lastName,
        email: prev.email || user.email,
      }))
    }
  }, [user, loadAddresses])

  // Fetch Quote from server
  const fetchQuote = useCallback(async () => {
    if (!user || !cart || cart.items.length === 0) {
      setQuote(null)
      return
    }
    setQuoteLoading(true)
    setQuoteError(null)
    try {
      const data = await api.quoteCheckout({
        couponCode: appliedCoupon || undefined,
        pointsToUse: pointsToUse > 0 ? pointsToUse : undefined,
      })
      setQuote(data)
    } catch (err) {
      if (err instanceof ApiError) {
        setQuoteError(err.message)
      } else {
        setQuoteError('Could not calculate checkout totals.')
      }
      setQuote(null)
    } finally {
      setQuoteLoading(false)
    }
  }, [user, cart, appliedCoupon, pointsToUse])

  useEffect(() => {
    void fetchQuote()
  }, [fetchQuote])

  if (!user) {
    return (
      <div className="page">
        <div className="message" role="status" style={{ margin: '2rem 0' }}>
          <h2>Sign in to view your cart</h2>
          <p>Please sign in to view your shopping cart and proceed to checkout.</p>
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

  if (cartLoading && !cart) {
    return (
      <div className="page">
        <Loading label="Loading shopping cart…" />
      </div>
    )
  }

  if (!cart || cart.items.length === 0) {
    return (
      <div className="page">
        <nav className="breadcrumb" aria-label="Breadcrumb">
          <ol>
            <li>
              <Link to="/">Home</Link>
            </li>
            <li aria-current="page">Shopping Cart</li>
          </ol>
        </nav>
        <h1>Shopping Cart</h1>
        <Empty>Your cart is empty.</Empty>
        <p>
          <Link to="/" className="btn btn-primary">
            Browse Books
          </Link>
        </p>
      </div>
    )
  }

  const handleApplyCoupon = (e: React.FormEvent) => {
    e.preventDefault()
    const trimmed = couponCodeInput.trim().toUpperCase()
    if (!trimmed) return
    setAppliedCoupon(trimmed)
  }

  const handleRemoveCoupon = () => {
    setAppliedCoupon(null)
    setCouponCodeInput('')
  }

  const handleApplyPoints = (e: React.FormEvent) => {
    e.preventDefault()
    setPointsToUse(Math.max(0, Math.floor(pointsInput)))
  }

  const handleSaveAddress = async (e: React.FormEvent) => {
    e.preventDefault()
    setSavingAddress(true)
    setAddressError(null)
    try {
      const saved = await api.createAddress(addressInput)
      await loadAddresses()
      setSelectedAddressId(saved.id)
      setUseSavedAddress(true)
    } catch (err) {
      if (err instanceof ApiError) {
        setAddressError(err.message)
      } else {
        setAddressError('Could not save address. Please check your inputs.')
      }
    } finally {
      setSavingAddress(false)
    }
  }

  const handlePayNow = async () => {
    if (isSubmittingRef.current) return
    isSubmittingRef.current = true

    let addressIdToUse = selectedAddressId

    if (!useSavedAddress || !addressIdToUse) {
      // Must save current address first
      setSavingAddress(true)
      setAddressError(null)
      try {
        const saved = await api.createAddress(addressInput)
        await loadAddresses()
        addressIdToUse = saved.id
        setSelectedAddressId(saved.id)
      } catch (err) {
        setSavingAddress(false)
        isSubmittingRef.current = false
        if (err instanceof ApiError) {
          setAddressError(err.message)
        } else {
          setAddressError('Please provide a valid address.')
        }
        return
      }
      setSavingAddress(false)
    }

    if (!addressIdToUse) {
      isSubmittingRef.current = false
      setAddressError('Please select or enter a shipping address.')
      return
    }

    setCreatingOrder(true)
    setOrderError(null)
    setOrderSavedNotice(null)

    try {
      const itemsSignature = computeCartSignature(cart.items)
      const currentCoupon = appliedCoupon || null
      const currentPoints = pointsToUse > 0 ? pointsToUse : 0
      const saved = getSavedPendingOrder()

      // Check if we can reuse an existing unpaid order
      if (
        saved &&
        saved.userId === user.id &&
        saved.addressId === addressIdToUse &&
        saved.couponCode === currentCoupon &&
        saved.pointsToUse === currentPoints &&
        saved.itemsSignature === itemsSignature
      ) {
        try {
          const existing = await api.getOrder(saved.orderId)
          if (existing.status === 'PENDING_PAYMENT') {
            setCurrentOrder(existing)
            return
          }
        } catch {
          // If server check fails (404 etc.), clear and create fresh
          clearPendingOrder()
        }
      }

      // Create new order
      const order = await api.createOrder({
        addressId: addressIdToUse,
        couponCode: appliedCoupon || undefined,
        pointsToUse: pointsToUse > 0 ? pointsToUse : undefined,
      })

      savePendingOrder({
        orderId: order.id,
        userId: user.id,
        addressId: addressIdToUse,
        couponCode: currentCoupon,
        pointsToUse: currentPoints,
        itemsSignature,
      })

      setCurrentOrder(order)
    } catch (err) {
      if (err instanceof ApiError) {
        setOrderError(err.message)
      } else {
        setOrderError('Could not create order. Please try again.')
      }
    } finally {
      isSubmittingRef.current = false
      setCreatingOrder(false)
    }
  }

  const handlePaymentSuccess = async (result: PaymentResult) => {
    clearPendingOrder()
    setCurrentOrder(null)
    setCompletedOrder(result.order)
    setOrderSavedNotice(null)
    await refreshCart()
  }

  const handleClosePayment = () => {
    setCurrentOrder(null)
    setOrderSavedNotice('Your order is saved in My Orders and you can pay later.')
  }

  return (
    <div className="page">
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <ol>
          <li>
            <Link to="/">Home</Link>
          </li>
          <li>
            <Link to="/cart">Shopping Cart</Link>
          </li>
          <li aria-current="page">Checkout</li>
        </ol>
      </nav>

      <h1>Shopping Cart</h1>

      {orderSavedNotice && (
        <div className="message message-ok" role="status" style={{ margin: '1rem 0' }}>
          <p>{orderSavedNotice}</p>
          <p style={{ marginTop: '0.25rem' }}>
            <Link to="/orders">Go to My Orders</Link>
          </p>
        </div>
      )}

      {orderError && (
        <div className="message message-error" role="alert" style={{ margin: '1rem 0' }}>
          <p>{orderError}</p>
        </div>
      )}

      {/* Cart items list */}
      <section className="cart-items-section" aria-label="Cart items">
        <div className="cart-grid">
          {cart.items.map((item) => (
            <article key={item.id} className="cart-card">
              <div className="cart-card-cover">
                <Cover book={item.book} />
              </div>
              <div className="cart-card-body">
                <h2 className="cart-card-title">
                  <Link to={`/books/${item.book.id}`}>{item.book.title}</Link>
                </h2>
                <p className="book-card-author">by {item.book.author}</p>
                <p className="book-card-description">{item.book.description}</p>
                <p className="book-card-format">{formatLabel(item.book.format)}</p>
                <ul className="category-links" aria-label="Categories">
                  {item.book.categories.map((c) => (
                    <li key={c.id}>{c.name}</li>
                  ))}
                </ul>
                <p className="price">{formatPrice(item.book.price)}</p>
                <p className="delivery">
                  Delivery by <strong>{formatDeliveryDate(item.book.estimatedDeliveryDate)}</strong>
                </p>

                <div className="cart-item-controls">
                  <div className="quantity-control" aria-label="Quantity selector">
                    <button
                      type="button"
                      className="quantity-btn"
                      aria-label="Decrease quantity"
                      onClick={() => {
                        if (item.quantity > 1) {
                          void updateItem(item.id, item.quantity - 1)
                        } else {
                          void removeItem(item.id)
                        }
                      }}
                    >
                      −
                    </button>
                    <span className="quantity-value">{item.quantity}</span>
                    <button
                      type="button"
                      className="quantity-btn"
                      aria-label="Increase quantity"
                      onClick={() => void updateItem(item.id, item.quantity + 1)}
                    >
                      +
                    </button>
                  </div>

                  <button
                    type="button"
                    className="btn-text-remove"
                    onClick={() => void removeItem(item.id)}
                  >
                    Remove
                  </button>
                </div>
              </div>
            </article>
          ))}
        </div>
      </section>

      {/* Checkout Section: Address (left) & Grand Total (right) */}
      <div className="checkout-layout">
        {/* Address Column */}
        <section className="checkout-address-section" aria-labelledby="address-heading">
          <h2 id="address-heading">Address</h2>

          {addresses.length > 0 && (
            <div className="address-toggle-row">
              <label className="checkbox-label">
                <input
                  type="checkbox"
                  checked={useSavedAddress}
                  onChange={(e) => setUseSavedAddress(e.target.checked)}
                />
                <span>Use Saved Address</span>
              </label>
            </div>
          )}

          {useSavedAddress && addresses.length > 0 ? (
            <div className="saved-addresses-list">
              <div className="field">
                <label htmlFor="saved-address-select">Select Delivery Address</label>
                <select
                  id="saved-address-select"
                  value={selectedAddressId ?? ''}
                  onChange={(e) => setSelectedAddressId(Number(e.target.value))}
                >
                  {addresses.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.firstName} {a.lastName} — {a.addressLine}, {a.city}, {a.state} ({a.pinCode})
                    </option>
                  ))}
                </select>
              </div>

              {selectedAddressId && (
                <div className="selected-address-card">
                  {(() => {
                    const sel = addresses.find((a) => a.id === selectedAddressId)
                    if (!sel) return null
                    return (
                      <>
                        <p>
                          <strong>
                            {sel.firstName} {sel.lastName}
                          </strong>
                        </p>
                        <p>{sel.addressLine}</p>
                        <p>
                          {sel.city}, {sel.state} - {sel.pinCode}
                        </p>
                        <p>{sel.country}</p>
                        <p>Phone: {sel.phoneCountryCode} {sel.phoneNumber}</p>
                        <p>Email: {sel.email}</p>
                      </>
                    )
                  })()}
                </div>
              )}

              <button
                type="button"
                className="btn btn-secondary btn-small"
                onClick={() => setUseSavedAddress(false)}
                style={{ marginTop: '0.75rem' }}
              >
                + Add New Address
              </button>
            </div>
          ) : (
            <form onSubmit={handleSaveAddress} className="address-form">
              {addressError && (
                <div className="message message-error" role="alert">
                  <p>{addressError}</p>
                </div>
              )}

              <div className="form-row-2">
                <div className="field">
                  <label htmlFor="addr-first-name">First Name</label>
                  <input
                    id="addr-first-name"
                    required
                    value={addressInput.firstName}
                    onChange={(e) => setAddressInput({ ...addressInput, firstName: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label htmlFor="addr-last-name">Last Name</label>
                  <input
                    id="addr-last-name"
                    required
                    value={addressInput.lastName}
                    onChange={(e) => setAddressInput({ ...addressInput, lastName: e.target.value })}
                  />
                </div>
              </div>

              <div className="field">
                <label htmlFor="addr-line">Address Line</label>
                <input
                  id="addr-line"
                  required
                  placeholder="Street address, apartment, suite"
                  value={addressInput.addressLine}
                  onChange={(e) => setAddressInput({ ...addressInput, addressLine: e.target.value })}
                />
              </div>

              <div className="field">
                <label htmlFor="addr-email">e-mail</label>
                <input
                  id="addr-email"
                  type="email"
                  required
                  value={addressInput.email}
                  onChange={(e) => setAddressInput({ ...addressInput, email: e.target.value })}
                />
              </div>

              <div className="form-row-2">
                <div className="field">
                  <label htmlFor="addr-city">City</label>
                  <input
                    id="addr-city"
                    required
                    value={addressInput.city}
                    onChange={(e) => setAddressInput({ ...addressInput, city: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label htmlFor="addr-pincode">Pin Code</label>
                  <input
                    id="addr-pincode"
                    required
                    pattern="[0-9]{3,10}"
                    value={addressInput.pinCode}
                    onChange={(e) => setAddressInput({ ...addressInput, pinCode: e.target.value })}
                  />
                </div>
              </div>

              <div className="form-row-phone">
                <div className="field field-phonecode">
                  <label htmlFor="addr-phonecode">Code</label>
                  <input
                    id="addr-phonecode"
                    required
                    pattern="^\+[0-9]{1,4}$"
                    value={addressInput.phoneCountryCode}
                    onChange={(e) => setAddressInput({ ...addressInput, phoneCountryCode: e.target.value })}
                  />
                </div>
                <div className="field field-phonenumber">
                  <label htmlFor="addr-phonenumber">Phone Number</label>
                  <input
                    id="addr-phonenumber"
                    required
                    pattern="[0-9]{6,15}"
                    value={addressInput.phoneNumber}
                    onChange={(e) => setAddressInput({ ...addressInput, phoneNumber: e.target.value })}
                  />
                </div>
              </div>

              <div className="form-row-2">
                <div className="field">
                  <label htmlFor="addr-state">State</label>
                  <input
                    id="addr-state"
                    required
                    value={addressInput.state}
                    onChange={(e) => setAddressInput({ ...addressInput, state: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label htmlFor="addr-country">Country</label>
                  <input
                    id="addr-country"
                    required
                    value={addressInput.country}
                    onChange={(e) => setAddressInput({ ...addressInput, country: e.target.value })}
                  />
                </div>
              </div>

              <div style={{ display: 'flex', gap: '0.75rem', marginTop: '0.5rem' }}>
                <button type="submit" className="btn btn-secondary btn-small" disabled={savingAddress}>
                  {savingAddress ? 'Saving…' : 'Save Address'}
                </button>
                {addresses.length > 0 && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-small"
                    onClick={() => setUseSavedAddress(true)}
                  >
                    Cancel
                  </button>
                )}
              </div>
            </form>
          )}
        </section>

        {/* Grand Total Column */}
        <section className="checkout-summary-section" aria-labelledby="summary-heading">
          <div className="summary-card">
            <h2 id="summary-heading" className="summary-title">
              Grand Total
            </h2>

            {quoteLoading && <Loading label="Calculating totals…" />}
            {quoteError && <ErrorMessage message={quoteError} onRetry={fetchQuote} />}

            {quote && (
              <div className="summary-details">
                <div className="summary-row">
                  <span>Price ({quote.items.reduce((s, i) => s + i.quantity, 0)} items)</span>
                  <span className="summary-val">{formatPrice(quote.subtotal)}</span>
                </div>
                <div className="summary-row">
                  <span>Tax</span>
                  <span className="summary-val">{formatPrice(quote.tax)}</span>
                </div>
                <div className="summary-row">
                  <span>Delivery Charges</span>
                  <span className="summary-val">{quote.deliveryCharge === 0 ? 'Free' : formatPrice(quote.deliveryCharge)}</span>
                </div>

                {/* Coupon input */}
                <form onSubmit={handleApplyCoupon} className="coupon-form">
                  <div className="coupon-input-group">
                    <input
                      placeholder="Apply Coupon"
                      value={couponCodeInput}
                      onChange={(e) => setCouponCodeInput(e.target.value)}
                      disabled={Boolean(appliedCoupon)}
                      aria-label="Coupon code"
                    />
                    {appliedCoupon ? (
                      <button
                        type="button"
                        className="btn btn-secondary btn-small"
                        onClick={handleRemoveCoupon}
                      >
                        Remove
                      </button>
                    ) : (
                      <button type="submit" className="btn btn-primary btn-small">
                        Apply
                      </button>
                    )}
                  </div>
                  {appliedCoupon && (
                    <p className="coupon-applied-tag">Coupon applied: {appliedCoupon}</p>
                  )}
                </form>

                {/* Gift points */}
                {quote.giftPointsAvailable > 0 && (
                  <form onSubmit={handleApplyPoints} className="points-form">
                    <div className="points-input-group">
                      <label htmlFor="points-input" className="visually-hidden">
                        Gift Points (Available: {quote.giftPointsAvailable})
                      </label>
                      <input
                        id="points-input"
                        type="number"
                        min="0"
                        max={quote.giftPointsAvailable}
                        placeholder={`Gift points (Max: ${quote.giftPointsAvailable})`}
                        value={pointsInput || ''}
                        onChange={(e) => setPointsInput(Number(e.target.value))}
                      />
                      <button type="submit" className="btn btn-secondary btn-small">
                        Use Points
                      </button>
                    </div>
                    {pointsToUse > 0 && (
                      <p className="points-applied-tag">Using {quote.pointsUsed} Gift Points</p>
                    )}
                  </form>
                )}

                {quote.discount > 0 && (
                  <div className="summary-row summary-discount">
                    <span>Discount</span>
                    <span className="summary-val">−{formatPrice(quote.discount)}</span>
                  </div>
                )}

                {quote.pointsUsed > 0 && (
                  <div className="summary-row summary-discount">
                    <span>Gift Points Used</span>
                    <span className="summary-val">−{formatPrice(quote.pointsUsed)}</span>
                  </div>
                )}

                <div className="summary-divider" />

                <div className="summary-row summary-total">
                  <span>Total Amount</span>
                  <span className="summary-total-val">{formatPrice(quote.total)}</span>
                </div>

                <button
                  type="button"
                  className="btn btn-primary btn-block btn-pay"
                  onClick={handlePayNow}
                  disabled={creatingOrder || quoteLoading}
                >
                  {creatingOrder ? (
                    'Preparing Order…'
                  ) : (
                    <>
                      <span>Pay Now</span>
                      <svg
                        width="20"
                        height="20"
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
            )}
          </div>
        </section>
      </div>

      {/* Payment Modal */}
      {currentOrder && (
        <PaymentModal
          order={currentOrder}
          onSuccess={handlePaymentSuccess}
          onClose={handleClosePayment}
        />
      )}

      {/* Confirmation Modal */}
      {completedOrder && (
        <ConfirmationModal
          order={completedOrder}
          onClose={() => {
            setCompletedOrder(null)
            navigate('/')
          }}
        />
      )}
    </div>
  )
}
