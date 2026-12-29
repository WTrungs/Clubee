import { http, HttpResponse } from 'msw'
import { API, networkDelay } from '../mockHttp'
import { FACULTIES, SCHOOL_LOCATIONS } from '../seed/schoolSeed'

export const schoolHandlers = [
  http.get(`${API}/school/faculties`, async () => {
    await networkDelay()
    return HttpResponse.json(FACULTIES)
  }),
  http.get(`${API}/school/locations`, async () => {
    await networkDelay()
    return HttpResponse.json(SCHOOL_LOCATIONS)
  }),
]
