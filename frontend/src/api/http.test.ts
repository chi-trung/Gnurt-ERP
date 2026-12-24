import { AxiosError, AxiosHeaders } from 'axios'
import { describe, expect, it } from 'vitest'
import { extractApiErrorMessage } from './http'

describe('extractApiErrorMessage', () => {
  it('parses standard backend error envelope with traceId', () => {
    const error = new AxiosError(
      'Request failed with status code 422',
      'ERR_BAD_REQUEST',
      undefined,
      undefined,
      {
        status: 422,
        statusText: 'Unprocessable Entity',
        headers: {},
        config: { headers: new AxiosHeaders() },
        data: {
          success: false,
          error: {
            code: 'INSUFFICIENT_STOCK',
            message: 'Available stock is 3, requested 5.',
          },
          timestamp: '2026-12-24T16:00:00Z',
          traceId: 'abc12345',
        },
      },
    )

    expect(extractApiErrorMessage(error)).toEqual({
      code: 'INSUFFICIENT_STOCK',
      message: 'Available stock is 3, requested 5.',
      traceId: 'abc12345',
    })
  })

  it('handles plain Error instances safely', () => {
    expect(extractApiErrorMessage(new Error('Network down'))).toEqual({
      code: 'UNKNOWN_ERROR',
      message: 'Network down',
    })
  })
})
