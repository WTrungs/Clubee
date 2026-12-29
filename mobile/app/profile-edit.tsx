import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import * as ImagePicker from 'expo-image-picker'
import { Camera, Mail, Save } from 'lucide-react-native'
import { useEffect, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { sessionQueryKey } from '@/api/queryClient'
import { accountRepository } from '@/features/account/model/accountRepository'
import { StudentInfoFields } from '@/features/account/view/StudentInfoFields'
import { VerifyEmailForm } from '@/features/account/view/VerifyEmailForm'
import {
  emailChangeSchema,
  profileSchema,
  toProfileValues,
  toUpdateProfileRequest,
  type EmailChangeValues,
  type ProfileValues,
} from '@/features/account/viewModel/accountSchemas'
import { applyServerFieldErrors } from '@/shared/form/applyServerFieldErrors'
import { nowIso, toVnDateKey } from '@/shared/format/formatDate'
import { useSaveError } from '@/shared/hooks/useSaveError'
import { validateImageFile } from '@/shared/lib/validateUploadFile'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Avatar } from '@/shared/ui/Avatar'
import { Badge } from '@/shared/ui/Badge'
import { BottomSheet } from '@/shared/ui/BottomSheet'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { FormAlert, FormField, Input, PasswordInput } from '@/shared/ui/Input'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'
import { ErrorState, LoadingBlock } from '@/shared/ui/StateViews'
import { useToast } from '@/shared/ui/ToastProvider'

const SERVER_FIELDS = ['fullName', 'phone', 'birthDate', 'studentId', 'facultyId', 'className'] as const

