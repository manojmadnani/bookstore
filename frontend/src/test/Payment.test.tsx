import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { PaymentModal } from '../components/PaymentModal'
import type { Order } from '../api/types'

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>()
  return {
    ...actual,
    api: {
      ...actual.api,
      payOrder: vi.fn(),
    },
  }
})

const sampleOrder: Order = {
  id: 42,
  status: 'PENDING_PAYMENT',
  shippingAddress: {
    firstName: 'Asha',
    lastName: 'Rao',
    email: 'asha@example.com',
    phone: '+919876543210',
    addressLine: '123 Main St',
    city: 'Bengaluru',
    state: 'Karnataka',
    country: 'India',
    pinCode: '560001',
  },
  items: [
    {
      bookId: 1,
      title: 'Joy of Minimalism',
      unitPrice: 149.0,
      quantity: 1,
      lineTotal: 149.0,
    },
  ],
  subtotal: 149.0,
  tax: 17.88,
  deliveryCharge: 0.0,
  couponCode: null,
  discount: 0.0,
  pointsUsed: 0,
  total: 166.88,
  estimatedDeliveryDate: '2026-07-21',
  createdAt: '2026-01-01T12:00:00Z',
  confirmedAt: null,
  cancelledAt: null,
}

describe('PaymentModal Component & Simulated Decline Flow', () => {
  it('renders payment methods, indicates simulation, and excludes card/cvv fields', () => {
    render(
      <PaymentModal
        order={sampleOrder}
        onSuccess={vi.fn()}
        onClose={vi.fn()}
      />,
    )

    expect(screen.getByText(/complete payment/i)).toBeInTheDocument()
    expect(screen.getByText(/payable amount: ₹166.88/i)).toBeInTheDocument()
    expect(screen.getByText(/simulated payment/i)).toBeInTheDocument()

    // Payment method tabs
    expect(screen.getByRole('tab', { name: /credit card/i })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /debit card/i })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /upi/i })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /wallet/i })).toBeInTheDocument()

    // No card number or CVV fields per requirements
    expect(screen.queryByLabelText(/card number/i)).not.toBeInTheDocument()
    expect(screen.queryByLabelText(/cvv/i)).not.toBeInTheDocument()
  })

  it('handles declined payment, shows server message, and allows retry', async () => {
    const user = userEvent.setup()
    const onSuccess = vi.fn()
    const onClose = vi.fn()

    // Mock decline response (201 with status DECLINED)
    vi.mocked(api.payOrder).mockResolvedValueOnce({
      payment: {
        id: 101,
        orderId: 42,
        method: 'CREDIT_CARD',
        status: 'DECLINED',
        amount: 166.88,
        reference: 'pay_ref_123',
        createdAt: '2026-01-01T12:05:00Z',
        refundedAt: null,
      },
      order: sampleOrder,
    })

    render(
      <PaymentModal
        order={sampleOrder}
        onSuccess={onSuccess}
        onClose={onClose}
      />,
    )

    // Select Test Decline
    const declineRadio = screen.getByLabelText(/test decline/i)
    await user.click(declineRadio)

    // Submit payment
    const payBtn = screen.getByRole('button', { name: /pay now/i })
    await user.click(payBtn)

    await waitFor(() => {
      expect(api.payOrder).toHaveBeenCalledWith(42, {
        method: 'CREDIT_CARD',
        token: 'tok_decline',
      })
    })

    // Verify decline message is shown and onSuccess was NOT called
    expect(
      screen.getByText(/payment was declined by the simulated provider\. please try again\./i),
    ).toBeInTheDocument()
    expect(onSuccess).not.toHaveBeenCalled()

    // Now mock success for retry
    vi.mocked(api.payOrder).mockResolvedValueOnce({
      payment: {
        id: 102,
        orderId: 42,
        method: 'CREDIT_CARD',
        status: 'SUCCESS',
        amount: 166.88,
        reference: 'pay_ref_124',
        createdAt: '2026-01-01T12:06:00Z',
        refundedAt: null,
      },
      order: {
        ...sampleOrder,
        status: 'CONFIRMED',
        confirmedAt: '2026-01-01T12:06:00Z',
      },
    })

    // Switch back to Test Success and retry
    const successRadio = screen.getByLabelText(/test success/i)
    await user.click(successRadio)
    await user.click(screen.getByRole('button', { name: /pay now/i }))

    await waitFor(() => {
      expect(api.payOrder).toHaveBeenCalledWith(42, {
        method: 'CREDIT_CARD',
        token: 'tok_success',
      })
      expect(onSuccess).toHaveBeenCalled()
    })
  })
})
