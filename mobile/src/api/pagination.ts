/** Dạng trang kết quả của Spring Data, đồng bộ với web/docs/apiConventions.md. */
export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface PageRequest {
  page?: number
  size?: number
  sort?: string
  q?: string
}

export const DEFAULT_PAGE_SIZE = 20

/** Đọc tiếp các trang khi API chưa có bộ lọc, để tìm kiếm không chỉ lọc trang đang thấy. */
export async function collectPageContent<T>(first: Page<T>, loadPage: (page: number) => Promise<Page<T>>): Promise<T[]> {
  const rows = [...first.content]
  for (let page = 1; page < first.totalPages; page++) rows.push(...(await loadPage(page)).content)
  return rows
}
