import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { BookFormat, BookPage, BookSearch, BookSort } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { BookCard } from '../components/BookCard'
import { Empty, ErrorMessage, Loading } from '../components/Status'
import { useFetch } from '../hooks/useFetch'
import { FORMATS, formatLabel } from '../lib/format'

const ROW_SIZE = 3
const RESULTS_SIZE = 12
const DEFAULT_SORT: BookSort = 'launch_date_desc'

const SORTS: { value: BookSort; label: string }[] = [
  { value: 'launch_date_desc', label: 'Newest' },
  { value: 'copies_sold_desc', label: 'Best selling' },
  { value: 'price_asc', label: 'Price: low to high' },
  { value: 'price_desc', label: 'Price: high to low' },
  { value: 'title_asc', label: 'Title: A to Z' },
  { value: 'title_desc', label: 'Title: Z to A' },
]

// The key goes into the address as "min-max"; an empty side is open.
const PRICE_RANGES = [
  { key: '0-199.99', label: 'Under ₹200', min: 0, max: 199.99 },
  { key: '200-399.99', label: '₹200 to ₹399.99', min: 200, max: 399.99 },
  { key: '400-599.99', label: '₹400 to ₹599.99', min: 400, max: 599.99 },
  { key: '600-', label: '₹600 and above', min: 600, max: undefined },
]

function positiveInt(value: string | null): number | undefined {
  const number = Number(value)
  return value && Number.isInteger(number) && number > 0 ? number : undefined
}

// Turns the address into a search for GET /books. Values that are not valid are ignored.
function readSearch(params: URLSearchParams) {
  const q = params.get('q')?.trim().slice(0, 100) || undefined
  const format = FORMATS.find((value) => value === params.get('format'))
  const sort = SORTS.find((value) => value.value === params.get('sort'))?.value
  const price = PRICE_RANGES.find((range) => range.key === params.get('price'))
  const search: BookSearch = {
    q,
    categoryId: positiveInt(params.get('categoryId')),
    brandId: positiveInt(params.get('brandId')),
    language: params.get('language') || undefined,
    format: format as BookFormat | undefined,
    minPrice: price?.min,
    maxPrice: price?.max,
    sort,
    page: positiveInt(params.get('page')) ?? 1,
  }
  const filtered = Boolean(
    q ||
      search.categoryId ||
      search.brandId ||
      search.language ||
      format ||
      price ||
      (sort && sort !== DEFAULT_SORT),
  )
  return { search, filtered, priceKey: price?.key ?? '' }
}

function BookRow({ title, load, deps, emptyText }: {
  title: string
  load: (signal: AbortSignal) => Promise<BookPage>
  deps: unknown[]
  emptyText: string
}) {
  const { data, error, loading, reload } = useFetch(load, deps)
  const headingId = `row-${title.replace(/\W+/g, '-').toLowerCase()}`
  return (
    <section className="book-row" aria-labelledby={headingId}>
      <h2 id={headingId}>{title}</h2>
      {loading && <Loading label={`Loading ${title.toLowerCase()}…`} />}
      {error && <ErrorMessage message={error} onRetry={reload} />}
      {data && data.items.length === 0 && <Empty>{emptyText}</Empty>}
      {data && data.items.length > 0 && (
        <div className="book-grid">
          {data.items.map((book) => (
            <BookCard key={book.id} book={book} />
          ))}
        </div>
      )}
    </section>
  )
}

