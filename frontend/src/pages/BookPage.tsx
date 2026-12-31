import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../context/CartContext'
import { BookCard } from '../components/BookCard'
import { Cover } from '../components/Cover'
import { Empty, ErrorMessage, Loading } from '../components/Status'
import { useFetch } from '../hooks/useFetch'
import { formatDeliveryDate, formatLabel, formatPrice } from '../lib/format'

const RELATED_SIZE = 3

function RelatedReads({ bookId }: { bookId: number }) {
  const { data, error, loading, reload } = useFetch((signal) => api.listRelatedBooks(bookId, RELATED_SIZE, signal), [bookId])
  return (
    <aside className="related" aria-labelledby="related-heading">
      <h2 id="related-heading">Related Reads</h2>
      {loading && <Loading label="Loading related books…" />}
      {error && <ErrorMessage message={error} onRetry={reload} />}
      {data && data.items.length === 0 && <Empty>No related books yet.</Empty>}
      {data?.items.map((book) => (
        <BookCard key={book.id} book={book} />
      ))}
    </aside>
  )
}

export function BookPage() {
  const params = useParams()
  const bookId = Number(params.id)
  const validId = Number.isInteger(bookId) && bookId > 0
  const { user } = useAuth()
  const { addItem } = useCart()
  const navigate = useNavigate()
  const location = useLocation()
  const [adding, setAdding] = useState(false)
  const [cartMessage, setCartMessage] = useState<{ text: string; error: boolean } | null>(null)

  const book = useFetch(
    (signal) => (validId ? api.getBook(bookId, signal) : Promise.reject(new ApiError(404, 'NOT_FOUND', 'This book was not found.'))),
    [bookId],
  )

  useEffect(() => {
    setCartMessage(null)
    window.scrollTo(0, 0)
  }, [bookId])

  const addToCart = async () => {
    if (!user) {
      navigate('/login', { state: { from: location.pathname, notice: 'Sign in to add books to your cart.' } })
      return
    }
    setAdding(true)
    setCartMessage(null)
    try {
      await addItem(bookId, 1)
      setCartMessage({ text: 'Added to your cart.', error: false })
    } catch (error) {
      const text = error instanceof ApiError ? error.message : 'Could not add the book to your cart.'
      setCartMessage({ text, error: true })
    } finally {
      setAdding(false)
    }
  }

  if (book.loading && !book.data) {
    return (
      <div className="page">
        <Loading label="Loading book…" />
      </div>
    )
  }
  if (book.error || !book.data) {
    return (
      <div className="page">
        <ErrorMessage message={book.error ?? 'This book was not found.'} onRetry={validId ? book.reload : undefined} />
        <p>
          <Link to="/">Back to the catalogue</Link>
        </p>
      </div>
    )
  }

  const data = book.data
  const firstCategory = data.categories[0]
  const outOfStock = data.stock === 0

  return (
    <div className="page">
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <ol>
          <li>
            <Link to="/">Home</Link>
          </li>
          {firstCategory && (
            <li>
              <Link to={`/?categoryId=${firstCategory.id}`}>{firstCategory.name}</Link>
            </li>
          )}
          <li aria-current="page">{data.title}</li>
        </ol>
      </nav>

      <div className="book-layout">
        <article className="book-detail">
          <Cover book={data} large />
          <div className="book-info">
            <h1>{data.title}</h1>
            <p className="book-author">by {data.author}</p>
            <p className="book-description">{data.description}</p>
            <p>
              Published by: <Link to={`/?brandId=${data.brand.id}`}>{data.brand.name}</Link>
            </p>
            <p className="book-card-format">{formatLabel(data.format)}</p>
            <ul className="category-links" aria-label="Categories">
              {data.categories.map((category) => (
                <li key={category.id}>
                  <Link to={`/?categoryId=${category.id}`}>{category.name}</Link>
                </li>
              ))}
            </ul>
            <p className="price price-large">{formatPrice(data.price)}</p>
            <p className="delivery">
              Delivery by <strong>{formatDeliveryDate(data.estimatedDeliveryDate)}</strong>
            </p>
            <div className="book-actions">
              <button type="button" className="btn btn-primary" onClick={addToCart} disabled={adding || outOfStock}>
                {adding ? 'Adding…' : outOfStock ? 'Out of stock' : 'Add to Cart'}
              </button>
            </div>
            {cartMessage && (
              <p
                className={cartMessage.error ? 'message message-error' : 'message message-ok'}
                role={cartMessage.error ? 'alert' : 'status'}
              >
                {cartMessage.text}
              </p>
            )}
            <dl className="book-facts">
              <div>
                <dt>Language</dt>
                <dd>
                  <Link to={`/?language=${encodeURIComponent(data.language)}`}>{data.language}</Link>
                </dd>
              </div>
              <div>
                <dt>Sells</dt>
                <dd>
                  <strong>{data.copiesSold.toLocaleString('en-IN')} copies sold</strong>
                </dd>
              </div>
            </dl>
          </div>
        </article>

        <RelatedReads bookId={bookId} />
      </div>
    </div>
  )
}
