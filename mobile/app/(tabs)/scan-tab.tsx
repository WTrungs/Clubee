import { Redirect } from 'expo-router'

/** Tab Quét QR luôn chuyển hướng thẳng tới modal `/scan` (đạt ≤ 2 thao tác theo NFR-USA-02). */
export default function ScanTabPlaceholder() {
  return <Redirect href="/scan" />
}
