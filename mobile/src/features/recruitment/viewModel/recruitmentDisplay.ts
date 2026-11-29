import type { ApplicationStatus, DepartmentChoice } from '../model/recruitmentTypes'
import type { Tone } from '@/shared/theme/tokens'

export const applicationStatusDisplay: Record<ApplicationStatus, { label: string; tone: Tone }> = {
  SUBMITTED: { label: 'Đã nộp', tone: 'info' },
  WITHDRAWN: { label: 'Đã rút', tone: 'neutral' },
  ELIMINATED: { label: 'Bị loại', tone: 'danger' },
  ADMITTED: { label: 'Trúng tuyển', tone: 'success' },
  RESERVE: { label: 'Dự bị', tone: 'warning' },
  NOT_ADMITTED: { label: 'Trượt', tone: 'danger' },
  ACCEPTED: { label: 'Đã nhận kết quả', tone: 'success' },
  DECLINED: { label: 'Từ chối nhận', tone: 'neutral' },
}

export const choicesText = (choices: DepartmentChoice[]) =>
  choices.map((c, idx) => `NV${idx + 1}: ${c.departmentName}`).join(' · ')
