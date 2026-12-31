import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api/client'
import { AuthProvider } from '../auth/AuthContext'
import { LoginPage } from '../pages/LoginPage'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    api: {
      ...actual.api,
      login: vi.fn(),
    },
  }
})

describe('LoginPage Component', () => {
  it('renders login fields and signs in successfully', async () => {
    const user = userEvent.setup()

    vi.mocked(api.login).mockResolvedValueOnce({
      accessToken: 'dummy-token',
      tokenType: 'Bearer',
      expiresIn: 3600,
      user: {
        id: 1,
        firstName: 'Asha',
        lastName: 'Rao',
        email: 'asha@example.com',
        role: 'CUSTOMER',
        giftPoints: 100,
        createdAt: '2026-01-01T00:00:00Z',
      },
    })

    render(
      <MemoryRouter>
        <AuthProvider>
          <LoginPage />
        </AuthProvider>
      </MemoryRouter>,
    )

    expect(screen.getByLabelText(/email/i)).toBeInTheDocument()
    expect(screen.getByLabelText(/password/i)).toBeInTheDocument()

    await user.type(screen.getByLabelText(/email/i), 'asha@example.com')
    await user.type(screen.getByLabelText(/password/i), 'password123')

    await user.click(screen.getByRole('button', { name: /^sign in$/i }))

    await waitFor(() => {
      expect(api.login).toHaveBeenCalledWith({
        email: 'asha@example.com',
        password: 'password123',
      })
    })
  })

  it('displays error message when credentials are wrong', async () => {
    const user = userEvent.setup()

    vi.mocked(api.login).mockRejectedValueOnce(
      new ApiError(401, 'INVALID_CREDENTIALS', 'Email or password is wrong.'),
    )

    render(
      <MemoryRouter>
        <AuthProvider>
          <LoginPage />
        </AuthProvider>
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText(/email/i), 'wrong@example.com')
    await user.type(screen.getByLabelText(/password/i), 'wrongpass')

    await user.click(screen.getByRole('button', { name: /^sign in$/i }))

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Email or password is wrong.')
    })
  })
})
