/** Số byte UTF-8 của chuỗi. Giới hạn của máy chủ và của hệ thống tệp tính theo byte, mà một chữ có dấu chiếm 2–3 byte. */
export function utf8Length(text: string): number {
  let bytes = 0
  for (const char of text) {
    const code = char.codePointAt(0) ?? 0
    bytes += code < 0x80 ? 1 : code < 0x800 ? 2 : code < 0x10000 ? 3 : 4
  }
  return bytes
}
