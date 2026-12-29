import { z } from 'zod'
import { formatDate, formatTime, parseVnDateTime } from '@/shared/format/formatDate'
import { INTERVIEW_CAPACITY_MAX, INTERVIEW_CAPACITY_MIN, INTERVIEW_LOCATION_MAX, INTERVIEW_LOCATION_MIN, INTERVIEW_MAX_HOURS } from '@/shared/lib/recruitmentRules'
import type { InterviewSlot, InterviewSlotRequest } from '../model/recruitmentTypes'

const datePattern = /^\d{2}\/\d{2}\/\d{4}$/
const timePattern = /^([01]\d|2[0-3]):[0-5]\d$/

/** FR-REC-05: một ca nằm trong một ngày; giờ kết thúc sau giờ bắt đầu, dài tối đa 8 giờ. */
export const interviewSlotFormSchema = z
  .object({
    date: z.string().trim().regex(datePattern, 'Nhập ngày dạng dd/mm/yyyy.'),
    startTime: z.string().trim().regex(timePattern, 'Nhập giờ dạng hh:mm.'),
    endTime: z.string().trim().regex(timePattern, 'Nhập giờ dạng hh:mm.'),
    location: z.string().trim().min(INTERVIEW_LOCATION_MIN, `Nơi phỏng vấn cần ít nhất ${INTERVIEW_LOCATION_MIN} ký tự.`).max(INTERVIEW_LOCATION_MAX, `Nơi phỏng vấn tối đa ${INTERVIEW_LOCATION_MAX} ký tự.`),
    capacity: z.string().trim(),
    judgeIds: z.array(z.string()),
  })
  .superRefine((values, context) => {
    const issue = (path: string, message: string) => context.addIssue({ code: 'custom', path: [path], message })
    const start = parseVnDateTime(values.date, values.startTime)
    const end = parseVnDateTime(values.date, values.endTime)
    if (datePattern.test(values.date) && timePattern.test(values.startTime) && start === null) issue('date', 'Ngày không tồn tại.')
    if (start && end && Date.parse(end) <= Date.parse(start)) issue('endTime', 'Giờ kết thúc phải sau giờ bắt đầu.')
    else if (start && end && Date.parse(end) - Date.parse(start) > INTERVIEW_MAX_HOURS * 3_600_000) issue('endTime', `Một ca dài tối đa ${INTERVIEW_MAX_HOURS} giờ.`)
    const capacity = Number(values.capacity)
    if (!/^\d{1,2}$/.test(values.capacity) || capacity < INTERVIEW_CAPACITY_MIN || capacity > INTERVIEW_CAPACITY_MAX) {
      issue('capacity', `Sức chứa là số nguyên từ ${INTERVIEW_CAPACITY_MIN} đến ${INTERVIEW_CAPACITY_MAX}.`)
    }
  })

export type InterviewSlotFormValues = z.infer<typeof interviewSlotFormSchema>

export function toInterviewSlotFormValues(slot: InterviewSlot | null): InterviewSlotFormValues {
  if (!slot) return { date: '', startTime: '', endTime: '', location: '', capacity: '1', judgeIds: [] }
  return {
    date: formatDate(slot.startsAt),
    startTime: formatTime(slot.startsAt),
    endTime: formatTime(slot.endsAt),
    location: slot.location,
    capacity: String(slot.capacity),
    judgeIds: slot.judges.map((judge) => judge.id),
  }
}

export function toInterviewSlotRequest(values: InterviewSlotFormValues): Omit<InterviewSlotRequest, 'roundId'> {
  return {
    startsAt: parseVnDateTime(values.date, values.startTime) ?? '',
    endsAt: parseVnDateTime(values.date, values.endTime) ?? '',
    location: values.location.trim(),
    capacity: Number(values.capacity),
    judgeIds: values.judgeIds,
  }
}

/** Lỗi theo ô của máy chủ đổi sang ô của form (giờ gộp từ ngày + giờ). */
export const INTERVIEW_SERVER_FIELD_RENAME = { startsAt: 'startTime', endsAt: 'endTime' } as const
export const INTERVIEW_SERVER_FIELDS = ['location', 'capacity', 'judgeIds'] as const
