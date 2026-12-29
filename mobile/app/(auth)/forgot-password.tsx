import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { ArrowLeft, KeyRound, MailCheck } from 'lucide-react-native'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Pressable, Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { accountRepository } from '@/features/account/model/accountRepository'
import {
  forgotPasswordSchema,
  resetPasswordSchema,
  type ForgotPasswordValues,
  type ResetPasswordValues,
} from '@/features/account/viewModel/accountSchemas'
import { extractToken } from '@/shared/lib/extractToken'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, Input, PasswordInput } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ThemeToggle } from '@/shared/ui/ThemeToggle'
import { useToast } from '@/shared/ui/ToastProvider'

/** FR-ACC-03: Quên mật khẩu (gửi liên kết đặt lại 30 phút + đặt mật khẩu mới). */
export default function ForgotPasswordScreen() {
  const { colors } = useAppTheme()
  const router = useRouter()
  const toast = useToast()
  const [step, setStep] = useState<'request' | 'sent' | 'reset'>('request')
  const [sentEmail, setSentEmail] = useState('')
  const [resetLink, setResetLink] = useState(USE_MOCK ? 'demo-reset-valid' : '')
  const resetToken = extractToken(resetLink)

  const reqForm = useForm<ForgotPasswordValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  })

  const resetForm = useForm<ResetPasswordValues>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { newPassword: '', confirmPassword: '' },
  })

  const sendReq = useMutation({
    mutationFn: (v: ForgotPasswordValues) => accountRepository.requestPasswordReset(v.email.trim()),
    onSuccess: (_, v) => {
      setSentEmail(v.email.trim())
      setStep('sent')
    },
  })

  const completeReset = useMutation({
    mutationFn: (v: ResetPasswordValues) => accountRepository.completePasswordReset(resetToken, { newPassword: v.newPassword }),
    onSuccess: () => {
      toast.success('Đã đặt lại mật khẩu mới. Hãy đăng nhập lại.')
      router.replace('/(auth)/login')
    },
  })

  const goBack = () => {
    if (step === 'reset') setStep('request')
    else if (router.canGoBack()) router.back()
    else router.replace('/(auth)/login')
  }

  return (
    <ScreenContainer keyboard edges={['top', 'bottom', 'left', 'right']}>
      <View className="gap-4 pb-6">
        <View className="flex-row items-center justify-between">
          <Pressable onPress={goBack} className="flex-row items-center gap-1.5 py-1" hitSlop={8}>
            <ArrowLeft size={18} color={colors.primary} />
            <Text className="font-semibold text-sm" style={{ color: colors.primary }}>
              Quay lại
            </Text>
          </Pressable>
          <ThemeToggle />
        </View>

        {step === 'request' && (
          <>
            <View className="gap-1">
              <Text className="font-extrabold text-2xl" style={{ color: colors.foreground }}>
                Quên mật khẩu
              </Text>
              <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
                Nhập email đã đăng ký, chúng tôi sẽ gửi liên kết đặt lại mật khẩu (có hiệu lực 30 phút, dùng một lần).
              </Text>
            </View>
            <Card className="gap-4">
              <Controller
                control={reqForm.control}
                name="email"
                render={({ field: { onChange, onBlur, value } }) => (
                  <FormField label="Email" required error={reqForm.formState.errors.email?.message}>
                    <Input
                      keyboardType="email-address"
                      autoCapitalize="none"
                      autoCorrect={false}
                      placeholder="ban@vidu.com"
                      value={value}
                      onChangeText={onChange}
                      onBlur={onBlur}
                      hasError={!!reqForm.formState.errors.email}
                    />
                  </FormField>
                )}
              />
              <FormAlert message={sendReq.error ? getErrorMessage(sendReq.error) : null} />
              <Button size="lg" fullWidth loading={sendReq.isPending} onPress={reqForm.handleSubmit((v) => sendReq.mutate(v))}>
                Gửi liên kết đặt lại
              </Button>
              <Button variant="ghost" fullWidth onPress={() => setStep('reset')}>
                Tôi đã có liên kết đặt lại
              </Button>
            </Card>
          </>
        )}

        {step === 'sent' && (
          <Card className="items-center gap-3 p-6">
            <View
              style={{
                width: 56,
                height: 56,
                borderRadius: 28,
                backgroundColor: colors.status.info.bg,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <MailCheck size={28} color={colors.status.info.fg} />
            </View>
            <Text className="font-extrabold text-xl text-center" style={{ color: colors.foreground }}>
              Đã gửi liên kết đặt lại
            </Text>
            <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
              Nếu email <Text className="font-semibold">{sentEmail}</Text> có tài khoản trên Clubee, bạn sẽ nhận được liên kết đặt lại mật khẩu có hạn 30 phút.
            </Text>
            <Button
              fullWidth
              leftIcon={<KeyRound size={16} color={colors.primaryForeground} />}
              onPress={() => setStep('reset')}
            >
              Dán liên kết, đặt mật khẩu mới
            </Button>
            <Button fullWidth variant="ghost" onPress={() => router.replace('/(auth)/login')}>
              Về trang đăng nhập
            </Button>
          </Card>
        )}

        {step === 'reset' && (
          <>
            <View className="gap-1">
              <Text className="font-extrabold text-2xl" style={{ color: colors.foreground }}>
                Đặt mật khẩu mới
              </Text>
              <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
                Sau khi đặt xong, liên kết cũ sẽ tự động hết hiệu lực.
              </Text>
            </View>
            <Card className="gap-4">
              <FormField label="Liên kết đặt lại mật khẩu" required hint="Sao chép liên kết trong email rồi dán vào đây.">
                <Input
                  placeholder="https://…/reset-password?token=…"
                  value={resetLink}
                  onChangeText={setResetLink}
                  autoCapitalize="none"
                  autoCorrect={false}
                />
              </FormField>
              <Controller
                control={resetForm.control}
                name="newPassword"
                render={({ field: { onChange, onBlur, value } }) => (
                  <FormField label="Mật khẩu mới" required error={resetForm.formState.errors.newPassword?.message}>
                    <PasswordInput
                      placeholder="Tối thiểu 8 ký tự"
                      value={value}
                      onChangeText={onChange}
                      onBlur={onBlur}
                      hasError={!!resetForm.formState.errors.newPassword}
                    />
                  </FormField>
                )}
              />
              <Controller
                control={resetForm.control}
                name="confirmPassword"
                render={({ field: { onChange, onBlur, value } }) => (
                  <FormField label="Nhập lại mật khẩu mới" required error={resetForm.formState.errors.confirmPassword?.message}>
                    <PasswordInput
                      placeholder="Nhập lại mật khẩu mới"
                      value={value}
                      onChangeText={onChange}
                      onBlur={onBlur}
                      hasError={!!resetForm.formState.errors.confirmPassword}
                    />
                  </FormField>
                )}
              />
              <FormAlert message={completeReset.error ? getErrorMessage(completeReset.error) : null} />
              <Button size="lg" fullWidth disabled={resetToken === ''} loading={completeReset.isPending} onPress={resetForm.handleSubmit((v) => completeReset.mutate(v))}>
                Lưu mật khẩu mới
              </Button>
            </Card>
          </>
        )}
      </View>
    </ScreenContainer>
  )
}
