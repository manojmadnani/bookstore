import { Link } from 'react-router-dom'
import type { Book } from '../api/types'
import { formatDeliveryDate, formatLabel, formatPrice } from '../lib/format'
import { Cover } from './Cover'

export function BookCard({ book }: { book: Book }) {
  return (
    <article className="book-card">
      <Link to={`/books/${book.id}`} className="book-card-cover" tabIndex={-1} aria-hidden="true">
        <Cover book={book} />
      </Link>
      <div className="book-card-body">
        <h3 className="book-card-title">
          <Link to={`/books/${book.id}`}>{book.title}</Link>
        </h3>
        <p className="book-card-author">by {book.author}</p>
        <p className="book-card-description">{book.description}</p>
        <p className="book-card-format">{formatLabel(book.format)}</p>
        <ul className="category-links" aria-label="Categories">
          {book.categories.map((category) => (
            <li key={category.id}>
              <Link to={`/?categoryId=${category.id}`}>{category.name}</Link>
            </li>
          ))}
        </ul>
        <p className="price">{formatPrice(book.price)}</p>
        <p className="delivery">
          Delivery by <strong>{formatDeliveryDate(book.estimatedDeliveryDate)}</strong>
        </p>
      </div>
    </article>
  )
}
