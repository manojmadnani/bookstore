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
  const { user, setGiftPoints } = useAuth()
  const { cart, loading: cartLoading, updateItem, removeItem, refreshCart } = useCart()
  const navigate = useNavigate()
  const location = useLocation()
  // Only the id is used in the effects below: a change of the gift points must not reload addresses or the quote.
  const userId = user?.id ?? null

  // Addresses
  const [addresses, setAddresses] = useState<Address[]>([])
  const [addressLoadError, setAddressLoadError] = useState<string | null>(null)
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

  // Cart lines: the lines with a change or a remove running now, and the server's message for a failed one
  const [busyItemIds, setBusyItemIds] = useState<number[]>([])
  const [itemErrors, setItemErrors] = useState<Record<number, string>>({})
  const busyItemsRef = useRef<Set<number>>(new Set())

  const isSubmittingRef = useRef(false)
  // Number of the newest quote request; an answer for an older one is ignored
  const quoteRequestRef = useRef(0)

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

  // Load addresses. A failure is shown with a Retry button; the address form is not shown in its place.
  const loadAddresses = useCallback(async () => {
    if (userId === null) return
    setAddressLoadError(null)
    try {
      const list = await api.listAddresses()
      setAddresses(list)
      if (list.length > 0) {
        setSelectedAddressId((prev) => (prev && list.some((a) => a.id === prev) ? prev : list[0].id))
        setUseSavedAddress(true)
      } else {
        setUseSavedAddress(false)
      }
    } catch (err) {
      setAddressLoadError(
        err instanceof ApiError ? err.message : 'Could not load your saved addresses. Please try again.',
      )
    }
  }, [userId])

  useEffect(() => {
    void loadAddresses()
  }, [loadAddresses])

  useEffect(() => {
    if (user) {
      setAddressInput((prev) => ({
        ...prev,
        firstName: prev.firstName || user.firstName,
        lastName: prev.lastName || user.lastName,
        email: prev.email || user.email,
      }))
    }
  }, [user])

  // Fetch Quote from server. Only the newest request may change the screen: if the coupon, the points or the
  // cart change quickly, an older (slower) answer is dropped.
  const fetchQuote = useCallback(async () => {
    const requestNumber = ++quoteRequestRef.current
    if (userId === null || !cart || cart.items.length === 0) {
      setQuote(null)
      setQuoteLoading(false)
      return
    }
    setQuoteLoading(true)
    setQuoteError(null)
    try {
      const data = await api.quoteCheckout({
        couponCode: appliedCoupon || undefined,
        pointsToUse: pointsToUse > 0 ? pointsToUse : undefined,
      })
      if (requestNumber !== quoteRequestRef.current) return
      setQuote(data)
      // The quote holds the balance as the server has it now
      setGiftPoints(data.giftPointsAvailable)
    } catch (err) {
      if (requestNumber !== quoteRequestRef.current) return
      if (err instanceof ApiError) {
        setQuoteError(err.message)
      } else {
        setQuoteError('Could not calculate checkout totals.')
      }
      setQuote(null)
    } finally {
      if (requestNumber === quoteRequestRef.current) setQuoteLoading(false)
    }
  }, [userId, cart, appliedCoupon, pointsToUse, setGiftPoints])

  useEffect(() => {
    void fetchQuote()
  }, [fetchQuote])

  // When the page is left, an answer that arrives later must not change anything
  useEffect(() => {
    const requestNumber = quoteRequestRef
    return () => {
      requestNumber.current++
    }
  }, [])

  // The confirmation after a payment. The paid books can be the whole cart, so the cart is empty by now and
  // the empty-cart page is shown behind it; the confirmation must be on every one of these pages.
  // It stays until the customer presses "Continue your Shopping".
  const confirmation = completedOrder ? (
    <ConfirmationModal
      order={completedOrder}
      onClose={() => {
        setCompletedOrder(null)
        navigate('/')
      }}
    />
  ) : null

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
        {confirmation}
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
        {confirmation}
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

  const handleRemovePoints = () => {
    setPointsInput(0)
    setPointsToUse(0)
  }

  // A change of quantity or a remove for one cart line. The buttons of that line stay disabled while the
  // request runs, and the server's message is shown under the line if the request fails.
  const runLineAction = async (itemId: number, action: () => Promise<unknown>) => {
    if (busyItemsRef.current.has(itemId)) return
    busyItemsRef.current.add(itemId)
    setBusyItemIds([...busyItemsRef.current])
    setItemErrors((previous) => {
      const next = { ...previous }
      delete next[itemId]
      return next
    })
    try {
      await action()
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Could not change your cart. Please try again.'
      setItemErrors((previous) => ({ ...previous, [itemId]: message }))
    } finally {
      busyItemsRef.current.delete(itemId)
      setBusyItemIds([...busyItemsRef.current])
    }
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
    // The points of the order were taken from the balance
    setGiftPoints(Math.max(0, (user.giftPoints ?? 0) - result.order.pointsUsed))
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
          {cart.items.map((item) => {
            const lineBusy = busyItemIds.includes(item.id)
            return (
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
                      disabled={lineBusy}
                      onClick={() =>
                        void runLineAction(item.id, () =>
                          item.quantity > 1 ? updateItem(item.id, item.quantity - 1) : removeItem(item.id),
                        )
                      }
                    >
                      −
                    </button>
                    <span className="quantity-value">{item.quantity}</span>
                    <button
                      type="button"
                      className="quantity-btn"
                      aria-label="Increase quantity"
                      disabled={lineBusy}
                      onClick={() => void runLineAction(item.id, () => updateItem(item.id, item.quantity + 1))}
                    >
                      +
                    </button>
                  </div>

                  <button
                    type="button"
                    className="btn-text-remove"
                    disabled={lineBusy}
                    onClick={() => void runLineAction(item.id, () => removeItem(item.id))}
                  >
                    Remove
                  </button>
                </div>
                {itemErrors[item.id] && (
                  <div className="message message-error" role="alert" style={{ marginTop: '0.5rem' }}>
                    <p>{itemErrors[item.id]}</p>
                  </div>
                )}
              </div>
            </article>
            )
          })}
        </div>
      </section>

      {/* Checkout Section: Address (left) & Grand Total (right) */}
      <div className="checkout-layout">
        {/* Address Column */}
        <section className="checkout-address-section" aria-labelledby="address-heading">
          <h2 id="address-heading">Address</h2>

          {addressLoadError && (
            <ErrorMessage message={addressLoadError} onRetry={() => void loadAddresses()} />
          )}

          {!addressLoadError && addresses.length > 0 && (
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

          {addressLoadError ? null : useSavedAddress && addresses.length > 0 ? (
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

            {/* The coupon, points and Pay Now stay on the screen when the quote fails (for example for a wrong
                coupon), so the customer can correct or remove the value. Pay Now is off until there is a quote. */}
            {(quote || quoteError) && (
              <div className="summary-details">
                {quote && (
                  <>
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
                  </>
                )}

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
                  {appliedCoupon && quote && (
                    <p className="coupon-applied-tag">Coupon applied: {appliedCoupon}</p>
                  )}
                </form>

                {/* Gift points */}
                {(quote?.giftPointsAvailable ?? user.giftPoints ?? 0) > 0 && (
                  <form onSubmit={handleApplyPoints} className="points-form">
                    <div className="points-input-group">
                      <label htmlFor="points-input" className="visually-hidden">
                        Gift Points (Available: {quote?.giftPointsAvailable ?? user.giftPoints ?? 0})
                      </label>
                      <input
                        id="points-input"
                        type="number"
                        min="0"
                        max={quote?.giftPointsAvailable ?? user.giftPoints ?? 0}
                        placeholder={`Gift points (Max: ${quote?.giftPointsAvailable ?? user.giftPoints ?? 0})`}
                        value={pointsInput || ''}
                        onChange={(e) => setPointsInput(Number(e.target.value))}
                      />
                      <button type="submit" className="btn btn-secondary btn-small">
                        Use Points
                      </button>
                      {pointsToUse > 0 && (
                        <button
                          type="button"
                          className="btn btn-secondary btn-small"
                          onClick={handleRemovePoints}
                        >
                          Remove Points
                        </button>
                      )}
                    </div>
                    {pointsToUse > 0 && quote && (
                      <p className="points-applied-tag">Using {quote.pointsUsed} Gift Points</p>
                    )}
                  </form>
                )}

                {quote && quote.discount > 0 && (
                  <div className="summary-row summary-discount">
                    <span>Discount</span>
                    <span className="summary-val">−{formatPrice(quote.discount)}</span>
                  </div>
                )}

                {quote && quote.pointsUsed > 0 && (
                  <div className="summary-row summary-discount">
                    <span>Gift Points Used</span>
                    <span className="summary-val">−{formatPrice(quote.pointsUsed)}</span>
                  </div>
                )}

                {quote && (
                  <>
                    <div className="summary-divider" />

                    <div className="summary-row summary-total">
                      <span>Total Amount</span>
                      <span className="summary-total-val">{formatPrice(quote.total)}</span>
                    </div>
                  </>
                )}

                <button
                  type="button"
                  className="btn btn-primary btn-block btn-pay"
                  onClick={handlePayNow}
                  disabled={creatingOrder || quoteLoading || !quote || Boolean(addressLoadError)}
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
      {confirmation}
    </div>
  )
}
