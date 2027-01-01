import { ApiError, ConnectionError } from './api/client.ts'
import { withReadableCodes } from './labels.ts'

export function describeChangeError(error: Error): string {
  if (error instanceof ConnectionError) {
    return 'No connection to the server. Your change may not have been saved. Check the current data before you try again.'
  }
  if (!(error instanceof ApiError)) {
    return 'Something went wrong. Reload the page and try again.'
  }
  switch (error.code) {
    case 'STALE_VERSION':
      return 'Someone else changed this in the meantime. This page now shows the latest data. Check it, then try again.'
    case 'CSRF_TOKEN_INVALID':
      return 'Your login has changed. Reload the page and try again.'
    case 'BAD_REQUEST':
      return Object.keys(error.fieldErrors).length > 0
        ? 'Some input is not valid. Correct the marked fields.'
        : withReadableCodes(error.message)
    default:
      return withReadableCodes(error.message)
  }
}

export function fieldError(error: Error | null, field: string): string | undefined {
  return error instanceof ApiError ? error.fieldErrors[field] : undefined
}

export function describeLoadError(error: Error): string {
  return error instanceof ConnectionError
    ? 'No connection to the server. The data on this page may be missing or out of date.'
    : error.message
}
