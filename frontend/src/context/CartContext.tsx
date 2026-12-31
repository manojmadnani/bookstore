import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { api, ApiError, SIGNED_OUT_EVENT } from '../api/client'
import type { Cart, CartItem } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { clearSession } from '../auth/session'

interface CartContextValue {
  cart: Cart | null
  itemCount: number
  loading: boolean
  refreshCart: () => Promise<Cart | null>
  addItem: (bookId: number, quantity: number) => Promise<CartItem>
  updateItem: (id: number, quantity: number) => Promise<CartItem>
  removeItem: (id: number) => Promise<void>
  clearCart: () => void
}

const CartContext = createContext<CartContextValue | null>(null)

export function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  // Only the id matters here: a change of the gift points must not reload the cart.
  const userId = user?.id ?? null
  const [cart, setCart] = useState<Cart | null>(null)
  const [loading, setLoading] = useState(false)

  const refreshCart = useCallback(async () => {
    if (userId === null) {
      setCart(null)
      return null
    }
    setLoading(true)
    try {
      const data = await api.getCart()
      setCart(data)
      return data
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        clearSession()
        window.dispatchEvent(new Event(SIGNED_OUT_EVENT))
      }
      setCart(null)
      return null
    } finally {
      setLoading(false)
    }
  }, [userId])

  useEffect(() => {
    if (userId !== null) {
      void refreshCart()
    } else {
      setCart(null)
    }
  }, [userId, refreshCart])

  useEffect(() => {
    const onSignedOut = () => setCart(null)
    window.addEventListener(SIGNED_OUT_EVENT, onSignedOut)
    return () => window.removeEventListener(SIGNED_OUT_EVENT, onSignedOut)
  }, [])

  const addItem = useCallback(
    async (bookId: number, quantity: number) => {
      const item = await api.addCartItem(bookId, quantity)
      await refreshCart()
      return item
    },
    [refreshCart],
  )

  const updateItem = useCallback(
    async (id: number, quantity: number) => {
      const item = await api.updateCartItem(id, quantity)
      await refreshCart()
      return item
    },
    [refreshCart],
  )

  const removeItem = useCallback(
    async (id: number) => {
      await api.deleteCartItem(id)
      await refreshCart()
    },
    [refreshCart],
  )

  const clearCart = useCallback(() => {
    setCart(null)
  }, [])

  const itemCount = useMemo(() => {
    if (!cart) return 0
    return cart.items.reduce((sum, item) => sum + item.quantity, 0)
  }, [cart])

  const value = useMemo(
    () => ({
      cart,
      itemCount,
      loading,
      refreshCart,
      addItem,
      updateItem,
      removeItem,
      clearCart,
    }),
    [cart, itemCount, loading, refreshCart, addItem, updateItem, removeItem, clearCart],
  )

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}

export function useCart(): CartContextValue {
  const context = useContext(CartContext)
  if (!context) {
    throw new Error('useCart must be used within a CartProvider')
  }
  return context
}
