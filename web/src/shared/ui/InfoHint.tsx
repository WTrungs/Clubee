import { Info } from 'lucide-react'
import { Popover as PopoverPrimitive } from 'radix-ui'
import { useRef, useState, type PointerEvent, type ReactNode } from 'react'

export function InfoHint({ label, children }: { label: string; children: ReactNode }) {
  const [open, setOpen] = useState(false)
  const pointerRef = useRef('')
  const hover = (event: PointerEvent, next: boolean) => {
    if (event.pointerType === 'mouse') setOpen(next)
  }
  return (
    <PopoverPrimitive.Root open={open} onOpenChange={setOpen}>
      <PopoverPrimitive.Trigger
        aria-label={label}
        onPointerEnter={(event) => hover(event, true)}
        onPointerLeave={(event) => hover(event, false)}
        onPointerDown={(event) => {
          pointerRef.current = event.pointerType
        }}
        onClick={(event) => {
          if (pointerRef.current === 'mouse') event.preventDefault()
          pointerRef.current = ''
        }}
        className="inline-flex size-8 shrink-0 items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-muted hover:text-foreground pointer-coarse:size-11"
      >
        <Info aria-hidden className="size-4.5" />
      </PopoverPrimitive.Trigger>
      <PopoverPrimitive.Portal>
        <PopoverPrimitive.Content
          aria-label={label}
          side="bottom"
          align="start"
          sideOffset={6}
          collisionPadding={16}
          onOpenAutoFocus={(event) => event.preventDefault()}
          className="z-50 max-w-[calc(100vw-2rem)] rounded-lg bg-foreground px-3 py-2 text-sm font-medium text-background shadow-lg data-[state=closed]:animate-pop-out data-[state=open]:animate-pop-in"
        >
          {children}
        </PopoverPrimitive.Content>
      </PopoverPrimitive.Portal>
    </PopoverPrimitive.Root>
  )
}
