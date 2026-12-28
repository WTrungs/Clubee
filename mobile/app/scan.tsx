import { useMutation, useQueryClient } from '@tanstack/react-query'
import { CameraView, useCameraPermissions } from 'expo-camera'
import { AlertTriangle, Camera, CheckCircle2, QrCode, RotateCcw, XCircle } from 'lucide-react-native'
import { useCallback, useRef, useState } from 'react'
import { ActivityIndicator, Linking, Text, View } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import { attendanceRepository } from '@/features/qrScan/model/attendanceRepository'
import {
  parseAttendancePayload,
  type AttendanceCheckIn,
  type AttendanceStatus,
  type ParsedAttendancePayload,
} from '@/features/qrScan/model/attendanceTypes'
import { formatDateTime } from '@/shared/format/formatDate'
import { useAppTheme } from '@/shared/theme/ThemeProvider'
import type { Tone } from '@/shared/theme/tokens'
import { Badge } from '@/shared/ui/Badge'
import { Button } from '@/shared/ui/Button'
import { Card } from '@/shared/ui/Card'
import { ScreenContainer } from '@/shared/ui/ScreenContainer'

type ScanPhase =
  | { kind: 'scanning' }
  | { kind: 'submitting' }
  | { kind: 'done'; result: AttendanceCheckIn }
  | { kind: 'failed'; message: string }

const STATUS_LABEL: Record<AttendanceStatus, string> = {
  PRESENT: 'Có mặt',
  LATE: 'Đi muộn',
  EXCUSED: 'Vắng có phép',
  ABSENT: 'Vắng không phép',
}

const STATUS_TONE: Record<AttendanceStatus, Tone> = {
  PRESENT: 'success',
  LATE: 'warning',
  EXCUSED: 'warning',
  ABSENT: 'danger',
}

function outcomeOf(result: AttendanceCheckIn): { tone: 'success' | 'warning'; title: string; message: string } {
  const at = formatDateTime(result.recordedAt)
  if (!result.alreadyRecorded) {
    return { tone: 'success', title: 'Đã điểm danh', message: `Ghi nhận ${STATUS_LABEL[result.status]} lúc ${at}.` }
  }
  if (result.status === 'PRESENT' || result.status === 'LATE') {
    return { tone: 'success', title: 'Bạn đã điểm danh trước đó', message: `Đã ghi nhận ${STATUS_LABEL[result.status]} lúc ${at}.` }
  }
  return {
    tone: 'warning',
    title: 'Chưa ghi bạn có mặt',
    message: `Bạn đang được ghi ${STATUS_LABEL[result.status]} từ ${at}. Báo người phụ trách để sửa điểm danh.`,
  }
}

/**
 * FR-ATT-06 & NFR-USA-02: Quét mã QR điểm danh bằng camera Android (tối đa 2 thao tác từ khi mở app).
 * Tự khóa sau lần đọc đầu tiên để không gửi trùng, có sẵn mã quét thử khi chạy chế độ mock / giả lập.
 */
