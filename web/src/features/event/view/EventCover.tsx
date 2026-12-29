import { cn } from '@/shared/lib/cn'
import { pickBySeed } from '@/shared/lib/pickBySeed'

const banners: [string, ...string[]] = ['bg-banner-1', 'bg-banner-2', 'bg-banner-3', 'bg-banner-4']

interface EventCoverProps {
  seed: string
  coverUrl?: string | null
  className?: string
  muted?: boolean
  loading?: 'lazy' | 'eager'
}

/** Ảnh bìa sự kiện; chưa có ảnh thì dùng màu đặc chọn theo mã sự kiện, chữ trắng đặt lên vẫn đủ tương phản. */
export function EventCover({ seed, coverUrl, className, muted, loading = 'lazy' }: EventCoverProps) {
  if (coverUrl) {
    return <img src={coverUrl} alt="" aria-hidden loading={loading} decoding="async" className={cn('block size-full object-cover', muted && 'grayscale', className)} />
  }
  return <span aria-hidden className={cn('block', muted ? 'bg-banner-muted' : pickBySeed(seed, banners), className)} />
}
