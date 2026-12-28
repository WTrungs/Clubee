/**
 * Modal của React Native mở một cửa sổ riêng nằm trên toàn bộ app, nên toast vẽ ở gốc sẽ bị che.
 * Mỗi hộp thoại đang mở tự đăng ký làm một "chỗ hiện toast"; hộp mở sau cùng nằm trên cùng.
 */
export type ToastHosts = readonly string[]

export const addToastHost = (hosts: ToastHosts, id: string): ToastHosts => [...hosts.filter((host) => host !== id), id]

export const removeToastHost = (hosts: ToastHosts, id: string): ToastHosts =>
  hosts.includes(id) ? hosts.filter((host) => host !== id) : hosts

/** Hộp thoại phải hiện toast; null nghĩa là không có hộp nào mở, toast hiện ở gốc app. */
export const topToastHost = (hosts: ToastHosts): string | null => hosts[hosts.length - 1] ?? null
