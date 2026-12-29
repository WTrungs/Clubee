import { httpClient } from '@/api/httpClient'
import { collectPageContent } from '@/api/pagination'
import type { AttendancePage, ClubHistory, MyReport, PeriodQuery, ReportPeriods } from './reportTypes'
export const reportRepository = {
  clubs: () => httpClient.get<ClubHistory[]>('/me/club-history'),
  periods: (clubId: string) => httpClient.get<ReportPeriods>('/me/report-periods', { query: { clubId } }),
  report: (clubId: string, period: PeriodQuery) => httpClient.get<MyReport>('/me/report', { query: { clubId, ...period } }),
  attendance: (clubId: string, period: PeriodQuery, page: number) => httpClient.get<AttendancePage>('/me/attendance', { query: { clubId, ...period, page, size: 10 } }),
  /** Dùng phân trang API hiện có để lọc toàn bộ lịch sử trong kỳ trên thiết bị. */
  attendanceInPeriod: async (clubId: string, period: PeriodQuery) => {
    const first = await httpClient.get<AttendancePage>('/me/attendance', { query: { clubId, ...period, page: 0, size: 200 } })
    const content = await collectPageContent(first, (page) => httpClient.get<AttendancePage>('/me/attendance', { query: { clubId, ...period, page, size: 200 } }))
    return { content, range: first.range, tally: first.tally }
  },
}
