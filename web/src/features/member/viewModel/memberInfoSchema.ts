import { z } from 'zod'
import { formatDate, parseVnDate } from '@/shared/format/formatDate'
import { DISPLAY_TITLE_MAX, INTERNAL_NOTE_MAX } from '@/shared/lib/memberInfoRules'
import type { MemberDetail, UpdateMemberInfoRequest } from '../model/memberTypes'

const DATE_TEXT = /^\d{2}\/\d{2}\/\d{4}$/

export { DISPLAY_TITLE_MAX, INTERNAL_NOTE_MAX }

interface MemberInfoContext {
  today: string
  foundedOn: string
}

/** FR-MEM-05: kiểm ở máy khách giống máy chủ; ràng buộc theo chức vụ, lần rời trước do máy chủ kiểm. */
export function memberInfoSchema({ today, foundedOn }: MemberInfoContext) {
  return z
    .object({
      displayTitle: z.string().trim().max(DISPLAY_TITLE_MAX, `Chức danh tối đa ${DISPLAY_TITLE_MAX} ký tự.`),
      internalNote: z.string().trim().max(INTERNAL_NOTE_MAX, `Ghi chú tối đa ${INTERNAL_NOTE_MAX} ký tự.`),
      joinedOn: z
        .string()
        .trim()
        .min(1, 'Nhập ngày gia nhập.')
        .refine((value) => value === '' || DATE_TEXT.test(value), 'Nhập ngày dạng dd/mm/yyyy.'),
    })
    .superRefine((values, context) => {
      if (!DATE_TEXT.test(values.joinedOn)) return
      const joinedOn = parseVnDate(values.joinedOn)
      const issue = (message: string) => context.addIssue({ code: 'custom', path: ['joinedOn'], message })
      if (!joinedOn) issue('Ngày gia nhập không hợp lệ.')
      else if (joinedOn > today) issue('Ngày gia nhập không được sau hôm nay.')
      else if (joinedOn < foundedOn) issue(`Ngày gia nhập không được trước ngày thành lập CLB (${formatDate(foundedOn)}).`)
    })
}

export type MemberInfoValues = z.infer<ReturnType<typeof memberInfoSchema>>

export function toMemberInfoValues(member: Pick<MemberDetail, 'displayTitle' | 'internalNote' | 'joinedOn'>): MemberInfoValues {
  return {
    displayTitle: member.displayTitle ?? '',
    internalNote: member.internalNote ?? '',
    joinedOn: member.joinedOn ? formatDate(member.joinedOn) : '',
  }
}

const orNull = (value: string) => (value.trim() === '' ? null : value.trim())

export function toUpdateMemberInfoRequest(values: MemberInfoValues, version: number): UpdateMemberInfoRequest {
  return {
    displayTitle: orNull(values.displayTitle),
    internalNote: orNull(values.internalNote),
    joinedOn: parseVnDate(values.joinedOn) ?? '',
    version,
  }
}
