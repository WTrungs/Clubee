import { motion } from 'motion/react'
import { Link2Off, MailCheck, ShieldCheck } from 'lucide-react'
import { Link } from 'react-router'
import { spring } from '@/shared/motion/presets'
import { Button } from '@/shared/ui/Button'
import { FormAlert } from '@/shared/ui/FormAlert'
import { useVerifyEmailViewModel, type VerifyEmailState } from '../viewModel/useVerifyEmailViewModel'

const deadEnds: Partial<Record<VerifyEmailState, { title: string; text: string }>> = {
  missing: { title: 'Thiếu liên kết xác thực', text: 'Mở đúng liên kết trong email xác thực.' },
  notFound: { title: 'Liên kết không đúng', text: 'Liên kết có thể bị cắt mất một phần khi sao chép. Mở lại liên kết trong email.' },
  used: { title: 'Liên kết đã được dùng', text: 'Email có thể đã được xác thực. Hãy thử đăng nhập.' },
  expired: {
    title: 'Liên kết đã hết hạn',
    text: 'Đăng nhập để gửi lại thư xác thực. Nếu bạn đang đổi email, hãy yêu cầu lại trong hồ sơ.',
  },
  emailTaken: { title: 'Email đã thuộc tài khoản khác', text: 'Không đổi được sang email này. Hãy chọn một email khác trong hồ sơ.' },
}

export function VerifyEmailPage() {
  const vm = useVerifyEmailViewModel()
  const deadEnd = deadEnds[vm.state]
  const Icon = deadEnd ? Link2Off : vm.state === 'done' ? ShieldCheck : MailCheck
  const tone = deadEnd
    ? 'bg-status-danger-soft text-status-danger'
    : vm.state === 'done'
      ? 'bg-status-success-soft text-status-success'
      : 'bg-primary-soft text-primary'

  return (
    <div className="space-y-5">
      <motion.span
        key={vm.state}
        initial={{ scale: 0.4, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        transition={spring}
        className={`inline-flex size-14 items-center justify-center rounded-2xl ${tone}`}
      >
        <Icon aria-hidden className="size-7" />
      </motion.span>

      <div className="space-y-2" role="status">
        <h1 className="text-2xl font-extrabold tracking-tight">
          {deadEnd?.title ?? (vm.state === 'done' ? 'Đã xác thực email' : 'Xác thực email')}
        </h1>
        <p className="text-muted-foreground">
          {deadEnd?.text ??
            (vm.state === 'done' ? 'Email của bạn đã được xác thực.' : 'Bấm nút bên dưới để xác nhận địa chỉ email này là của bạn.')}
        </p>
      </div>

      {vm.state === 'ready' && (
        <>
          <FormAlert message={vm.errorMessage} />
          <Button size="lg" className="w-full" loading={vm.pending} onClick={vm.submit}>
            Xác thực email
          </Button>
        </>
      )}

      {vm.state !== 'ready' && (
        <Button asChild size="lg" className="w-full">
          {vm.signedIn ? <Link to="/me/profile">Về hồ sơ</Link> : <Link to="/login">Đăng nhập</Link>}
        </Button>
      )}
    </div>
  )
}
