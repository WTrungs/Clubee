import { httpClient } from '@/api/httpClient'
import type { Faculty, SchoolLocation } from './schoolTypes'

export const schoolRepository = {
  faculties: () => httpClient.get<Faculty[]>('/school/faculties'),
  locations: () => httpClient.get<SchoolLocation[]>('/school/locations'),
}
