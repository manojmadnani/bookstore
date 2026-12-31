import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../api/client'

export interface FetchState<T> {
  data: T | null
  error: string | null
  loading: boolean
  reload: () => void
}

// Runs `load` when `deps` change, cancels the old request and keeps loading / error state.
export function useFetch<T>(load: (signal: AbortSignal) => Promise<T>, deps: unknown[]): FetchState<T> {
  const [state, setState] = useState<{ data: T | null; error: string | null; loading: boolean }>({
    data: null,
    error: null,
    loading: true,
  })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    setState((previous) => ({ ...previous, error: null, loading: true }))
    load(controller.signal).then(
      (data) => {
        // An answer for a request that was cancelled (or whose page is gone) must not replace newer state.
        if (controller.signal.aborted) return
        setState({ data, error: null, loading: false })
      },
      (error: unknown) => {
        if (controller.signal.aborted) return
        const message = error instanceof ApiError ? error.message : 'Something went wrong. Please try again.'
        setState({ data: null, error: message, loading: false })
      },
    )
    return () => controller.abort()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, attempt])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])
  return { ...state, reload }
}
