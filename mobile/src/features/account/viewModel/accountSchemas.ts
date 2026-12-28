import { z } from 'zod'
import { formatDate, parseVnDate } from '@/shared/format/formatDate'
import { utf8Length } from '@/shared/lib/utf8'
import type { Profile, UpdateProfileRequest } from '../model/accountTypes'

const EMAIL_MAX = 254
const PASSWORD_MAX_BYTES = 72
const PHONE_PATTERN = /^0\d{9}$/
const DATE_TEXT = /^\d{2}\/\d{2}\/\d{4}$/
const EARLIEST_BIRTH_DATE = '1900-01-01'

export const emailSchema = z
  .string()
  .trim()
  .min(1, 'Vui lòng nhập email.')
  .max(EMAIL_MAX, `Email tối đa ${EMAIL_MAX} ký tự.`)
  .email('Email không hợp lệ.')

export const newPasswordSchema = z
  .string()
  .min(8, 'Mật khẩu cần ít nhất 8 ký tự.')
  .refine((value) => utf8Length(value) <= PASSWORD_MAX_BYTES, 'Mật khẩu quá dài: tối đa 72 ký tự, mỗi chữ có dấu tính là 2–3 ký tự.')

const fullNameSchema = z.string().trim().min(2, 'Họ tên cần ít nhất 2 ký tự.').max(100, 'Họ tên tối đa 100 ký tự.')
const studentFields = {
  studentId: z.string().trim().min(1, 'Nhập MSSV.').regex(/^[A-Za-z0-9]{5,20}$/, 'MSSV gồm 5–20 chữ hoặc số.'),
  facultyId: z.string().min(1, 'Chọn khoa.'),
  className: z.string().min(1, 'Chọn lớp.'),
}
const anyStudentFields = { studentId: z.string(), facultyId: z.string(), className: z.string() }

export const loginSchema = z.object({
  email: emailSchema,
  password: z.string().min(1, 'Vui lòng nhập mật khẩu.'),
})
export type LoginValues = z.infer<typeof loginSchema>

export const registerSchema = z
  .object({
    fullName: fullNameSchema,
    email: emailSchema,
    ...studentFields,
    password: newPasswordSchema,
    confirmPassword: z.string().min(1, 'Vui lòng nhập lại mật khẩu.'),
  })
  .refine((v) => v.password === v.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu nhập lại không khớp.',
  })
export type RegisterValues = z.infer<typeof registerSchema>

export const forgotPasswordSchema = z.object({ email: emailSchema })
export type ForgotPasswordValues = z.infer<typeof forgotPasswordSchema>

export const resetPasswordSchema = z
  .object({
    newPassword: newPasswordSchema,
    confirmPassword: z.string().min(1, 'Vui lòng nhập lại mật khẩu mới.'),
  })
  .refine((v) => v.newPassword === v.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu nhập lại không khớp.',
  })
export type ResetPasswordValues = z.infer<typeof resetPasswordSchema>

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Vui lòng nhập mật khẩu hiện tại.'),
    newPassword: newPasswordSchema,
    confirmPassword: z.string().min(1, 'Vui lòng nhập lại mật khẩu mới.'),
  })
  .refine((v) => v.newPassword === v.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu nhập lại không khớp.',
  })
  .refine((v) => v.newPassword !== v.currentPassword, {
    path: ['newPassword'],
    message: 'Mật khẩu mới phải khác mật khẩu hiện tại.',
  })
export type ChangePasswordValues = z.infer<typeof changePasswordSchema>

/** Bỏ dấu cách, dấu chấm, gạch ngang người dùng hay gõ giữa các nhóm số. */
export const normalizePhone = (value: string): string => value.replace(/[\s.-]/g, '')

/** FR-ACC-05: `today` dạng yyyy-mm-dd theo giờ Việt Nam. Chỉ tài khoản người dùng mới phải có MSSV, khoa, lớp. */
export function profileSchema(today: string, isStudent: boolean) {
  return z.object({
    fullName: fullNameSchema,
    phone: z
      .string()
      .trim()
      .refine((v) => v === '' || PHONE_PATTERN.test(normalizePhone(v)), 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 0.'),
    birthDate: z
      .string()
      .trim()
      .refine((v) => v === '' || DATE_TEXT.test(v), 'Nhập ngày dạng dd/mm/yyyy hoặc để trống.')
      .refine((v) => {
        if (!DATE_TEXT.test(v)) return true
        const date = parseVnDate(v)
        return date !== null && date >= EARLIEST_BIRTH_DATE && date < today
      }, 'Ngày sinh phải là một ngày có thật trước hôm nay.'),
    ...(isStudent ? studentFields : anyStudentFields),
  })
}
export type ProfileValues = z.infer<ReturnType<typeof profileSchema>>

export const toProfileValues = (profile: Profile): ProfileValues => ({
  fullName: profile.fullName,
  phone: profile.phone ?? '',
  birthDate: profile.birthDate ? formatDate(profile.birthDate) : '',
  studentId: profile.studentInfo?.studentId ?? '',
  facultyId: profile.studentInfo?.facultyId ?? '',
  className: profile.studentInfo?.className ?? '',
})

export function toUpdateProfileRequest(values: ProfileValues, version: number, isStudent: boolean): UpdateProfileRequest {
  const birthDate = values.birthDate.trim()
  return {
    fullName: values.fullName.trim(),
    phone: normalizePhone(values.phone.trim()) || null,
    birthDate: birthDate === '' ? null : parseVnDate(birthDate),
    ...(isStudent ? { studentId: values.studentId.trim(), facultyId: values.facultyId, className: values.className } : {}),
    version,
  }
}

export const emailChangeSchema = z.object({
  newEmail: emailSchema,
  currentPassword: z.string().min(1, 'Nhập mật khẩu hiện tại để xác nhận.'),
})
export type EmailChangeValues = z.infer<typeof emailChangeSchema>

export function passwordStrength(password: string): { score: 0 | 1 | 2 | 3 | 4; label: string } {
  if (!password) return { score: 0, label: '' }
  let score = 0
  if (password.length >= 8) score += 1
  if (password.length >= 12) score += 1
  if (/[a-z]/.test(password) && /[A-Z]/.test(password)) score += 1
  if (/\d/.test(password) && /[^A-Za-z0-9]/.test(password)) score += 1
  const clamped = Math.max(1, Math.min(score, 4)) as 1 | 2 | 3 | 4
  const labels: Record<1 | 2 | 3 | 4, string> = { 1: 'Yếu', 2: 'Trung bình', 3: 'Khá', 4: 'Mạnh' }
  return { score: clamped, label: labels[clamped] }
}