export function CataloguePage() {
  const { user } = useAuth()
  const [params, setParams] = useSearchParams()
  const { search, filtered, priceKey } = readSearch(params)
  const [searchText, setSearchText] = useState(search.q ?? '')

  const categories = useFetch((signal) => api.listCategories(signal), [])
  const brands = useFetch((signal) => api.listBrands(signal), [])
  // The API has no list of languages, so they are taken from the catalogue itself.
  const languageSource = useFetch((signal) => api.searchBooks({ size: 100 }, signal), [])

  const languages = useMemo(() => {
    const found = new Set((languageSource.data?.items ?? []).map((book) => book.language))
    if (search.language) found.add(search.language)
    return [...found].sort((a, b) => a.localeCompare(b))
  }, [languageSource.data, search.language])

  // Keep the box in step with the address (for example after "Clear" or the back button).
  useEffect(() => setSearchText(search.q ?? ''), [search.q])

  const results = useFetch(
    (signal) => (filtered ? api.searchBooks({ ...search, size: RESULTS_SIZE }, signal) : Promise.resolve(null)),
    [params.toString(), filtered],
  )

  const update = (changes: Record<string, string>) => {
    const next = new URLSearchParams(params)
    for (const [key, value] of Object.entries(changes)) {
      if (value) next.set(key, value)
      else next.delete(key)
    }
    if (!('page' in changes)) next.delete('page')
    setParams(next)
  }

  const onSearch = (event: FormEvent) => {
    event.preventDefault()
    update({ q: searchText.trim() })
  }

  const selectedCategory = categories.data?.find((category) => category.id === search.categoryId)

  return (
    <div className="catalogue">
      <nav className="category-menu" aria-label="Categories">
        <ul>
          <li>
            <Link to="/" aria-current={!search.categoryId ? 'page' : undefined}>
              All
            </Link>
          </li>
          {categories.data?.map((category) => (
            <li key={category.id}>
              <Link
                to={`/?categoryId=${category.id}`}
                aria-current={search.categoryId === category.id ? 'page' : undefined}
              >
                {category.name}
              </Link>
            </li>
          ))}
        </ul>
        {categories.loading && <Loading label="Loading categories…" />}
        {categories.error && <ErrorMessage message={categories.error} onRetry={categories.reload} />}
      </nav>

      <div className="catalogue-main">
        <h1 className="visually-hidden">Book catalogue</h1>

        <form className="filters" role="search" onSubmit={onSearch}>
          <div className="field field-search">
            <label htmlFor="filter-q">Search you want to read here</label>
            <div className="search-box">
              <input
                id="filter-q"
                type="search"
                placeholder="Title, author or ISBN"
                maxLength={100}
                value={searchText}
                onChange={(event) => setSearchText(event.target.value)}
              />
              <button type="submit" className="icon-button" aria-label="Search">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <circle cx="11" cy="11" r="7" />
                  <path d="M16.500 16.500 21 21" />
                </svg>
              </button>
            </div>
          </div>

          <div className="field">
            <label htmlFor="filter-language">Language</label>
            <select id="filter-language" value={search.language ?? ''} onChange={(e) => update({ language: e.target.value })}>
              <option value="">All</option>
              {languages.map((language) => (
                <option key={language} value={language}>
                  {language}
                </option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="filter-format">Format</label>
            <select id="filter-format" value={search.format ?? ''} onChange={(e) => update({ format: e.target.value })}>
              <option value="">All</option>
              {FORMATS.map((format) => (
                <option key={format} value={format}>
                  {formatLabel(format)}
                </option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="filter-brand">Brand</label>
            <select id="filter-brand" value={search.brandId ?? ''} onChange={(e) => update({ brandId: e.target.value })}>
              <option value="">All</option>
              {brands.data?.map((brand) => (
                <option key={brand.id} value={brand.id}>
                  {brand.name}
                </option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="filter-price">Price range</label>
            <select id="filter-price" value={priceKey} onChange={(e) => update({ price: e.target.value })}>
              <option value="">All</option>
              {PRICE_RANGES.map((range) => (
                <option key={range.key} value={range.key}>
                  {range.label}
                </option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="filter-sort">Sort by</label>
            <select id="filter-sort" value={search.sort ?? DEFAULT_SORT} onChange={(e) => update({ sort: e.target.value === DEFAULT_SORT ? '' : e.target.value })}>
              {SORTS.map((sort) => (
                <option key={sort.value} value={sort.value}>
                  {sort.label}
                </option>
              ))}
            </select>
          </div>
        </form>

        {brands.error && <ErrorMessage message={brands.error} onRetry={brands.reload} />}

        {filtered ? (
          <section className="results" aria-labelledby="results-heading">
            <div className="results-head">
              <h2 id="results-heading">{selectedCategory && !search.q ? selectedCategory.name : 'Matching books'}</h2>
              <Link to="/" className="btn btn-secondary btn-small">
                Clear search and filters
              </Link>
            </div>
            {results.loading && <Loading label="Searching…" />}
            {results.error && <ErrorMessage message={results.error} onRetry={results.reload} />}
            {results.data && (
              <>
                <p className="results-count" role="status">
                  {results.data.totalItems === 0
                    ? 'No books match.'
                    : `${results.data.totalItems} ${results.data.totalItems === 1 ? 'book' : 'books'} found`}
                </p>
                {results.data.items.length === 0 ? (
                  <Empty>No books match your search or filters. Try something different or clear them.</Empty>
                ) : (
                  <div className="book-grid">
                    {results.data.items.map((book) => (
                      <BookCard key={book.id} book={book} />
                    ))}
                  </div>
                )}
                {results.data.totalPages > 1 && (
                  <nav className="pager" aria-label="Pages">
                    <button
                      type="button"
                      className="btn btn-secondary"
                      disabled={results.data.page <= 1}
                      onClick={() => update({ page: String(results.data!.page - 1) })}
                    >
                      Previous
                    </button>
                    <span>
                      Page {results.data.page} of {results.data.totalPages}
                    </span>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      disabled={results.data.page >= results.data.totalPages}
                      onClick={() => update({ page: String(results.data!.page + 1) })}
                    >
                      Next
                    </button>
                  </nav>
                )}
              </>
            )}
          </section>
        ) : (
          <>
            {user && (
              <BookRow
                title="Recommended for You"
                load={(signal) => api.listRecommendations(ROW_SIZE, signal)}
                deps={[user.id]}
                emptyText="No recommendations yet."
              />
            )}
            <BookRow
              title="Bestsellers"
              load={(signal) => api.listBestsellers(ROW_SIZE, signal)}
              deps={[]}
              emptyText="No bestsellers yet."
            />
            <BookRow
              title="New Launches"
              load={(signal) => api.listNewLaunches(ROW_SIZE, signal)}
              deps={[]}
              emptyText="No new launches yet."
            />
          </>
        )}
      </div>
    </div>
  )
}
