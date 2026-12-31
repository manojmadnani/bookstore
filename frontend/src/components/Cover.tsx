import { coverColour } from '../lib/format'
import type { Book } from '../api/types'

// A plain colour with the title. The title is also written next to it, so this is hidden from screen readers.
export function Cover({ book, large = false }: { book: Book; large?: boolean }) {
  return (
    <div
      className={large ? 'cover cover-large' : 'cover'}
      style={{ backgroundColor: coverColour(book.id) }}
      aria-hidden="true"
    >
      <span>{book.title}</span>
    </div>
  )
}
