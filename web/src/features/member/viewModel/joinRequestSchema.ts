import { z } from 'zod'

export const INTRODUCTION_MIN = 10
export const INTRODUCTION_MAX = 500

/** FR-MEM-02: lời giới thiệu bắt buộc; MSSV lấy từ hồ sơ tài khoản. */
export const joinRequestSchema = z.object({
  introduction: z
    .string()
    .trim()
    .min(INTRODUCTION_MIN, `Lời giới thiệu cần ít nhất ${INTRODUCTION_MIN} ký tự.`)
    .max(INTRODUCTION_MAX, `Lời giới thiệu tối đa ${INTRODUCTION_MAX} ký tự.`),
})

export type JoinRequestValues = z.infer<typeof joinRequestSchema>
