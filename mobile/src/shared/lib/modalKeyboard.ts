/** Kích thước khung Modal: `full` là chiều cao khi không có bàn phím, `current` là chiều cao lúc này. */
export interface ModalFrame {
  width: number
  full: number
  current: number
}

/**
 * Android thu nhỏ khung trước khi báo bàn phím đã mở, nên không thể đo lại `full` lúc bàn phím "đang đóng".
 * Lấy chiều cao lớn nhất từng thấy ở cùng bề ngang; xoay màn hình thì bề ngang đổi và đo lại từ đầu.
 */
export function trackModalFrame(previous: ModalFrame | null, width: number, height: number): ModalFrame {
  if (!previous || previous.width !== width) return { width, full: height, current: height }
  const full = Math.max(previous.full, height)
  return previous.full === full && previous.current === height ? previous : { width, full, current: height }
}

/**
 * Khoảng cần đẩy nội dung Modal lên để không bị bàn phím che.
 * Tùy phiên bản Android và chế độ tràn viền, hệ thống có thể đã tự thu nhỏ khung Modal: khi đó trả 0,
 * vì đẩy thêm lần nữa sẽ làm hộp thoại bay lên sát đỉnh và mất nút. Không thu nhỏ thì phải tự đẩy đủ.
 */
export function modalKeyboardOffset({
  keyboardHeight,
  bottomInset,
  frame,
}: {
  keyboardHeight: number
  /** Phần thanh điều hướng mà Android không tính vào chiều cao bàn phím. */
  bottomInset: number
  frame: ModalFrame | null
}): number {
  if (keyboardHeight <= 0) return 0
  const resizedBySystem = frame !== null && frame.full - frame.current > keyboardHeight / 2
  return resizedBySystem ? 0 : keyboardHeight + bottomInset
}
