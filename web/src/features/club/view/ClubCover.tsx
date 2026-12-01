import { cn } from '@/shared/lib/cn'

/** Ảnh bìa CLB (FR-CLB-02); chưa có ảnh thì là khối màu thương hiệu, không dùng gradient. */
export function ClubCover({ coverUrl, className }: { coverUrl: string | null; className?: string }) {
  if (!coverUrl) return <span aria-hidden className={cn('block bg-brand', className)} />
  return <img src={coverUrl} alt="" aria-hidden loading="lazy" decoding="async" className={cn('block object-cover', className)} />
}
