import { USE_MOCK } from '@/api/config'
import { httpClient } from '@/api/httpClient'
import type { PickedFile } from '@/api/commonTypes'
import type {
  ChangePasswordRequest,
  CompletePasswordResetRequest,
  CurrentUser,
  EmailChangeReceipt,
  EmailChangeRequest,
  LoginRequest,
  PasswordResetLink,
  Profile,
  RegisterRequest,
  RegisterResponse,
  UpdateProfileRequest,
} from './accountTypes'

export const accountRepository = {
  getMe: () => httpClient.get<CurrentUser>('/me'),
  login: (request: LoginRequest) => httpClient.post<CurrentUser>('/auth/login', request),
  logout: () => httpClient.post<void>('/auth/logout'),
  register: (request: RegisterRequest) => httpClient.post<RegisterResponse>('/auth/register', request),
  demoVerifyEmail: (email: string) => httpClient.post<{ verified: boolean }>('/auth/demo-verify-email', { email }),
  requestPasswordReset: (email: string) => httpClient.post<void>('/auth/password-reset-requests', { email }),
  getPasswordResetLink: (token: string) => httpClient.get<PasswordResetLink>(`/auth/password-resets/${encodeURIComponent(token)}`),
  completePasswordReset: (token: string, request: CompletePasswordResetRequest) =>
    httpClient.post<void>(`/auth/password-resets/${encodeURIComponent(token)}/completion`, request),
  getProfile: () => httpClient.get<Profile>('/me/profile'),
  updateProfile: (request: UpdateProfileRequest) => httpClient.patch<Profile>('/me/profile', request),
  uploadAvatar: (file: PickedFile) => {
    if (USE_MOCK) {
      return httpClient.post<Profile>('/me/avatar', { uri: file.uri })
    }
    const form = new FormData()
    form.append('file', { uri: file.uri, name: file.name, type: file.mimeType } as unknown as Blob)
    return httpClient.post<Profile>('/me/avatar', form)
  },
  requestEmailChange: (request: EmailChangeRequest) => httpClient.post<EmailChangeReceipt>('/me/email-change-requests', request),
  demoConfirmEmailChange: () => httpClient.post<Profile>('/me/email-change-requests/demo-confirm'),
  changePassword: (request: ChangePasswordRequest) => httpClient.post<void>('/me/password', request),
}
