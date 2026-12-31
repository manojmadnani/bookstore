import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../context/CartContext'

function BookIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" aria-hidden="true">
      <rect x="3" y="4" width="18" height="16" rx="1" />
      <path d="M12 4v16M6 8h3M6 12h3M15 8h3M15 12h3" />
    </svg>
  )
}

function UserIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" aria-hidden="true">
      <circle cx="12" cy="12" r="9.5" />
      <circle cx="12" cy="10" r="3" />
      <path d="M6 18.5c1.5-3 4-4 6-4s4.5 1 6 4" />
    </svg>
  )
}

function CartIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" aria-hidden="true">
      <circle cx="9" cy="20" r="1.5" />
      <circle cx="18" cy="20" r="1.5" />
      <path d="M2.5 3.5h3l2.2 11.2a1.5 1.5 0 0 0 1.5 1.3h8.6a1.5 1.5 0 0 0 1.5-1.1L21.5 7H6.5" />
    </svg>
  )
}

function UserMenu() {
  const { user, signOut } = useAuth()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [signingOut, setSigningOut] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: PointerEvent) => {
      if (!menuRef.current?.contains(event.target as Node)) setOpen(false)
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false)
        buttonRef.current?.focus()
      }
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  if (!user) {
    return (
      <div className="header-guest">
        <Link to="/login" className="header-link">
          Sign in
        </Link>
        <Link to="/register" className="btn btn-primary btn-small">
          Register
        </Link>
      </div>
    )
  }

  const handleSignOut = async () => {
    setSigningOut(true)
    await signOut()
    setSigningOut(false)
    setOpen(false)
    navigate('/')
  }

  return (
    <div className="user-menu" ref={menuRef}>
      <button
        type="button"
        ref={buttonRef}
        className="icon-button"
        aria-haspopup="true"
        aria-expanded={open}
        aria-label={`User menu for ${user.firstName}`}
        onClick={() => setOpen((value) => !value)}
      >
        <UserIcon />
      </button>
      {open && (
        <div className="user-menu-panel">
          <p className="user-menu-name">
            {user.firstName} {user.lastName}
          </p>
          <p className="user-menu-email">{user.email}</p>
          <p className="user-menu-points">Gift Points: {user.giftPoints ?? 0}</p>
          <Link to="/orders" className="btn btn-secondary btn-block" onClick={() => setOpen(false)} style={{ marginBottom: '0.5rem' }}>
            My Orders
          </Link>
          <button type="button" className="btn btn-secondary btn-block" onClick={handleSignOut} disabled={signingOut}>
            {signingOut ? 'Signing out…' : 'Sign out'}
          </button>
        </div>
      )}
    </div>
  )
}

export function Header() {
  const { itemCount } = useCart()

  return (
    <header className="app-header">
      <div className="header-left">
        <Link to="/" className="brand">
          <BookIcon />
          <span>Book Worm</span>
        </Link>
        <nav className="header-nav" aria-label="Main navigation">
          <Link to="/orders" className="header-nav-link">
            My Orders
          </Link>
        </nav>
      </div>
      <div className="header-right">
        <Link to="/cart" className="icon-button header-cart" aria-label={`Shopping cart, ${itemCount} items`}>
          <CartIcon />
          {itemCount > 0 && <span className="cart-badge">{itemCount > 99 ? '99+' : itemCount}</span>}
        </Link>
        <UserMenu />
      </div>
    </header>
  )
}
