import ExcelJS from 'exceljs'
import { describe, expect, it } from 'vitest'
import type { ApiError } from '@/api/apiError'
import { db } from '@/api/mocks/db'
import { sessionActivity } from '@/api/mocks/mockAttendance'
import { attendanceExportRows } from '@/api/mocks/mockAttendanceExport'
import { toVnIso } from '@/api/mocks/mockTime'
import { signInAs } from '@/testUtils'
import { attendanceRepository } from '../model/attendanceRepository'
import { exportDayText } from './useAttendanceExportViewModel'

const PHOTO = { type: 'SESSION' as const, clubId: 'c-guitar', id: 's-media-photo' }
const LIVE = { type: 'EVENT' as const, clubId: 'c-guitar', id: 'e-livestream' }
const fail = (promise: Promise<unknown>) => promise.then(() => null).catch((caught: unknown) => caught as ApiError)

async function readSheet(blob: Blob) {
  const workbook = new ExcelJS.Workbook()
  await workbook.xlsx.load(await blob.arrayBuffer())
  const sheet = workbook.worksheets[0]
  if (!sheet) throw new Error('Thiếu sheet')
  const lines: string[][] = []
  sheet.eachRow((row) => lines.push((row.values as unknown[]).slice(1).map((cell) => String(cell ?? ''))))
  const headerIndex = lines.findIndex((line) => line[0] === 'STT')
  const header = lines[headerIndex] ?? []
  const rows = lines.slice(headerIndex + 1).map((line) => Object.fromEntries(header.map((label, index) => [label, line[index] ?? ''])))
  return { name: sheet.name, intro: lines.slice(0, headerIndex).map((line) => line[0] ?? ''), header, rows }
}

const sessionOf = (id: string) => {
  const session = db.sessions.find((candidate) => candidate.id === id)
  if (!session) throw new Error(`Thiếu buổi ${id}`)
  return sessionActivity(session)
}

