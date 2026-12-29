export type AttendanceStatus = 'PRESENT' | 'LATE' | 'EXCUSED' | 'ABSENT'
export type AttendanceActivityType = 'SESSION' | 'EVENT'

export interface AttendanceActivityRef {
  type: AttendanceActivityType
  clubId: string
  id: string
}

export interface AttendanceCheckInRequest {
  code: string
  day: string | null
}

export interface AttendanceCheckIn {
  activity: { type: AttendanceActivityType; id: string; name: string }
  clubName: string
  day: string | null
  status: AttendanceStatus
  recordedAt: string
  alreadyRecorded: boolean
}

const PREFIX = 'clubee://attendance?'
const DAY_PATTERN = /^\d{4}-\d{2}-\d{2}$/

export type ParsedAttendancePayload =
  | { ok: true; activity: AttendanceActivityRef; code: string; day: string | null }
  | { ok: false; message: string }

function decodePart(value: string): string | null {
  try {
    return decodeURIComponent(value)
  } catch {
    return null
  }
}

/** Đọc nội dung mã QR điểm danh `clubee://attendance?type&club&id&code[&day]` (FR-ATT-05, FR-ATT-06). */
export function parseAttendancePayload(text: string): ParsedAttendancePayload {
  const invalid = { ok: false as const, message: 'Đây không phải mã điểm danh Clubee.' }
  const trimmed = text.trim()
  if (!trimmed.startsWith(PREFIX)) return invalid
  const query = trimmed.slice(PREFIX.length)
  const params = new Map<string, string>()
  for (const part of query.split('&')) {
    if (!part) continue
    const idx = part.indexOf('=')
    if (idx === -1) continue
    const key = decodePart(part.slice(0, idx))
    const val = decodePart(part.slice(idx + 1).replace(/\+/g, ' '))
    // Mã QR lạ có thể chứa ký tự % hỏng.
    if (key === null || val === null) return invalid
    params.set(key, val)
  }
  const type = params.get('type')
  const clubId = params.get('club')
  const id = params.get('id')
  const code = params.get('code')
  const day = params.get('day') ?? null
  if ((type !== 'SESSION' && type !== 'EVENT') || !clubId || !id || !code) return invalid
  if (day !== null && !DAY_PATTERN.test(day)) return invalid
  if (type === 'EVENT' && day === null) return invalid
  return { ok: true, activity: { type, clubId, id }, code, day: type === 'SESSION' ? null : day }
}
