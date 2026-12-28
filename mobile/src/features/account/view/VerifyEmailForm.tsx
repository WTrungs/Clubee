import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { extractToken } from '@/shared/lib/extractToken'
import { Button } from '@/shared/ui/Button'
import { FormAlert, FormField, Input } from '@/shared/ui/Input'
import { useToast } from '@/shared/ui/ToastProvider'
import { accountRepository } from '../model/accountRepository'

interface VerifyEmailFormProps {
  /** Email của tài khoản chờ kích hoạt, để gửi lại thư. Bỏ trống khi đổi email, vì máy chủ chỉ gửi lại thư đăng ký. */
  resendTo?: string
  onVerified: () => void
}

/** Xác thực email bằng cách dán liên kết trong thư, vì liên kết đó mở ra bản web chứ không mở ứng dụng. */
export function VerifyEmailForm({ resendTo, onVerified }: VerifyEmailFormProps) {
  const toast = useToast()
  const [link, setLink] = useState('')
  const token = extractToken(link)

  const complete = useMutation({
    mutationFn: () => accountRepository.completeEmailVerification(token),
    onSuccess: () => {
      setLink('')
      onVerified()
    },
  })
  const resend = useMutation({
    mutationFn: accountRepository.requestEmailVerification,
    onSuccess: () => toast.success('Nếu tài khoản còn chờ xác thực, thư mới sẽ tới trong ít phút. Vừa gửi gần đây thì dùng lại thư cũ.'),
    onError: (error) => toast.error(getErrorMessage(error)),
  })

  return (
    <View className="gap-3 self-stretch">
      <FormField label="Liên kết xác thực" hint="Sao chép liên kết trong email rồi dán vào đây.">
        <Input
          placeholder="https://…/verify-email?token=…"
          autoCapitalize="none"
          autoCorrect={false}
          value={link}
          onChangeText={setLink}
        />
      </FormField>
      <FormAlert message={complete.error ? getErrorMessage(complete.error) : null} />
      <Button fullWidth disabled={token === ''} loading={complete.isPending} onPress={() => complete.mutate()}>
        Xác thực email
      </Button>
      {resendTo && (
        <Button fullWidth variant="outline" loading={resend.isPending} onPress={() => resend.mutate(resendTo)}>
          Gửi lại email xác thực
        </Button>
      )}
    </View>
  )
}
