export const VN_TIME_ZONE = 'Asia/Ho_Chi_Minh'
const VN_OFFSET = '+07:00'
const DAY_MS = 24 * 60 * 60 * 1000
const VN_SHIFT_MS = 7 * 60 * 60 * 1000

const pad = (value: number) => String(value).padStart(2, '0')

export const INVALID_DATE_TEXT = '—'

interface VnParts {
  day: string
  month: string
  year: string
  hour: string
  minute: string
  weekday: number
}

const WEEKDAYS_VI = ['Chủ Nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy']

function toDate(value: string | Date): Date {
  return value instanceof Date ? value : new Date(value)
}

/** Dùng phép dịch +07:00 trên UTC để ổn định 100% trên mọi máy Android (Hermes / ICU). */
function vnParts(value: string | Date): VnParts | null {
  const date = toDate(value)
  if (Number.isNaN(date.getTime())) return null
  const shifted = new Date(date.getTime() + VN_SHIFT_MS)
  return {
    day: pad(shifted.getUTCDate()),
    month: pad(shifted.getUTCMonth() + 1),
    year: String(shifted.getUTCFullYear()),
    hour: pad(shifted.getUTCHours()),
    minute: pad(shifted.getUTCMinutes()),
    weekday: shifted.getUTCDay(),
  }
}

/** Ngày dạng dd/mm/yyyy theo giờ Việt Nam (NFR-USA-03). */
export function formatDate(value: string | Date): string {
  const parts = vnParts(value)
  return parts ? `${parts.day}/${parts.month}/${parts.year}` : INVALID_DATE_TEXT
}

/** Giờ dạng HH:mm theo giờ Việt Nam. */
export function formatTime(value: string | Date): string {
  const parts = vnParts(value)
  return parts ? `${parts.hour}:${parts.minute}` : INVALID_DATE_TEXT
}

/** Ngày giờ dạng dd/mm/yyyy HH:mm theo giờ Việt Nam. */
export function formatDateTime(value: string | Date): string {
  return vnParts(value) ? `${formatDate(value)} ${formatTime(value)}` : INVALID_DATE_TEXT
}

/** Ví dụ: "Thứ Hai, 02/11/2026". */
export function formatLongDate(value: string | Date): string {
  const parts = vnParts(value)
  if (!parts) return INVALID_DATE_TEXT
  return `${WEEKDAYS_VI[parts.weekday]}, ${parts.day}/${parts.month}/${parts.year}`
}

/** Ví dụ "18:00 – 21:00, 12/11/2026"; khoảng qua nhiều ngày ghi rõ cả hai ngày. */
export function formatTimeRange(startAt: string, endAt: string): string {
  if (toVnDateKey(startAt) === toVnDateKey(endAt)) return `${formatTime(startAt)} – ${formatTime(endAt)}, ${formatDate(startAt)}`
  return `${formatTime(startAt)} ${formatDate(startAt)} – ${formatTime(endAt)} ${formatDate(endAt)}`
}

/** Khóa ngày yyyy-mm-dd theo giờ Việt Nam. */
export function toVnDateKey(value: string | Date): string {
  const parts = vnParts(value)
  return parts ? `${parts.year}-${parts.month}-${parts.day}` : ''
}

export function daysUntil(value: string | Date, now: Date = new Date()): number {
  const target = Date.parse(`${toVnDateKey(value)}T00:00:00${VN_OFFSET}`)
  const today = Date.parse(`${toVnDateKey(now)}T00:00:00${VN_OFFSET}`)
  return Math.round((target - today) / DAY_MS)
}

export function describeDueDate(value: string | Date, now: Date = new Date()): string {
  const days = daysUntil(value, now)
  if (Number.isNaN(days)) return INVALID_DATE_TEXT
  if (days === 0) return 'Hôm nay'
  if (days === 1) return 'Ngày mai'
  if (days > 1) return `Còn ${days} ngày`
  return `Quá hạn ${-days} ngày`
}

const DATE_INPUT = /^(\d{2})\/(\d{2})\/(\d{4})$/
const TIME_INPUT = /^([01]\d|2[0-3]):([0-5]\d)$/

export function parseVnDateTime(dateText: string, timeText: string): string | null {
  const dateMatch = DATE_INPUT.exec(dateText.trim())
  const timeMatch = TIME_INPUT.exec(timeText.trim())
  if (!dateMatch || !timeMatch) return null
  const [, day, month, year] = dateMatch
  const [, hour, minute] = timeMatch
  const iso = `${year}-${month}-${day}T${hour}:${minute}:00${VN_OFFSET}`
  const parsed = new Date(iso)
  if (Number.isNaN(parsed.getTime())) return null
  if (formatDate(parsed) !== `${day}/${month}/${year}`) return null
  return iso
}

export function parseVnDate(dateText: string): string | null {
  return parseVnDateTime(dateText, '00:00')?.slice(0, 10) ?? null
}

/** ISO 8601 có offset +07:00 cho thời điểm hiện tại. */
export function toVnIso(epochMs: number): string {
  const shifted = new Date(epochMs + VN_SHIFT_MS)
  return `${shifted.getUTCFullYear()}-${pad(shifted.getUTCMonth() + 1)}-${pad(shifted.getUTCDate())}T${pad(shifted.getUTCHours())}:${pad(shifted.getUTCMinutes())}:${pad(shifted.getUTCSeconds())}+07:00`
}

export function nowIso(): string {
  return toVnIso(Date.now())
}

export function vnDayAt(daysFromToday: number, hour: number, minute = 0): string {
  const startOfTodayVn = Math.floor((Date.now() + VN_SHIFT_MS) / DAY_MS) * DAY_MS - VN_SHIFT_MS
  return toVnIso(startOfTodayVn + daysFromToday * DAY_MS + hour * 60 * 60 * 1000 + minute * 60 * 1000)
}
