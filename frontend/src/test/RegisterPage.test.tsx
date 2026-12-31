import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api/client'
import { AuthProvider } from '../auth/AuthContext'
import { RegisterPage } from '../pages/RegisterPage'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    api: {
      ...actual.api,
      register: vi.fn(),
      login: vi.fn(),
    },
  }
})

describe('RegisterPage Component', () => {
  it('renders all registration fields and submits successfully', async () => {
    const user = userEvent.setup()

    vi.mocked(api.register).mockResolvedValueOnce({
      id: 1,
      firstName: 'Asha',
      lastName: 'Rao',
      email: 'asha@example.com',
      role: 'CUSTOMER',
      giftPoints: 100,
      createdAt: '2026-01-01T00:00:00Z',
    })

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
          <RegisterPage />
        </AuthProvider>
      </MemoryRouter>,
    )

    expect(screen.getByLabelText(/first name/i)).toBeInTheDocument()
    expect(screen.getByLabelText(/last name/i)).toBeInTheDocument()
    expect(screen.getByLabelText(/email/i)).toBeInTheDocument()
    expect(screen.getByLabelText(/password/i)).toBeInTheDocument()

    await user.type(screen.getByLabelText(/first name/i), 'Asha')
    await user.type(screen.getByLabelText(/last name/i), 'Rao')
    await user.type(screen.getByLabelText(/email/i), 'asha@example.com')
    await user.type(screen.getByLabelText(/password/i), 'password123')

    await user.click(screen.getByRole('button', { name: /^register$/i }))

    await waitFor(() => {
      expect(api.register).toHaveBeenCalledWith({
        firstName: 'Asha',
        lastName: 'Rao',
        email: 'asha@example.com',
        password: 'password123',
      })
    })
  })

  it('displays error message when email is already registered', async () => {
    const user = userEvent.setup()

    vi.mocked(api.register).mockRejectedValueOnce(
      new ApiError(409, 'EMAIL_ALREADY_REGISTERED', 'An account with this email already exists.'),
    )

    render(
      <MemoryRouter>
        <AuthProvider>
          <RegisterPage />
        </AuthProvider>
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText(/first name/i), 'Asha')
    await user.type(screen.getByLabelText(/last name/i), 'Rao')
    await user.type(screen.getByLabelText(/email/i), 'asha@example.com')
    await user.type(screen.getByLabelText(/password/i), 'password123')

    await user.click(screen.getByRole('button', { name: /^register$/i }))

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('An account with this email already exists.')
    })
  })
})
