import Constants from 'expo-constants'
import * as Device from 'expo-device'
import * as Notifications from 'expo-notifications'
import type { Href } from 'expo-router'
import { Platform } from 'react-native'
import { getErrorMessage } from '@/api/apiError'
import { USE_MOCK } from '@/api/config'
import type { CurrentUser } from '@/features/account/model/accountTypes'
import { notificationRepository } from '../model/notificationRepository'
import type { NotificationCategory, NotificationTarget } from '../model/notificationTypes'

const NON_CLUB_SCOPED_TARGETS = new Set(['APPLICATION', 'DIRECTORY', 'INVITATION', 'RECRUITMENT'])

export type NotificationAccessResult =
  | { allowed: true; route: Href; switchClubId?: string; switchStaffEventId?: string }
  | { allowed: false; reason: string }

/**
 * BR-SEC-02: Kiểm tra lại quyền thuộc CLB tại thời điểm người dùng bấm vào thông báo đẩy / thông báo trong app.
 * Tự động chuyển đúng CLB đang hoạt động nếu thông báo thuộc CLB khác mà người dùng vẫn đang là thành viên / BTC.
 */
export function checkNotificationAccess(
  target: NotificationTarget | null,
  user: CurrentUser | null,
): NotificationAccessResult {
  const route = resolveNotificationRoute(target)
  if (!target || !route) {
    return { allowed: false, reason: 'Thông báo này không gắn màn hình đích cụ thể.' }
  }
  if (!user) {
    return { allowed: false, reason: 'Vui lòng đăng nhập để mở nội dung thông báo.' }
  }
  if (!target.clubId || NON_CLUB_SCOPED_TARGETS.has(target.type)) {
    return { allowed: true, route }
  }

  const membership = user.memberships.find((m) => m.clubId === target.clubId)
  // Chờ duyệt thì chỉ mở được màn hình tư cách, nơi báo yêu cầu đang chờ.
  if (membership && (membership.memberStatus !== 'PENDING' || target.type === 'CLUB')) {
    return { allowed: true, route, switchClubId: membership.clubId }
  }

  const staffEvent = user.staffEvents.find((e) => e.clubId === target.clubId)
  if (staffEvent) {
    return { allowed: true, route, switchStaffEventId: staffEvent.eventId }
  }

  return {
    allowed: false,
    reason: membership
      ? 'Yêu cầu gia nhập CLB này đang chờ duyệt nên bạn chưa xem được nội dung.'
      : 'Bạn không còn quyền truy cập nội dung thuộc CLB này.',
  }
}

/** Vừa được duyệt vào CLB hay thêm vào BTC thì máy này chưa kịp biết, nên hỏi lại máy chủ trước khi từ chối. */
export async function checkFreshNotificationAccess(
  target: NotificationTarget | null,
  user: CurrentUser | null,
  refreshSession: () => Promise<CurrentUser | null>,
): Promise<NotificationAccessResult> {
  const access = checkNotificationAccess(target, user)
  if (!user || !target || !resolveNotificationRoute(target)) return access
  const awaitingApproval = user.memberships.some((m) => m.clubId === target.clubId && m.memberStatus === 'PENDING')
  return access.allowed && !awaitingApproval ? access : checkNotificationAccess(target, await refreshSession())
}

/** Ánh xạ trang đích khi bấm thông báo trong app hoặc bấm Push FCM (FR-NOT-03, FR-NOT-04, BR-SEC-02). */
export function resolveNotificationRoute(target: NotificationTarget | null): Href | null {
  if (!target) return null
  switch (target.type) {
    case 'APPLICATION':
      return '/applications'
    case 'SESSION':
      return target.id && target.clubId
        ? { pathname: '/sessions/[id]', params: { id: target.id, clubId: target.clubId } }
        : '/(tabs)/schedule'
    case 'EVENT_SHARED':
      return '/(tabs)/schedule'
    case 'EVENT':
      return target.id && target.clubId
        ? { pathname: '/events/[id]', params: { id: target.id, clubId: target.clubId } }
        : '/(tabs)/schedule'
    case 'TASK':
      return target.id && target.clubId
        ? { pathname: '/tasks/[id]', params: { id: target.id, clubId: target.clubId } }
        : '/(tabs)/tasks'
    case 'DUES':
    case 'FINANCE':
      return '/personal-hub?section=dues'
    case 'CONTRIBUTION':
      return '/personal-hub?section=contribution'
    case 'MEMBERS':
    case 'CLUB':
      return '/membership'
    case 'DIRECTORY':
      return '/join-club'
    case 'INVITATION':
      return target.id ? `/join-club?token=${encodeURIComponent(target.id)}` : '/join-club'
    default:
      return '/(tabs)'
  }
}

