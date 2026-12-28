import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { Link, useRouter } from 'expo-router'
import { ArrowLeft, MailCheck } from 'lucide-react-native'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Pressable, Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { accountRepository } from '@/features/account/model/accountRepository'
import { StudentInfoFields } from '@/features/account/view/StudentInfoFields'
import { VerifyEmailForm } from '@/features/account/view/VerifyEmailForm'
import { passwordStrength, registerSchema, type RegisterValues } from '@/features/account/viewModel/accountSchemas'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, Input, PasswordInput } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ThemeToggle } from '@/shared/ui/ThemeToggle'
import { useToast } from '@/shared/ui/ToastProvider'

const SERVER_FIELDS = ['fullName', 'email', 'studentId', 'facultyId', 'className', 'password'] as const

/** FR-ACC-01: Đăng ký tài khoản -> Chờ xác thực email. */
export default function RegisterScreen() {
  const { colors } = useAppTheme()
  const router = useRouter()
  const toast = useToast()
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const {
    control,
    handleSubmit,
    watch,
    setValue,
    setError,
    formState: { errors, isSubmitted },
  } = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { fullName: '', email: '', studentId: '', facultyId: '', className: '', password: '', confirmPassword: '' },
  })

  const passwordVal = watch('password')
  const strength = passwordStrength(passwordVal)

  const registerMutation = useMutation({
    mutationFn: (values: RegisterValues) =>
      accountRepository.register({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
        studentId: values.studentId.trim(),
        facultyId: values.facultyId,
        className: values.className,
      }),
    onMutate: () => setFormError(null),
    onSuccess: (res) => setRegisteredEmail(res.email),
    onError: (error) => {
      if (!applyServerFieldErrors(error, setError, SERVER_FIELDS)) setFormError(getErrorMessage(error))
    },
  })

  const demoVerify = useMutation({
    mutationFn: (email: string) => accountRepository.demoVerifyEmail(email),
    onSuccess: () => {
      toast.success('Đã xác thực email demo. Bạn có thể đăng nhập ngay!')
      router.replace('/(auth)/login')
    },
  })

  if (registeredEmail) {
    return (
      <ScreenContainer keyboard edges={['top', 'bottom', 'left', 'right']}>
        <View className="items-end">
          <ThemeToggle />
        </View>
        <View className="flex-1 justify-center gap-5 py-6">
          <Card className="items-center gap-3 p-6">
            <View
              style={{
                width: 56,
                height: 56,
                borderRadius: 28,
                backgroundColor: colors.status.success.bg,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <MailCheck size={28} color={colors.status.success.fg} />
            </View>
            <Text className="font-extrabold text-xl text-center" style={{ color: colors.foreground }}>
              Kiểm tra hộp thư của bạn
            </Text>
            <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
              Chúng tôi đã gửi liên kết xác thực đến{' '}
              <Text className="font-semibold" style={{ color: colors.foreground }}>
                {registeredEmail}
              </Text>
              . Mở liên kết trong email, hoặc dán liên kết đó vào đây để kích hoạt tài khoản.
            </Text>

            <VerifyEmailForm
              resendTo={registeredEmail}
              onVerified={() => {
                toast.success('Đã xác thực email. Bạn có thể đăng nhập ngay!')
                router.replace('/(auth)/login')
              }}
            />

            {USE_MOCK && (
              <Button
                variant="secondary"
                fullWidth
                loading={demoVerify.isPending}
                onPress={() => demoVerify.mutate(registeredEmail)}
              >
                Mô phỏng bấm link xác thực email (Demo)
              </Button>
            )}

            <Button fullWidth variant="ghost" onPress={() => router.replace('/(auth)/login')}>
              Quay lại đăng nhập
            </Button>
          </Card>
        </View>
      </ScreenContainer>
    )
  }

  return (
    <ScreenContainer keyboard edges={['top', 'bottom', 'left', 'right']}>
      <View className="gap-4 pb-6">
        <View className="flex-row items-center justify-between">
          <Pressable onPress={() => (router.canGoBack() ? router.back() : router.replace('/(auth)/login'))} className="flex-row items-center gap-1.5 py-1" hitSlop={8}>
            <ArrowLeft size={18} color={colors.primary} />
            <Text className="font-semibold text-sm" style={{ color: colors.primary }}>
              Đăng nhập
            </Text>
          </Pressable>
          <ThemeToggle />
        </View>

        <View className="gap-1">
          <Text className="font-extrabold text-2xl" style={{ color: colors.foreground }}>
            Tạo tài khoản mới
          </Text>
          <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
            Một tài khoản dùng chung cho mọi CLB bạn tham gia.
          </Text>
        </View>

        <Card className="gap-4">
          <Controller
            control={control}
            name="fullName"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Họ và tên" required error={errors.fullName?.message}>
                <Input placeholder="Nguyễn Văn A" value={value} onChangeText={onChange} onBlur={onBlur} hasError={!!errors.fullName} />
              </FormField>
            )}
          />

          <Controller
            control={control}
            name="email"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Email" required error={errors.email?.message}>
                <Input
                  keyboardType="email-address"
                  autoCapitalize="none"
                  autoCorrect={false}
                  placeholder="ban@vidu.com"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.email}
                />
              </FormField>
            )}
          />

          <StudentInfoFields
            values={{ studentId: watch('studentId'), facultyId: watch('facultyId'), className: watch('className') }}
            errors={errors}
            onChange={(field, value) => setValue(field, value, { shouldValidate: isSubmitted, shouldDirty: true })}
          />

          <Controller
            control={control}
            name="password"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField
                label="Mật khẩu"
                required
                error={errors.password?.message}
                hint={strength.score > 0 ? `Độ mạnh: ${strength.label}` : 'Tối thiểu 8 ký tự.'}
              >
                <PasswordInput placeholder="Tối thiểu 8 ký tự" value={value} onChangeText={onChange} onBlur={onBlur} hasError={!!errors.password} />
              </FormField>
            )}
          />

          <Controller
            control={control}
            name="confirmPassword"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Nhập lại mật khẩu" required error={errors.confirmPassword?.message}>
                <PasswordInput
                  placeholder="Nhập lại mật khẩu"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.confirmPassword}
                />
              </FormField>
            )}
          />

          <FormAlert message={formError} />

          <Button size="lg" fullWidth loading={registerMutation.isPending} onPress={handleSubmit((v) => registerMutation.mutate(v))}>
            Đăng ký
          </Button>
        </Card>

        <View className="flex-row items-center justify-center gap-1">
          <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
            Đã có tài khoản?
          </Text>
          <Link href="/(auth)/login" asChild>
            <Pressable hitSlop={8}>
              <Text className="font-semibold text-sm" style={{ color: colors.primary }}>
                Đăng nhập
              </Text>
            </Pressable>
          </Link>
        </View>
      </View>
    </ScreenContainer>
  )
}
