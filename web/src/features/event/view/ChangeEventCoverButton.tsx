import { ImageUp } from 'lucide-react'
import { useRef } from 'react'
import { IMAGE_ACCEPT } from '@/shared/lib/validateImageFile'
import { Button } from '@/shared/ui/Button'

interface ChangeEventCoverButtonProps {
  pending: boolean
  onPick: (file: File | undefined) => void
}

export function ChangeEventCoverButton({ pending, onPick }: ChangeEventCoverButtonProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  return (
    <>
      <input
        ref={inputRef}
        type="file"
        accept={IMAGE_ACCEPT}
        aria-label="Chọn ảnh bìa sự kiện"
        tabIndex={-1}
        className="sr-only"
        onChange={(event) => {
          onPick(event.target.files?.[0])
          event.target.value = ''
        }}
      />
      <Button type="button" variant="secondary" size="sm" loading={pending} onClick={() => inputRef.current?.click()}>
        <ImageUp aria-hidden />
        Đổi ảnh bìa
      </Button>
    </>
  )
}