describe('xuất danh sách điểm danh DRL (FR-RPT-07)', () => {
  it('chọn dòng theo bộ lọc: Có mặt gồm đi muộn, Vắng gồm có phép và không phép', () => {
    const song = sessionOf('s-song-1')
    const names = (filter: 'PRESENT' | 'ABSENT' | 'ALL') => attendanceExportRows(song, null, filter).map((row) => [row.userId, row.status])
    expect(names('PRESENT').map(([, status]) => status).toSorted()).toEqual(['LATE', 'PRESENT', 'PRESENT', 'PRESENT'])
    expect(names('ABSENT')).toEqual(expect.arrayContaining([['u-kiet', 'EXCUSED'], ['u-thao', 'ABSENT']]))
    expect(names('ABSENT')).toHaveLength(2)
    expect(names('ALL')).toHaveLength(6)
  })

  it('Trưởng ban xuất buổi của ban: đầu tệp đủ thông tin, cột theo FR-RPT-07, MSSV chỉ của thành viên ban mình; ghi nhật ký', async () => {
    signInAs('u-linh')
    expect((await attendanceRepository.sheet(PHOTO, {})).allowedActions).toContain('EXPORT')
    const file = await attendanceRepository.exportList(PHOTO, { day: null, status: 'PRESENT', format: 'xlsx' })
    expect(file.fileName).toMatch(/^diem-danh-workshop-chup-anh-san-khau-co-mat-\d{4}-\d{2}-\d{2}\.xlsx$/)
    const { intro, header, rows } = await readSheet(file.blob)
    expect(intro[0]).toBe('Danh sách điểm danh: Workshop chụp ảnh sân khấu')
    expect(intro[1]).toMatch(/^Đã chốt lúc .+ bởi Đặng Khánh Linh$/)
    expect(intro).toEqual(expect.arrayContaining(['CLB: CLB Guitar Sinh viên', 'Địa điểm: Phòng truyền thông A2', 'Lọc: Có mặt (gồm đi muộn) (3 người)']))
    expect(intro.some((line) => /^Thời gian: \d{2}:\d{2} – \d{2}:\d{2}, /.test(line))).toBe(true)
    expect(intro.some((line) => line.startsWith('Người xuất: Đặng Khánh Linh, lúc '))).toBe(true)
    expect(header).toEqual(['STT', 'Họ tên', 'MSSV', 'Khoa', 'Lớp', 'Ban', 'Trạng thái', 'Thời điểm ghi nhận', 'Phương thức', 'Ghi chú'])
    expect(rows.map((row) => row['Họ tên'])).toEqual(['Đặng Khánh Linh', 'Lê Thu Hà', 'Lương Trung Hiếu'])
    const hieu = rows.find((row) => row['Họ tên'] === 'Lương Trung Hiếu')
    expect(hieu).toMatchObject({ MSSV: '', Khoa: '', Lớp: '', 'Ghi chú': 'Người phát sinh', 'Trạng thái': 'Có mặt', 'Phương thức': 'Ghi tay bởi Đặng Khánh Linh' })
    expect(rows.find((row) => row['Họ tên'] === 'Lê Thu Hà')?.MSSV).toMatch(/^\d{8}$/)
    expect(db.auditLogs.at(-1)).toMatchObject({
      action: 'EXPORT_ATTENDANCE',
      actorId: 'u-linh',
      objectType: 'ATTENDANCE',
      objectId: 's-media-photo',
      after: { format: 'XLSX', filters: 'Có mặt (gồm đi muộn)', rows: 3, studentIds: true },
    })
  })

  it('xuất danh sách vắng của ban, giữ cột MSSV nhưng không lộ MSSV người phát sinh', async () => {
    signInAs('u-linh')
    const vyRecord = db.attendance.find((record) => record.activityId === 's-media-photo' && record.userId === 'u-vy')
    if (vyRecord) vyRecord.status = 'PRESENT'
    const hieuRecord = db.attendance.find((record) => record.activityId === 's-media-photo' && record.userId === 'u-hieu')
    if (hieuRecord) hieuRecord.status = 'ABSENT'
    const absent = await readSheet((await attendanceRepository.exportList(PHOTO, { day: null, status: 'ABSENT', format: 'xlsx' })).blob)
    expect(absent.rows.map((row) => [row['Họ tên'], row['Trạng thái'], row.MSSV])).toEqual([['Lương Trung Hiếu', 'Vắng không phép', '']])
    expect(absent.header).toContain('MSSV')
  })

  it('Trưởng ban xuất danh sách điểm danh PDF với tên tệp theo buổi', async () => {
    signInAs('u-linh')
    const pdf = await attendanceRepository.exportList(PHOTO, { day: null, status: 'ALL', format: 'pdf' })
    expect(pdf.fileName).toMatch(/^diem-danh-workshop-chup-anh-san-khau-\d{4}-\d{2}-\d{2}\.pdf$/)
  })

  it('bỏ cột MSSV, khoa, lớp khi CLB không dùng MSSV', async () => {
    const guitar = db.clubs.find((club) => club.id === 'c-guitar')
    if (guitar) guitar.collectsStudentId = false
    signInAs('u-anh')
    const { header } = await readSheet((await attendanceRepository.exportList(PHOTO, { day: null, status: 'ALL', format: 'xlsx' })).blob)
    expect(header).toEqual(['STT', 'Họ tên', 'Ban', 'Trạng thái', 'Thời điểm ghi nhận', 'Phương thức', 'Ghi chú'])
    expect(db.auditLogs.at(-1)?.after).toMatchObject({ studentIds: false })
  })

  it('Trưởng BTC xuất từng ngày sự kiện, có MSSV người đăng ký và khách mời; chưa chốt thì ghi rõ', async () => {
    signInAs('u-kiet')
    const day = db.attendanceSheets.find((sheet) => sheet.activityId === 'e-livestream')?.day ?? null
    expect((await attendanceRepository.sheet(LIVE, { day: day ?? undefined })).allowedActions).toContain('EXPORT')
    const file = await attendanceRepository.exportList(LIVE, { day, status: 'ALL', format: 'xlsx' })
    expect(file.fileName).toContain(`-ngay-${day}-`)
    const { name, intro, header, rows } = await readSheet(file.blob)
    expect(name).toMatch(/^Ngày \d{2}-\d{2}-\d{4}$/)
    expect(intro[1]).toBe('CHƯA CHỐT: danh sách có thể còn thay đổi.')
    expect(header).toContain('MSSV')
    expect(rows.find((row) => row['Ghi chú'] === 'Khách mời')).toMatchObject({ 'Họ tên': 'Phạm Minh Châu', MSSV: '', 'Trạng thái': 'Chưa điểm danh' })
    expect(rows.find((row) => row['Họ tên'] === 'Lê Thu Hà')).toMatchObject({ 'Trạng thái': 'Có mặt', 'Phương thức': 'Quét mã QR', MSSV: expect.stringMatching(/^\d{8}$/) })
  })

  it('nhân sự BTC khác và thành viên không xuất được; tham số sai thì 400', async () => {
    db.eventStaff.push({ userId: 'u-tram', eventId: 'e-livestream', subcommitteeId: 'sc-live-media', kind: 'MEMBER', joinedAt: toVnIso(Date.now() - 48 * 60 * 60 * 1000), leftAt: null })
    signInAs('u-tram')
    const day = db.attendanceSheets.find((sheet) => sheet.activityId === 'e-livestream')?.day ?? null
    expect((await attendanceRepository.sheet(LIVE, { day: day ?? undefined })).allowedActions).not.toContain('EXPORT')
    expect(await fail(attendanceRepository.exportList(LIVE, { day, status: 'ALL', format: 'xlsx' }))).toMatchObject({ status: 403, detail: expect.stringContaining('xuất danh sách điểm danh') })
    signInAs('u-ha')
    expect(await fail(attendanceRepository.exportList(PHOTO, { day: null, status: 'ALL', format: 'xlsx' }))).toMatchObject({ status: 403 })
    signInAs('u-linh')
    expect(await fail(attendanceRepository.exportList(PHOTO, { day: null, status: 'LATE' as 'ALL', format: 'xlsx' }))).toMatchObject({ status: 400 })
    expect(await fail(attendanceRepository.exportList(PHOTO, { day: null, status: 'ALL', format: 'csv' as 'xlsx' }))).toMatchObject({ status: 400 })
    expect(db.auditLogs.some((entry) => entry.action === 'EXPORT_ATTENDANCE')).toBe(false)
  })

  it('nêu ngày sẽ xuất trong hộp thoại', () => {
    expect(exportDayText(null, [])).toBeNull()
    expect(exportDayText('2026-12-05', ['2026-12-05'])).toBe('Xuất ngày 05/12/2026.')
    expect(exportDayText('2026-12-06', ['2026-12-05', '2026-12-06'])).toBe('Xuất ngày 06/12/2026 (ngày 2/2). Muốn xuất ngày khác thì chọn ngày đó trước.')
  })
})
