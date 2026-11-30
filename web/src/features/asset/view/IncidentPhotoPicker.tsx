import { ImagePlus, X } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { INCIDENT_PHOTOS_MAX } from '@/shared/lib/assetRules'
import { IMAGE_ACCEPT, validateImageFile } from '@/shared/lib/validateImageFile'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'

interface IncidentPhotoPickerProps {
  files: File[]
  onChange: (files: File[]) => void
  disabled?: boolean
}

/** Ảnh sự cố: JPG, PNG, tối đa 3 ảnh, xem trước ngay (IF-05). */
export function IncidentPhotoPicker({ files, onChange, disabled }: IncidentPhotoPickerProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)
  const previews = useMemo(() => files.map((file) => URL.createObjectURL(file)), [files])
  useEffect(() => () => previews.forEach((url) => URL.revokeObjectURL(url)), [previews])

  const pick = (selected: FileList | null) => {
    if (!selected) return
    const accepted: File[] = []
    let message: string | null = null
    for (const file of Array.from(selected)) {
      const invalid = validateImageFile(file, 'Ảnh sự cố')
      if (invalid) message = invalid
      else accepted.push(file)
    }
    const room = INCIDENT_PHOTOS_MAX - files.length
    if (accepted.length > room) message = `Tối đa ${INCIDENT_PHOTOS_MAX} ảnh.`
    setError(message)
    onChange([...files, ...accepted.slice(0, Math.max(room, 0))])
  }

  return (
    <div className="space-y-2">
      <input
        ref={inputRef}
        type="file"
        multiple
        accept={IMAGE_ACCEPT}
        aria-label="Chọn ảnh sự cố"
        tabIndex={-1}
        className="sr-only"
        onChange={(event) => {
          pick(event.target.files)
          event.target.value = ''
        }}
      />
      {files.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Ảnh đã chọn">
          {files.map((file, index) => (
            <li key={`${file.name}-${index}`} className="relative">
              <img src={previews[index]} alt={file.name} className="size-20 rounded-lg border object-cover" />
              <button
                type="button"
                onClick={() => onChange(files.filter((_, position) => position !== index))}
                disabled={disabled}
                aria-label={`Bỏ ảnh ${file.name}`}
                className="absolute -top-2 -right-2 grid size-6 place-items-center rounded-full border bg-card text-muted-foreground shadow-sm hover:text-foreground"
              >
                <X aria-hidden className="size-3.5" />
              </button>
            </li>
          ))}
        </ul>
      )}
      <Button type="button" variant="outline" size="sm" disabled={disabled || files.length >= INCIDENT_PHOTOS_MAX} onClick={() => inputRef.current?.click()}>
        <ImagePlus aria-hidden />
        Thêm ảnh
      </Button>
      <p className="text-xs text-muted-foreground">JPG hoặc PNG, tối đa {INCIDENT_PHOTOS_MAX} ảnh, mỗi ảnh 15 MB.</p>
      <FormAlert message={error} />
    </div>
  )
}
