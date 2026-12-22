import { http, HttpResponse } from 'msw'
import { API, currentUser } from '../mockHttp'
import { navCountsOf } from '../mockNavCounts'

export const navCountHandlers = [
  http.get(`${API}/me/nav-counts`, ({ request }) => {
    const user = currentUser()
    if (!user.ok) return user.response
    return HttpResponse.json(navCountsOf(user.value.id, new URL(request.url).searchParams.get('clubId')))
  }),
]
