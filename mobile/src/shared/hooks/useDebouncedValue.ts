import { useEffect, useState } from 'react'

/** Chờ người dùng ngừng gõ rồi mới trả giá trị, để ô tìm kiếm không gọi máy chủ theo từng phím. */
export function useDebouncedValue<T>(value: T, delayMs = 350): T {
  const [settled, setSettled] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), delayMs)
    return () => clearTimeout(timer)
  }, [value, delayMs])
  return settled
}
