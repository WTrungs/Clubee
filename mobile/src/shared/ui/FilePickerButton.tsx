import * as DocumentPicker from 'expo-document-picker'
import { Paperclip, X } from 'lucide-react-native'
import { Pressable, Text, View } from 'react-native'
import type { PickedFile } from '@/api/commonTypes'
import { formatFileSize, resolveAllowedMimeType, UPLOAD_HINT, validateUploadFile } from '@/shared/lib/validateUploadFile'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import { Button } from './Button'
import { useToast } from './ToastProvider'

interface FilePickerButtonProps {
  files: PickedFile[]
  onChange: (files: PickedFile[]) => void
  maxFiles?: number
  label?: string
  disabled?: boolean
}

/**
 * Bộ chọn tệp dùng chung cho cả Người 1 và Người 2 (FR-TASK-03, FR-TASK-07).
 * Kiểm tra định dạng & giới hạn 15 MB ngay tại thiết bị trước khi gửi (IF-05, NFR-PERF-03).
 */
export function FilePickerButton({
  files,
  onChange,
  maxFiles = 5,
  label = 'Đính kèm tệp',
  disabled = false,
}: FilePickerButtonProps) {
  const { colors } = useAppTheme()
  const toast = useToast()

  const pick = async () => {
    try {
      const result = await DocumentPicker.getDocumentAsync({
        multiple: maxFiles > 1,
        copyToCacheDirectory: true,
        type: [
          'image/jpeg',
          'image/png',
          'application/pdf',
          'application/octet-stream',
          'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
          'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        ],
      })
      if (result.canceled) return
      const valid: PickedFile[] = []
      for (const asset of result.assets) {
        const reportedMime = asset.mimeType?.trim().toLowerCase()
        const mimeType = !reportedMime || reportedMime === 'application/octet-stream'
          ? resolveAllowedMimeType(asset.name)
          : reportedMime
        const check = validateUploadFile({ name: asset.name, size: asset.size, mimeType })
        if (!check.ok) {
          toast.error(check.message)
          continue
        }
        valid.push({
          uri: asset.uri,
          name: asset.name,
          size: asset.size ?? 0,
          mimeType: mimeType ?? 'application/octet-stream',
        })
      }
      const next = [...files, ...valid].slice(0, maxFiles)
      if (files.length + valid.length > maxFiles) {
        toast.info(`Tối đa ${maxFiles} tệp đính kèm.`)
      }
      onChange(next)
    } catch {
      toast.error('Không mở được trình chọn tệp.')
    }
  }

  return (
    <View className="gap-2">
      <Button
        variant="outline"
        size="sm"
        disabled={disabled || files.length >= maxFiles}
        onPress={() => void pick()}
        leftIcon={<Paperclip size={16} color={colors.foreground} />}
      >
        {`${label} (${files.length}/${maxFiles})`}
      </Button>
      <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
        {UPLOAD_HINT}
      </Text>
      {files.length > 0 && (
        <View className="gap-1.5">
          {files.map((file, idx) => (
            <View
              key={`${file.uri}-${idx}`}
              className="flex-row items-center justify-between gap-2 rounded-xl px-3 py-2"
              style={{ backgroundColor: colors.muted }}
            >
              <View className="flex-1 min-w-0">
                <Text className="font-medium text-xs" style={{ color: colors.foreground }} numberOfLines={1}>
                  {file.name}
                </Text>
                <Text className="font-sans text-[11px]" style={{ color: colors.mutedForeground }}>
                  {file.size > 0 ? formatFileSize(file.size) : 'Chưa rõ dung lượng'}
                </Text>
              </View>
              <Pressable
                onPress={() => onChange(files.filter((_, i) => i !== idx))}
                disabled={disabled}
                hitSlop={8}
                accessibilityLabel={`Gỡ tệp ${file.name}`}
              >
                <X size={16} color={colors.mutedForeground} />
              </Pressable>
            </View>
          ))}
        </View>
      )}
    </View>
  )
}
