/** Phần dữ liệu cần để nhận ra một lượt bấm thông báo đẩy. */
interface PushResponse {
  actionIdentifier: string
  notification: { date: number; request: { identifier: string } }
}

export const pushResponseKey = ({ actionIdentifier, notification }: PushResponse): string =>
  `${notification.request.identifier}|${notification.date}|${actionIdentifier}`

/**
 * Khi app mở từ thông báo đẩy, cùng một lượt bấm có thể tới cả từ listener lẫn từ "lượt bấm gần nhất" mà máy còn nhớ.
 * Cổng này chỉ cho mỗi lượt bấm đi qua một lần.
 */
export function createPushResponseGate(): (response: PushResponse) => boolean {
  let lastKey: string | null = null
  return (response) => {
    const key = pushResponseKey(response)
    if (key === lastKey) return false
    lastKey = key
    return true
  }
}
