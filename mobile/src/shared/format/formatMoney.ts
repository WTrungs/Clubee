/** Số tiền VND có dấu phân cách hàng nghìn, ví dụ "1.500.000 đ" (NFR-USA-03). */
export function formatNumber(value: number): string {
  const sign = value < 0 ? '-' : ''
  const digits = String(Math.round(Math.abs(value)))
  return sign + digits.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
}

export function formatMoney(amount: number): string {
  return `${formatNumber(amount)} đ`
}
