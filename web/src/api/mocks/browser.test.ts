import { afterEach, describe, expect, it, vi } from 'vitest'
import { startMockApi } from './browser'

const originalFetch = window.fetch
let stopMock: (() => void) | undefined

afterEach(() => {
  stopMock?.()
  stopMock = undefined
  window.fetch = originalFetch
  vi.restoreAllMocks()
})

function mockWithNetwork(network: typeof fetch) {
  window.fetch = network
  stopMock = startMockApi()
}

describe('startMockApi', () => {
  it('trả lời request API bằng handler ngay trong trang, không gọi mạng', async () => {
    const network = vi.fn<typeof fetch>()
    mockWithNetwork(network)
    const response = await window.fetch('/api/v1/me')
    expect(response.status).toBe(401)
    expect(network).not.toHaveBeenCalled()
  })

  it('request ngoài API vẫn đi qua fetch gốc', async () => {
    const network = vi.fn<typeof fetch>(async () => new Response('ok'))
    mockWithNetwork(network)
    await window.fetch('/favicon.svg')
    expect(network).toHaveBeenCalledOnce()
  })

  it('route chưa có handler trả 404 thay vì đi ra máy chủ thật', async () => {
    const network = vi.fn<typeof fetch>()
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined)
    mockWithNetwork(network)
    const response = await window.fetch('/api/v1/khong-co-route')
    expect(response.status).toBe(404)
    expect(network).not.toHaveBeenCalled()
    expect(warn).toHaveBeenCalledOnce()
  })

  it('gỡ mock thì request API lại đi qua fetch gốc', async () => {
    const network = vi.fn<typeof fetch>(async () => new Response(null, { status: 204 }))
    mockWithNetwork(network)
    stopMock?.()
    stopMock = undefined
    await window.fetch('/api/v1/me')
    expect(network).toHaveBeenCalledOnce()
  })
})
