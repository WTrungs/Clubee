import { httpClient } from '@/api/httpClient'
import type { Faculty } from './schoolTypes'

export const schoolRepository = {
  /** Xem được khi chưa đăng nhập, vì form đăng ký cần chọn khoa và lớp. */
  faculties: () => httpClient.get<Faculty[]>('/school/faculties'),
}
