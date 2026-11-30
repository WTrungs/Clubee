import type { InterviewSlotStatus } from '@/features/recruitment/model/recruitmentTypes'
import { toVnIso, vnDayAt } from '../mockTime'

/** FR-REC-05: ca phỏng vấn gắn một vòng của đợt tuyển. Dữ liệu tổng hợp. */
export interface DbInterviewSlot {
  id: string
  recruitmentId: string
  clubId: string
  roundId: string
  startsAt: string
  endsAt: string
  location: string
  capacity: number
  judgeIds: string[]
  status: InterviewSlotStatus
  createdBy: string
  createdAt: string
  cancelledAt: string | null
  version: number
}

/** Mỗi đơn chọn tối đa một ca mỗi vòng. */
export interface DbInterviewBooking {
  slotId: string
  applicationId: string
  roundId: string
  bookedAt: string
}

export function createInterviewSlotSeed(): DbInterviewSlot[] {
  const slot = (id: string, day: number, hour: number, minutes: number, location: string, capacity: number, judgeIds: string[]): DbInterviewSlot => {
    const startsAt = vnDayAt(day, hour)
    return {
      id,
      recruitmentId: 'rec-guitar-k1',
      clubId: 'c-guitar',
      roundId: 'rr-k1-interview',
      startsAt,
      endsAt: toVnIso(Date.parse(startsAt) + minutes * 60_000),
      location,
      capacity,
      judgeIds,
      status: 'ACTIVE',
      createdBy: 'u-anh',
      createdAt: vnDayAt(-1, 21),
      cancelledAt: null,
      version: 1,
    }
  }
  return [
    // Ca đầu chỉ một chỗ và Tú đã chọn nên đủ chỗ.
    slot('is-k1-a', 12, 18, 60, 'Phòng tập A2.101', 1, ['u-linh']),
    slot('is-k1-b', 12, 19, 90, 'Phòng tập A2.101', 3, ['u-linh', 'u-ha']),
    slot('is-k1-c', 13, 18, 90, 'Hội trường nhỏ B1', 2, ['u-ha']),
  ]
}

export function createInterviewBookingSeed(): DbInterviewBooking[] {
  return [{ slotId: 'is-k1-a', applicationId: 'ap-tu', roundId: 'rr-k1-interview', bookedAt: vnDayAt(0, 8) }]
}