/** FR-ACC-05: Hồ sơ cá nhân dùng chung cho mọi CLB (họ tên, SĐT, ngày sinh, ảnh đại diện JPG/PNG ≤ 15 MB, đổi email xác thực lại). */
export default function ProfileEditScreen() {
  const { colors } = useAppTheme()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [emailSheetOpen, setEmailSheetOpen] = useState(false)
  const [emailError, setEmailError] = useState<string | null>(null)

  const profileQuery = useQuery({
    queryKey: ['account', 'profile'],
    queryFn: accountRepository.getProfile,
  })

  const isStudent = profileQuery.data?.accountType !== 'ADMIN'
  const onSaveError = useSaveError(profileQuery.refetch)

  const profileForm = useForm<ProfileValues>({
    resolver: zodResolver(profileSchema(toVnDateKey(nowIso()), isStudent)),
    defaultValues: { fullName: '', phone: '', birthDate: '', studentId: '', facultyId: '', className: '' },
  })
  const { errors: profileErrors, isSubmitted: profileSubmitted } = profileForm.formState

  const emailForm = useForm<EmailChangeValues>({
    resolver: zodResolver(emailChangeSchema),
    defaultValues: { newEmail: '', currentPassword: '' },
  })

  useEffect(() => {
    // Đổi ảnh hoặc đổi email cũng tải lại hồ sơ: chỉ cập nhật ô chưa sửa, giữ nguyên ô đang gõ dở.
    if (profileQuery.data) profileForm.reset(toProfileValues(profileQuery.data), { keepDirtyValues: true })
  }, [profileQuery.data, profileForm])

  const saveProfile = useMutation({
    mutationFn: ({ values, version }: { values: ProfileValues; version: number }) =>
      accountRepository.updateProfile(toUpdateProfileRequest(values, version, isStudent)),
    onSuccess: (updated) => {
      profileForm.reset(toProfileValues(updated))
      queryClient.setQueryData(['account', 'profile'], updated)
      void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      toast.success('Đã cập nhật hồ sơ cá nhân.')
    },
    onError: (err) => {
      if (!applyServerFieldErrors(err, profileForm.setError, SERVER_FIELDS)) void onSaveError(err)
    },
  })

  const uploadAvatar = useMutation({
    mutationFn: accountRepository.uploadAvatar,
    onSuccess: (updated) => {
      queryClient.setQueryData(['account', 'profile'], updated)
      void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      toast.success('Đã cập nhật ảnh đại diện.')
    },
    onError: (err) => toast.error(getErrorMessage(err)),
  })

  const requestEmailChange = useMutation({
    mutationFn: accountRepository.requestEmailChange,
    onMutate: () => setEmailError(null),
    onSuccess: (res) => {
      void queryClient.invalidateQueries({ queryKey: ['account', 'profile'] })
      setEmailSheetOpen(false)
      emailForm.reset()
      toast.success(`Đã gửi liên kết xác thực tới ${res.pendingEmail}.`)
    },
    onError: (err) => {
      if (!applyServerFieldErrors(err, emailForm.setError, ['newEmail', 'currentPassword'])) setEmailError(getErrorMessage(err))
    },
  })

  const demoConfirmEmail = useMutation({
    mutationFn: accountRepository.demoConfirmEmailChange,
    onSuccess: (updated) => {
      queryClient.setQueryData(['account', 'profile'], updated)
      void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      toast.success(`Đã xác thực. Từ giờ đăng nhập bằng ${updated.email}.`)
    },
    onError: onSaveError,
  })

  const onEmailVerified = () => {
    void queryClient.invalidateQueries({ queryKey: ['account', 'profile'] })
    void queryClient.invalidateQueries({ queryKey: sessionQueryKey })
    toast.success('Đã xác thực. Từ giờ hãy đăng nhập bằng email mới.')
  }

  const closeEmailSheet = () => {
    setEmailSheetOpen(false)
    setEmailError(null)
    // Không giữ mật khẩu vừa gõ trong form sau khi đóng.
    emailForm.reset()
  }

  const pickAvatar = async () => {
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync()
    if (!perm.granted) {
      toast.error('Cần quyền thư viện ảnh để đổi ảnh đại diện.')
      return
    }
    const res = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ['images'],
      allowsEditing: true,
      aspect: [1, 1],
      quality: 0.85,
    })
    if (res.canceled || !res.assets[0]) return
    const asset = res.assets[0]
    // Ảnh đã qua bước cắt nên tên gốc (ví dụ .heic) không còn đúng. Định dạng thật được kiểm khi tải lên.
    const isPng = asset.mimeType === 'image/png'
    const picked = { name: isPng ? 'avatar.png' : 'avatar.jpg', mimeType: isPng ? 'image/png' : 'image/jpeg' }
    const error = validateImageFile({ ...picked, size: asset.fileSize }, 'Ảnh đại diện')
    if (error) {
      toast.error(error)
      return
    }
    uploadAvatar.mutate({ uri: asset.uri, size: asset.fileSize ?? 0, ...picked })
  }

  const profile = profileQuery.data

  return (
    <ScreenContainer keyboard edges={['bottom', 'left', 'right']}>
      {profileQuery.isPending ? (
        <LoadingBlock label="Đang tải hồ sơ…" />
      ) : profileQuery.error || !profile ? (
        <ErrorState error={profileQuery.error} onRetry={() => void profileQuery.refetch()} />
      ) : (
        <View className="gap-4 pb-6">
          <Card className="flex-row items-center gap-4">
            <Avatar name={profile.fullName} uri={profile.avatarUrl} size="lg" />
            <View className="flex-1 min-w-0 gap-2">
              <Text className="font-bold text-base" style={{ color: colors.foreground }} numberOfLines={1}>
                {profile.fullName}
              </Text>
              <Button
                size="sm"
                variant="outline"
                loading={uploadAvatar.isPending}
                leftIcon={<Camera size={15} color={colors.foreground} />}
                onPress={() => void pickAvatar()}
              >
                Đổi ảnh đại diện
              </Button>
              <Text className="font-sans text-[11px]" style={{ color: colors.mutedForeground }}>
                JPG hoặc PNG, tối đa 15 MB.
              </Text>
            </View>
          </Card>

          <Card className="gap-4">
            <Controller
              control={profileForm.control}
              name="fullName"
              render={({ field: { onChange, onBlur, value } }) => (
                <FormField label="Họ và tên" required error={profileForm.formState.errors.fullName?.message}>
                  <Input value={value} onChangeText={onChange} onBlur={onBlur} hasError={!!profileForm.formState.errors.fullName} />
                </FormField>
              )}
            />
            <Controller
              control={profileForm.control}
              name="phone"
              render={({ field: { onChange, onBlur, value } }) => (
                <FormField label="Số điện thoại" error={profileForm.formState.errors.phone?.message}>
                  <Input
                    keyboardType="phone-pad"
                    placeholder="09xx xxx xxx"
                    value={value}
                    onChangeText={onChange}
                    onBlur={onBlur}
                    hasError={!!profileForm.formState.errors.phone}
                  />
                </FormField>
              )}
            />
            <Controller
              control={profileForm.control}
              name="birthDate"
              render={({ field: { onChange, onBlur, value } }) => (
                <FormField label="Ngày sinh" error={profileForm.formState.errors.birthDate?.message} hint="Định dạng dd/mm/yyyy">
                  <Input
                    placeholder="dd/mm/yyyy"
                    maxLength={10}
                    value={value}
                    onChangeText={onChange}
                    onBlur={onBlur}
                    hasError={!!profileForm.formState.errors.birthDate}
                  />
                </FormField>
              )}
            />
            {isStudent && (
              <StudentInfoFields
                values={{ studentId: profileForm.watch('studentId'), facultyId: profileForm.watch('facultyId'), className: profileForm.watch('className') }}
                errors={profileErrors}
                onChange={(field, value) => profileForm.setValue(field, value, { shouldValidate: profileSubmitted, shouldDirty: true })}
              />
            )}
            <Button
              fullWidth
              loading={saveProfile.isPending}
              leftIcon={<Save size={17} color={colors.primaryForeground} />}
              onPress={profileForm.handleSubmit((values) => saveProfile.mutate({ values, version: profile.version }))}
            >
              Lưu hồ sơ
            </Button>
          </Card>

          <Card className="gap-3">
            <View className="flex-row items-center justify-between gap-2">
              <View className="flex-1 min-w-0 gap-0.5">
                <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
                  Email đăng nhập
                </Text>
                <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }} numberOfLines={1}>
                  {profile.email}
                </Text>
              </View>
              <Button
                size="sm"
                variant="outline"
                leftIcon={<Mail size={15} color={colors.foreground} />}
                onPress={() => setEmailSheetOpen(true)}
              >
                Đổi email
              </Button>
            </View>
            {profile.pendingEmail && (
              <View className="rounded-xl p-3 gap-1" style={{ backgroundColor: colors.status.warning.bg }}>
                <Badge label="Chờ xác thực email mới" tone="warning" />
                <Text className="font-sans text-xs" style={{ color: colors.status.warning.fg }}>
                  Email mới ({profile.pendingEmail}) chỉ có hiệu lực sau khi bạn mở liên kết trong thư, hoặc dán liên kết đó vào ô dưới đây.
                </Text>
              </View>
            )}
            {profile.pendingEmail && <VerifyEmailForm onVerified={onEmailVerified} />}
            {USE_MOCK && profile.pendingEmail && (
              <Button variant="secondary" fullWidth loading={demoConfirmEmail.isPending} onPress={() => demoConfirmEmail.mutate()}>
                Mô phỏng bấm link xác thực email (Demo)
              </Button>
            )}
          </Card>
        </View>
      )}

      <BottomSheet
        open={emailSheetOpen}
        onClose={closeEmailSheet}
        title="Đổi email tài khoản"
        description="Email cũ vẫn dùng để đăng nhập cho tới khi bạn xác thực email mới."
        footer={
          <Button
            fullWidth
            loading={requestEmailChange.isPending}
            onPress={emailForm.handleSubmit((v) => requestEmailChange.mutate(v))}
          >
            Gửi liên kết xác thực
          </Button>
        }
      >
        <View className="gap-4">
          <Controller
            control={emailForm.control}
            name="newEmail"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Email mới" required error={emailForm.formState.errors.newEmail?.message}>
                <Input
                  keyboardType="email-address"
                  autoCapitalize="none"
                  placeholder="email.moi@vidu.com"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!emailForm.formState.errors.newEmail}
                />
              </FormField>
            )}
          />
          <Controller
            control={emailForm.control}
            name="currentPassword"
            render={({ field: { onChange, onBlur, value } }) => (
              <FormField label="Mật khẩu hiện tại" required error={emailForm.formState.errors.currentPassword?.message}>
                <PasswordInput
                  placeholder="Nhập mật khẩu để xác nhận"
                  value={value}
                  onChangeText={onChange}
                  onBlur={onBlur}
                  hasError={!!emailForm.formState.errors.currentPassword}
                />
              </FormField>
            )}
          />
          <FormAlert message={emailError} />
        </View>
      </BottomSheet>
    </ScreenContainer>
  )
}
