import { describe, expect, it } from 'vitest'
import { loginSchema, registerSchema } from './accountSchemas'

describe('account schemas', () => {
  it('trims and validates the email', () => {
    expect(loginSchema.safeParse({ email: '  a@b.vn ', password: 'x' }).success).toBe(true)
    const invalid = loginSchema.safeParse({ email: 'not-an-email', password: 'x' })
    expect(invalid.success).toBe(false)
  })

  it('requires the confirmation to match the password', () => {
    const result = registerSchema.safeParse({ fullName: 'Nguyễn Văn A', email: 'a@b.vn', studentId: '29990001', facultyId: 'f-se', className: 'KTPM2024.1', password: '12345678', confirmPassword: '87654321' })
    expect(result.success).toBe(false)
    if (!result.success) expect(result.error.issues[0]?.path).toEqual(['confirmPassword'])
  })

  it('requires the student id, faculty and class when registering', () => {
    const result = registerSchema.safeParse({ fullName: 'Nguyễn Văn A', email: 'a@b.vn', studentId: 'ab', facultyId: '', className: '', password: '12345678', confirmPassword: '12345678' })
    expect(result.success).toBe(false)
    if (!result.success) expect(result.error.issues.map((issue) => issue.path[0]).toSorted()).toEqual(['className', 'facultyId', 'studentId'])
  })
})