export function configureForegroundNotifications(): void {
  if (Platform.OS === 'web') return
  Notifications.setNotificationHandler({
    handleNotification: async () => ({
      shouldPlaySound: true,
      shouldSetBadge: true,
      shouldShowBanner: true,
      shouldShowList: true,
    }),
  })
}

export interface PushRegistrationState {
  granted: boolean
  /** Người dùng chưa cho quyền thông báo, mở Cài đặt Android mới bật được. */
  permissionDenied: boolean
  note: string
}

/**
 * FR-NOT-04 (IF-04): xin quyền thông báo trên Android 13+, tạo kênh FCM và đăng ký token thiết bị với máy chủ.
 * Expo Go không cấp được mã thiết bị thật nên không đăng ký với máy chủ, chỉ bản APK mới đăng ký.
 */
const ANDROID_CHANNEL_ID = 'clubee-alerts'

async function ensureAndroidChannel(): Promise<void> {
  if (Platform.OS !== 'android') return
  await Notifications.setNotificationChannelAsync(ANDROID_CHANNEL_ID, {
    name: 'Thông báo Clubee',
    importance: Notifications.AndroidImportance.MAX,
    vibrationPattern: [0, 200, 120, 200],
    lightColor: '#0b5fbf',
    enableVibrate: true,
    showBadge: true,
    lockscreenVisibility: Notifications.AndroidNotificationVisibility.PUBLIC,
  })
}

export async function registerAndroidPushToken(): Promise<PushRegistrationState> {
  const off = (note: string, permissionDenied = false): PushRegistrationState => ({ granted: false, permissionDenied, note })
  if (Platform.OS === 'web') return off('Thông báo đẩy chỉ hoạt động trên ứng dụng Android.')

  try {
    await ensureAndroidChannel()

    const existing = await Notifications.getPermissionsAsync()
    const status = existing.status === 'granted' ? existing.status : (await Notifications.requestPermissionsAsync()).status
    if (status !== 'granted') {
      return off('Chưa cấp quyền thông báo. Mở Cài đặt Android → Ứng dụng → Expo Go / Clubee → Thông báo để bật.', true)
    }

    if (Constants.appOwnership === 'expo' || !Device.isDevice) {
      return USE_MOCK
        ? { granted: true, permissionDenied: false, note: 'Đang thử thông báo ngay trên máy.' }
        : off('Expo Go và máy ảo không nhận được thông báo đẩy từ máy chủ, cần cài bản APK. Thông báo vẫn có đủ trong Hộp thông báo.')
    }
  } catch {
    return off('Không bật được thông báo trên máy này. Hãy thử mở lại ứng dụng.')
  }

  let token: string
  try {
    const devicePush = await Notifications.getDevicePushTokenAsync()
    token = typeof devicePush.data === 'string' ? devicePush.data : JSON.stringify(devicePush.data)
  } catch {
    return off('Bản cài này chưa cấu hình Firebase nên chưa nhận được thông báo đẩy.')
  }
  try {
    await notificationRepository.registerDeviceToken({ token, platform: 'ANDROID' })
    return { granted: true, permissionDenied: false, note: 'Đã đăng ký thiết bị nhận thông báo đẩy.' }
  } catch (error) {
    return off(`Chưa đăng ký được thiết bị với máy chủ. ${getErrorMessage(error)}`)
  }
}

export type DemoPushResult = { ok: true } | { ok: false; message: string }

/** Gửi thử 1 thông báo đẩy cục bộ kèm payload deep link (FR-NOT-04) trên kênh MAX priority. */
export async function triggerDemoPushNotification(payload: {
  title: string
  body: string
  category: NotificationCategory
  target: NotificationTarget
}): Promise<DemoPushResult> {
  if (Platform.OS === 'web') {
    return { ok: false, message: 'Thông báo đẩy chỉ hoạt động trên điện thoại Android.' }
  }
  try {
    await ensureAndroidChannel()
    const current = await Notifications.getPermissionsAsync()
    let granted = current.status === 'granted'
    if (!granted) {
      const asked = await Notifications.requestPermissionsAsync()
      granted = asked.status === 'granted'
    }
    if (!granted) {
      return {
        ok: false,
        message: 'Điện thoại đang tắt quyền Thông báo cho Expo Go. Hãy vào Cài đặt → Ứng dụng → Expo Go → Thông báo và bật lên.',
      }
    }
    await Notifications.scheduleNotificationAsync({
      content: {
        title: payload.title,
        body: payload.body,
        data: { target: payload.target, category: payload.category },
        sound: 'default',
        priority: Notifications.AndroidNotificationPriority.MAX,
      },
      trigger: Platform.OS === 'android' ? { channelId: ANDROID_CHANNEL_ID } : null,
    })
    return { ok: true }
  } catch {
    return { ok: false, message: 'Không gửi được thông báo thử nghiệm. Hãy kiểm tra quyền Thông báo của Expo Go.' }
  }
}
