import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { latestVerificationLinkFor } from '@/api/mocks/mockEmailVerifications'
import { createTestWrapper, signInAs } from '@/testUtils'
import { accountRepository } from '../model/accountRepository'
import { useVerifyEmailViewModel, verifyEmailState } from './useVerifyEmailViewModel'

const EMAIL = 'ban.moi@demo.test'

async function registerAndReadLink(): Promise<string> {
  await accountRepository.register({ fullName: 'Bạn Mới', email: EMAIL, password: 'mat-khau-moi-1', studentId: '28880001', facultyId: 'f-se', className: 'KTPM2024.1' })
  const link = latestVerificationLinkFor(EMAIL)
  expect(link).toMatch(/^\/verify-email\?token=/)
  return link ?? ''
}

const user = () => db.users.find((candidate) => candidate.email === EMAIL)

describe('xác thực email (FR-ACC-01)', () => {
  it('kích hoạt tài khoản từ liên kết trên URL, mỗi liên kết dùng một lần', async () => {
    const link = await registerAndReadLink()
    expect(user()?.status).toBe('PENDING_VERIFICATION')
    const { wrapper } = createTestWrapper(link)
    const { result } = renderHook(() => useVerifyEmailViewModel(), { wrapper })
    await waitFor(() => expect(result.current.pending).toBe(false))
    expect(result.current.state).toBe('ready')

    act(() => result.current.submit())

    await waitFor(() => expect(result.current.state).toBe('done'))
    expect(user()?.status).toBe('ACTIVE')
    const token = new URL(link, window.location.origin).searchParams.get('token') ?? ''
    await expect(accountRepository.completeEmailVerification(token)).rejects.toMatchObject({ status: 422, code: 'VERIFICATION_LINK_USED' })
  })

  it('nêu liên kết sai', async () => {
    const { wrapper } = createTestWrapper('/verify-email?token=khong-co')
    const { result } = renderHook(() => useVerifyEmailViewModel(), { wrapper })
    await waitFor(() => expect(result.current.pending).toBe(false))

    act(() => result.current.submit())

    await waitFor(() => expect(result.current.state).toBe('notFound'))
  })

  it('đổi email chỉ có hiệu lực sau khi mở liên kết, đổi mật khẩu thì hủy yêu cầu', async () => {
    signInAs('u-ha')
    await accountRepository.requestEmailChange({ newEmail: 'ha.moi@demo.test', currentPassword: 'mat-khau-bat-ky' })
    const first = latestVerificationLinkFor('ha.moi@demo.test')
    expect(db.users.find((candidate) => candidate.id === 'u-ha')?.email).toBe('ha.le@demo.test')

    await accountRepository.changePassword({ currentPassword: 'mat-khau-bat-ky', newPassword: 'mat-khau-moi-1' })
    expect(latestVerificationLinkFor('ha.moi@demo.test')).toBeNull()
    expect((await accountRepository.getProfile()).pendingEmail).toBeNull()

    await accountRepository.requestEmailChange({ newEmail: 'ha.moi@demo.test', currentPassword: 'mat-khau-moi-1' })
    const second = latestVerificationLinkFor('ha.moi@demo.test')
    expect(second).not.toBe(first)
    await accountRepository.completeEmailVerification(new URL(second ?? '', window.location.origin).searchParams.get('token') ?? '')
    expect((await accountRepository.getProfile()).email).toBe('ha.moi@demo.test')
  })

  it('yêu cầu đổi email lần nữa trong 60 giây bị từ chối', async () => {
    signInAs('u-ha')
    await accountRepository.requestEmailChange({ newEmail: 'ha.moi@demo.test', currentPassword: 'mat-khau-bat-ky' })

    await expect(accountRepository.requestEmailChange({ newEmail: 'ha.khac@demo.test', currentPassword: 'mat-khau-bat-ky' })).rejects.toMatchObject({
      status: 429,
      code: 'TOO_MANY_REQUESTS',
    })
  })

  it('gửi lại thư chỉ khi đã đủ 15 phút, liên kết quá 24 giờ thì hết hạn', async () => {
    const link = await registerAndReadLink()
    await accountRepository.requestEmailVerification(EMAIL)
    expect(latestVerificationLinkFor(EMAIL)).toBe(link)

    const first = db.emailVerifications.at(-1)
    if (!first) throw new Error('thiếu liên kết')
    first.createdAt = new Date(Date.now() - 16 * 60_000).toISOString()
    first.expiresAt = new Date(Date.now() - 1000).toISOString()
    await expect(accountRepository.completeEmailVerification(first.token)).rejects.toMatchObject({ status: 422, code: 'VERIFICATION_LINK_EXPIRED' })

    await accountRepository.requestEmailVerification(EMAIL)
    expect(latestVerificationLinkFor(EMAIL)).not.toBe(link)
    await expect(accountRepository.completeEmailVerification(first.token)).rejects.toMatchObject({ code: 'VERIFICATION_LINK_USED' })
  })

  it('chọn màn hình theo token và lỗi của máy chủ', () => {
    expect(verifyEmailState({ token: '', done: false, error: null })).toBe('missing')
    expect(verifyEmailState({ token: 't', done: false, error: null })).toBe('ready')
    expect(verifyEmailState({ token: 't', done: false, error: new ApiError(409, { code: 'EMAIL_TAKEN' }) })).toBe('emailTaken')
    expect(verifyEmailState({ token: 't', done: false, error: new ApiError(0) })).toBe('ready')
    expect(verifyEmailState({ token: 't', done: false, error: new ApiError(422, { code: 'VERIFICATION_LINK_EXPIRED' }) })).toBe('expired')
    expect(verifyEmailState({ token: 't', done: true, error: null })).toBe('done')
  })
})
