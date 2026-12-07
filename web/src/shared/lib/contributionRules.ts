/** Giới hạn điểm đóng góp (FR-KPI-01, 03), dùng chung cho form và mock. */
export const POINTS_MIN = -100
export const POINTS_MAX = 100

export const isValidPoints = (value: unknown): value is number => typeof value === 'number' && Number.isInteger(value) && value >= POINTS_MIN && value <= POINTS_MAX

/** Ô điểm nhận số nguyên có dấu, ví dụ "-2", "5"; còn lại trả null. */
export function parsePoints(text: string): number | null {
  const compact = text.trim().replace(/^\+/, '')
  if (!/^-?\d{1,3}$/.test(compact)) return null
  const value = Number(compact)
  return isValidPoints(value) ? value : null
}

/** Điểm có dấu, ví dụ "+5", "−2", "0". */
export const formatPoints = (points: number) => (points > 0 ? `+${points}` : points < 0 ? `−${Math.abs(points)}` : '0')
