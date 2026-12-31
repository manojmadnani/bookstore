import { Link, Route, Routes } from 'react-router-dom'
import { Header } from './components/Header'
import { BookPage } from './pages/BookPage'
import { CataloguePage } from './pages/CataloguePage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'

export default function App() {
  return (
    <>
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <Header />
      <main id="main">
        <Routes>
          <Route path="/" element={<CataloguePage />} />
          <Route path="/books/:id" element={<BookPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route
            path="*"
            element={
              <div className="page">
                <h1>Page not found</h1>
                <p>
                  <Link to="/">Back to the catalogue</Link>
                </p>
              </div>
            }
          />
        </Routes>
      </main>
    </>
  )
}
