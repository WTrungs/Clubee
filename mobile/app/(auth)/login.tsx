import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { Link, useIsFocused } from 'expo-router'
import { StatusBar } from 'expo-status-bar'
import { ArrowRight, FlaskConical } from 'lucide-react-native'
import { Controller, useForm } from 'react-hook-form'
import { Pressable, Text, TouchableOpacity, View } from 'react-native'
import { ApiError, getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { demoAccounts } from '@/api/mocks/demoAccounts'
import { accountRepository } from '@/features/account/model/accountRepository'
import { LOGIN_BANNER_OVERLAP, LoginBanner } from '@/features/account/view/LoginBanner'
import { VerifyEmailForm } from '@/features/account/view/VerifyEmailForm'
import { loginSchema, type LoginValues } from '@/features/account/viewModel/accountSchemas'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Avatar } from '@/shared/ui/Avatar'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, Input, PasswordInput } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

/** FR-ACC-02: Đăng nhập (copy giao diện & tài khoản demo từ bản web). */
export default function LoginScreen() {
  const { colors } = useAppTheme()
  const { signInUser } = useSession()
  const focused = useIsFocused()

  const {
    control,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  const login = useMutation({
    mutationFn: accountRepository.login,
    onSuccess: (user) => {
      // Cập nhật session ngay trên SessionProvider; AppNavigator tự chuyển vào /(tabs) sau khi user sẵn sàng.
      signInUser(user)
    },
  })

  const unverifiedEmail = login.error instanceof ApiError && login.error.code === 'EMAIL_NOT_VERIFIED' ? login.variables?.email : undefined

  const pickDemo = (email: string) => {
    setValue('email', email, { shouldValidate: true })
    setValue('password', '12345678', { shouldValidate: true })
  }

  return (
    <ScreenContainer keyboard padded={false} edges={['bottom', 'left', 'right']}>
      {focused && <StatusBar style="light" />}
      <LoginBanner active={focused} />
      <View
        className="flex-1 gap-5 px-[18px] pt-6 pb-7"
        style={{
          marginTop: -LOGIN_BANNER_OVERLAP,
          borderTopLeftRadius: 24,
          borderTopRightRadius: 24,
          backgroundColor: colors.background,
        }}
      >
        <View className="gap-1">
          <Text className="font-extrabold text-2xl" style={{ color: colors.foreground }}>
            Chào mừng trở lại
          </Text>
          <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
            Đăng nhập để vào CLB của bạn.
          </Text>
        </View>

        <Card className="gap-4">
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

          <Controller
            control={control}
            name="password"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField
                label="Mật khẩu"
                required
                error={errors.password?.message}
                labelAside={
                  <Link href="/(auth)/forgot-password" asChild>
                    <Pressable hitSlop={8}>
                      <Text className="font-semibold text-xs" style={{ color: colors.primary }}>
                        Quên mật khẩu?
                      </Text>
                    </Pressable>
                  </Link>
                }
              >
                <PasswordInput
                  placeholder="Nhập mật khẩu"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!errors.password}
                />
              </FormField>
            )}
          />

          <FormAlert message={login.error ? getErrorMessage(login.error) : null} />

          <Button
            size="lg"
            fullWidth
            loading={login.isPending}
            rightIcon={<ArrowRight size={18} color={colors.primaryForeground} />}
            onPress={handleSubmit((values) => login.mutate(values))}
          >
            Đăng nhập
          </Button>
        </Card>

        {unverifiedEmail && login.variables && (
          <Card className="gap-3">
            <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
              Xác thực email để đăng nhập
            </Text>
            <VerifyEmailForm resendTo={unverifiedEmail} onVerified={() => login.mutate(login.variables)} />
          </Card>
        )}

        <View className="flex-row items-center justify-center gap-1">
          <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
            Chưa có tài khoản?
          </Text>
          <Link href="/(auth)/register" asChild>
            <Pressable hitSlop={8}>
              <Text className="font-semibold text-sm" style={{ color: colors.primary }}>
                Đăng ký
              </Text>
            </Pressable>
          </Link>
        </View>

        {USE_MOCK && (
          <View
            className="rounded-2xl p-3.5 gap-2.5"
            style={{
              backgroundColor: colors.card,
              borderWidth: 1,
              borderStyle: 'dashed',
              borderColor: colors.border,
            }}
          >
            <View className="flex-row items-center gap-2">
              <FlaskConical size={16} color={colors.primary} />
              <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
                Tài khoản demo (chế độ mock)
              </Text>
            </View>
            <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
              Chạm vào một vai trò để điền nhanh email và mật khẩu demo (từ 8 ký tự).
            </Text>
            <View className="gap-2">
              {demoAccounts.map((account) => (
                <TouchableOpacity
                  key={account.email}
                  activeOpacity={0.82}
                  disabled={login.isPending}
                  onPress={() => pickDemo(account.email)}
                  accessibilityRole="button"
                  style={{
                    flexDirection: 'row',
                    alignItems: 'center',
                    gap: 10,
                    padding: 10,
                    borderRadius: 12,
                    borderWidth: 1,
                    borderColor: colors.border,
                    backgroundColor: colors.background,
                  }}
                >
                  <Avatar name={account.fullName} size="sm" />
                  <View style={{ flex: 1, minWidth: 0 }}>
                    <Text className="font-semibold text-sm" style={{ color: colors.foreground }} numberOfLines={1}>
                      {account.roleLabel}: {account.fullName}
                    </Text>
                    <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                      {account.description}
                    </Text>
                  </View>
                </TouchableOpacity>
              ))}
            </View>
          </View>
        )}
      </View>
    </ScreenContainer>
  )
}
