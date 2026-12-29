import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useRouter } from 'expo-router'
import { KeyRound } from 'lucide-react-native'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { accountRepository } from '@/features/account/model/accountRepository'
import { changePasswordSchema, passwordStrength, type ChangePasswordValues } from '@/features/account/viewModel/accountSchemas'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, PasswordInput } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { useToast } from '@/shared/ui/ToastProvider'

/** FR-ACC-04: Đổi mật khẩu; đổi xong máy chủ thu hồi mọi phiên trên thiết bị khác. */
export default function ChangePasswordScreen() {
  const { colors } = useAppTheme()
  const router = useRouter()
  const toast = useToast()
  const [formError, setFormError] = useState<string | null>(null)

  const {
    control,
    handleSubmit,
    watch,
    setError,
    formState: { errors },
  } = useForm<ChangePasswordValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  })

  const strength = passwordStrength(watch('newPassword'))

  const change = useMutation({
    mutationFn: (v: ChangePasswordValues) =>
      accountRepository.changePassword({ currentPassword: v.currentPassword, newPassword: v.newPassword }),
    onSuccess: () => {
      toast.success('Đã đổi mật khẩu. Các phiên đăng nhập ở thiết bị khác đã được thu hồi.')
      router.back()
    },
    onMutate: () => setFormError(null),
    onError: (error) => {
      if (!applyServerFieldErrors(error, setError, ['currentPassword', 'newPassword'])) setFormError(getErrorMessage(error))
    },
  })

  return (
    <ScreenContainer keyboard edges={['bottom', 'left', 'right']}>
      <View className="gap-4 pb-6">
        <Text className="font-sans text-sm leading-5" style={{ color: colors.mutedForeground }}>
          Sau khi đổi mật khẩu thành công, mọi phiên đăng nhập trên các thiết bị khác sẽ tự động đăng xuất.
        </Text>

        <Card className="gap-4">
          <Controller
            control={control}
            name="currentPassword"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Mật khẩu hiện tại" required error={errors.currentPassword?.message}>
                <PasswordInput
                  placeholder="Nhập mật khẩu đang dùng"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.currentPassword}
                />
              </FormField>
            )}
          />

          <Controller
            control={control}
            name="newPassword"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField
                label="Mật khẩu mới"
                required
                error={errors.newPassword?.message}
                hint={strength.score > 0 ? `Độ mạnh: ${strength.label}` : 'Tối thiểu 8 ký tự.'}
              >
                <PasswordInput
                  placeholder="Nhập mật khẩu mới"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.newPassword}
                />
              </FormField>
            )}
          />

          <Controller
            control={control}
            name="confirmPassword"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Nhập lại mật khẩu mới" required error={errors.confirmPassword?.message}>
                <PasswordInput
                  placeholder="Nhập lại mật khẩu mới"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.confirmPassword}
                />
              </FormField>
            )}
          />

          <FormAlert message={formError} />

          <Button
            size="lg"
            fullWidth
            loading={change.isPending}
            leftIcon={<KeyRound size={17} color={colors.primaryForeground} />}
            onPress={handleSubmit((v) => change.mutate(v))}
          >
            Đổi mật khẩu
          </Button>
        </Card>
      </View>
    </ScreenContainer>
  )
}