export default function ScanQrScreen() {
  const { colors } = useAppTheme()
  const queryClient = useQueryClient()
  const [permission, requestPermission] = useCameraPermissions()
  const [phase, setPhase] = useState<ScanPhase>({ kind: 'scanning' })
  const lockedRef = useRef(false)

  const checkIn = useMutation({
    mutationFn: (parsed: Extract<ParsedAttendancePayload, { ok: true }>) =>
      attendanceRepository.checkIn(parsed.activity, { code: parsed.code, day: parsed.day }),
  })

  const handlePayload = useCallback(
    (raw: string) => {
      if (lockedRef.current) return
      lockedRef.current = true
      const parsed = parseAttendancePayload(raw)
      if (!parsed.ok) {
        setPhase({ kind: 'failed', message: parsed.message })
        return
      }
      setPhase({ kind: 'submitting' })
      checkIn.mutate(parsed, {
        onSuccess: (result) => {
          setPhase({ kind: 'done', result })
          for (const part of ['report', 'activity', 'calendar']) {
            void queryClient.invalidateQueries({ queryKey: ['member', part] })
          }
        },
        onError: (err) => setPhase({ kind: 'failed', message: getErrorMessage(err) }),
      })
    },
    [checkIn, queryClient],
  )

  const resetScanner = () => {
    lockedRef.current = false
    setPhase({ kind: 'scanning' })
  }

  const outcome = phase.kind === 'done' ? outcomeOf(phase.result) : null

  return (
    <ScreenContainer edges={['bottom', 'left', 'right']}>
      <View className="gap-4 pb-6">
        <Text className="font-sans text-sm" style={{ color: colors.mutedForeground }}>
          Đưa khung camera vào mã QR điểm danh của buổi sinh hoạt hoặc sự kiện. Mã QR đổi mới mỗi 30 giây.
        </Text>

        {phase.kind === 'scanning' && (
          <View
            className="overflow-hidden rounded-2xl"
            style={{
              aspectRatio: 1,
              maxHeight: 360,
              width: '100%',
              backgroundColor: colors.brand,
              borderWidth: 1,
              borderColor: colors.border,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            {!permission ? (
              <ActivityIndicator color="#ffffff" />
            ) : !permission.granted ? (
              <View className="items-center gap-3 px-6">
                <Camera size={36} color="#ffffff" />
                <Text className="font-bold text-base text-center" style={{ color: '#ffffff' }}>
                  Cần quyền dùng Camera
                </Text>
                <Text className="font-sans text-xs text-center leading-5" style={{ color: 'rgba(255,255,255,0.82)' }}>
                  Clubee dùng camera chỉ để quét mã QR điểm danh.
                </Text>
                <View className="flex-row flex-wrap justify-center gap-2 mt-1">
                  <Button size="sm" onPress={() => void requestPermission()}>
                    Cho phép Camera
                  </Button>
                  {!permission.canAskAgain && (
                    <Button size="sm" variant="outline" onPress={() => void Linking.openSettings()}>
                      Mở Cài đặt
                    </Button>
                  )}
                </View>
              </View>
            ) : (
              <View className="w-full h-full">
                <CameraView
                  style={{ flex: 1 }}
                  facing="back"
                  barcodeScannerSettings={{ barcodeTypes: ['qr'] }}
                  onBarcodeScanned={(event) => handlePayload(event.data)}
                />
                <View
                  pointerEvents="none"
                  style={{
                    position: 'absolute',
                    inset: 0,
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  <View
                    style={{
                      width: 210,
                      height: 210,
                      borderRadius: 20,
                      borderWidth: 3,
                      borderColor: '#ffffff',
                      backgroundColor: 'rgba(15, 27, 51, 0.12)',
                    }}
                  />
                </View>
              </View>
            )}
          </View>
        )}

        {phase.kind === 'submitting' && (
          <Card className="items-center gap-3 py-10">
            <ActivityIndicator size="large" color={colors.primary} />
            <Text className="font-semibold text-base" style={{ color: colors.foreground }}>
              Đang xác nhận điểm danh…
            </Text>
          </Card>
        )}

        {phase.kind === 'done' && outcome && (
          <Card className="items-center gap-3 p-6">
            <View
              style={{
                width: 58,
                height: 58,
                borderRadius: 29,
                backgroundColor: colors.status[outcome.tone].bg,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              {outcome.tone === 'success' ? (
                <CheckCircle2 size={30} color={colors.status.success.fg} />
              ) : (
                <AlertTriangle size={30} color={colors.status.warning.fg} />
              )}
            </View>
            <Badge label={STATUS_LABEL[phase.result.status]} tone={STATUS_TONE[phase.result.status]} />
            <Text className="font-extrabold text-xl text-center" style={{ color: colors.foreground }}>
              {outcome.title}
            </Text>
            <Text className="font-semibold text-sm text-center" style={{ color: colors.foreground }}>
              {phase.result.activity.name}
            </Text>
            <Text className="font-sans text-xs text-center" style={{ color: colors.mutedForeground }}>
              {phase.result.clubName}
            </Text>
            <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
              {outcome.message}
            </Text>
            <Button
              variant="outline"
              fullWidth
              leftIcon={<RotateCcw size={16} color={colors.foreground} />}
              onPress={resetScanner}
            >
              Quét mã khác
            </Button>
          </Card>
        )}

        {phase.kind === 'failed' && (
          <Card className="items-center gap-3 p-6">
            <View
              style={{
                width: 56,
                height: 56,
                borderRadius: 28,
                backgroundColor: colors.status.danger.bg,
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <XCircle size={28} color={colors.status.danger.fg} />
            </View>
            <Text className="font-bold text-lg text-center" style={{ color: colors.foreground }}>
              Không điểm danh được
            </Text>
            <Text className="font-sans text-sm text-center leading-5" style={{ color: colors.mutedForeground }}>
              {phase.message}
            </Text>
            <Button fullWidth leftIcon={<RotateCcw size={16} color={colors.primaryForeground} />} onPress={resetScanner}>
              Quét lại
            </Button>
          </Card>
        )}

        {USE_MOCK && phase.kind === 'scanning' && (
          <View
            className="rounded-2xl p-4 gap-2.5"
            style={{ backgroundColor: colors.card, borderWidth: 1, borderStyle: 'dashed', borderColor: colors.border }}
          >
            <View className="flex-row items-center gap-2">
              <QrCode size={16} color={colors.primary} />
              <Text className="font-bold text-sm" style={{ color: colors.foreground }}>
                Thử quét nhanh (chế độ mock / máy ảo)
              </Text>
            </View>
            <Text className="font-sans text-xs" style={{ color: colors.mutedForeground }}>
              Dùng khi kiểm thử trên Emulator không có camera thật:
            </Text>
            <View className="gap-2">
              <Button
                size="sm"
                variant="secondary"
                fullWidth
                onPress={() => handlePayload('clubee://attendance?type=SESSION&club=c-guitar&id=ses-1&code=GUITAR-NOW')}
              >
                Quét mã Có mặt (CLB Guitar)
              </Button>
              <Button
                size="sm"
                variant="outline"
                fullWidth
                onPress={() => handlePayload('clubee://attendance?type=SESSION&club=c-guitar&id=ses-1&code=GUITAR-LATE')}
              >
                Quét mã Đi muộn (CLB Guitar)
              </Button>
              <Button
                size="sm"
                variant="outline"
                fullWidth
                onPress={() => handlePayload('clubee://attendance?type=SESSION&club=c-guitar&id=ses-1&code=GUITAR-EXPIRED')}
              >
                Quét mã đã hết hạn
              </Button>
            </View>
          </View>
        )}
      </View>
    </ScreenContainer>
  )
}
