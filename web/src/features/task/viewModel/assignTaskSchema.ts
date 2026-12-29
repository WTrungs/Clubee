import { z } from 'zod'
import { parseVnDateTime } from '@/shared/format/formatDate'
import { MAX_PREREQUISITES } from '../model/taskTypes'

export const START_AFTER_DUE = 'Thời điểm bắt đầu không được sau hạn.'

export const startNotAfterDue = (startAt: string, dueAt: string) => Date.parse(startAt) <= Date.parse(dueAt)

const HALF_HOUR_MS = 30 * 60 * 1000

export const defaultStartAt = (now = Date.now()) => new Date(Math.floor(now / HALF_HOUR_MS) * HALF_HOUR_MS)

export const assignTaskSchema = z
  .object({
    title: z.string().trim().min(3, 'Tên việc cần ít nhất 3 ký tự.').max(200, 'Tên việc tối đa 200 ký tự.'),
    description: z.string().trim().max(2000, 'Mô tả tối đa 2000 ký tự.'),
    scopeKey: z.string().min(1, 'Chọn ban hoặc tiểu ban.'),
    ownerId: z.string().min(1, 'Chọn người chính.'),
    collaboratorIds: z.array(z.string()),
    startDate: z.string().trim().regex(/^\d{2}\/\d{2}\/\d{4}$/, 'Nhập ngày dạng dd/mm/yyyy.'),
    startTime: z.string().trim().regex(/^([01]\d|2[0-3]):[0-5]\d$/, 'Nhập giờ dạng hh:mm.'),
    dueDate: z.string().trim().regex(/^\d{2}\/\d{2}\/\d{4}$/, 'Nhập ngày dạng dd/mm/yyyy.'),
    dueTime: z.string().trim().regex(/^([01]\d|2[0-3]):[0-5]\d$/, 'Nhập giờ dạng hh:mm.'),
    prerequisiteIds: z.array(z.string()).max(MAX_PREREQUISITES, `Chọn tối đa ${MAX_PREREQUISITES} việc tiền đề.`),
    priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  })
  .superRefine((values, context) => {
    const dueAt = parseVnDateTime(values.dueDate, values.dueTime)
    const startAt = parseVnDateTime(values.startDate, values.startTime)
    if (dueAt === null) {
      context.addIssue({ code: 'custom', path: ['dueDate'], message: 'Ngày không tồn tại.' })
    } else if (Date.parse(dueAt) <= Date.now()) {
      context.addIssue({ code: 'custom', path: ['dueDate'], message: 'Hạn phải sau thời điểm hiện tại.' })
    }
    if (startAt === null) context.addIssue({ code: 'custom', path: ['startDate'], message: 'Ngày không tồn tại.' })
    else if (dueAt !== null && !startNotAfterDue(startAt, dueAt)) context.addIssue({ code: 'custom', path: ['startDate'], message: START_AFTER_DUE })
    if (values.collaboratorIds.includes(values.ownerId)) {
      context.addIssue({ code: 'custom', path: ['collaboratorIds'], message: 'Người phối hợp phải khác người chính.' })
    }
  })

export type AssignTaskValues = z.infer<typeof assignTaskSchema>

/** Khóa chọn phạm vi trong form: "DEPARTMENT:d-media". */
export const scopeKeyOf = (scope: { type: string; id: string }) => `${scope.type}:${scope.id}`
