import { FlaskConical } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/shared/ui/Button'

interface DemoMailboxProps {
  link: string | null
  linkLabel: string
  emptyText?: string
}

/** Chỉ hiện ở chế độ mock, thay cho hộp thư thật (IF-03 thuộc máy chủ). */
export function DemoMailbox({ link, linkLabel, emptyText = 'Không có thư nào được gửi.' }: DemoMailboxProps) {
  return (
    <section aria-labelledby="demo-mailbox-heading" className="rounded-2xl border border-dashed bg-card/70 p-3 text-left">
      <h2 id="demo-mailbox-heading" className="flex items-center gap-2 text-sm font-bold">
        <FlaskConical aria-hidden className="size-4 text-primary" />
        Hộp thư demo (chế độ mock)
      </h2>
      {link ? (
        <>
          <p className="mt-0.5 text-xs text-muted-foreground">Bản demo không gửi email thật. Thư vừa gửi có liên kết sau:</p>
          <Button asChild variant="outline" size="sm" className="mt-2.5 w-full">
            <Link to={link}>{linkLabel}</Link>
          </Button>
        </>
      ) : (
        <p className="mt-0.5 text-xs text-muted-foreground">{emptyText}</p>
      )}
    </section>
  )
}
