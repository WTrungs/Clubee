import Constants from 'expo-constants'
import * as Device from 'expo-device'
import * as Notifications from 'expo-notifications'
import type { Href } from 'expo-router'
import { Platform } from 'react-native'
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
  if (membership) {
    return { allowed: true, route, switchClubId: membership.clubId }
  }

  const staffEvent = user.staffEvents.find((e) => e.clubId === target.clubId)
  if (staffEvent) {
    return { allowed: true, route, switchStaffEventId: staffEvent.eventId }
  }

  return {
    allowed: false,
    reason: 'Bạn không còn quyền truy cập nội dung thuộc CLB này (BR-SEC-02).',
  }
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
  token: string | null
  note: string
}

/**
 * FR-NOT-04 (IF-04): xin quyền thông báo trên Android 13+, tạo kênh FCM và đăng ký token thiết bị với máy chủ.
 * Chạy an toàn cả trên Expo Go (mock), Web preview lẫn bản APK dev client (FCM thật).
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
  if (Platform.OS === 'web') {
    return { granted: false, token: null, note: 'Push FCM chỉ hoạt động trên ứng dụng Android (IF-04).' }
  }

  try {
    await ensureAndroidChannel()

    const existing = await Notifications.getPermissionsAsync()
    let finalStatus = existing.status
    if (finalStatus !== 'granted') {
      const asked = await Notifications.requestPermissionsAsync()
      finalStatus = asked.status
    }
    if (finalStatus !== 'granted') {
      return {
        granted: false,
        token: null,
        note: 'Chưa cấp quyền thông báo cho Expo Go / Clubee. Mở Cài đặt Android → Ứng dụng → Expo Go → Thông báo để bật.',
      }
    }

    const isExpoGo = Constants.appOwnership === 'expo'
    if (!Device.isDevice || isExpoGo) {
      const fallback = isExpoGo ? 'expo-go-local-demo-token' : 'android-emulator-fcm-demo-token'
      await notificationRepository.registerDeviceToken({ token: fallback, platform: 'ANDROID' }).catch(() => {})
      return {
        granted: true,
        token: fallback,
        note: isExpoGo
          ? 'Đang chạy trên Expo Go: hỗ trợ thử thông báo đẩy cục bộ; bản APK có google-services.json sẽ nhận FCM thật.'
          : 'Đang chạy trên máy ảo: đã bật kênh thông báo cục bộ và đăng ký mã demo.',
      }
    }

    const devicePush = await Notifications.getDevicePushTokenAsync()
    const token = typeof devicePush.data === 'string' ? devicePush.data : JSON.stringify(devicePush.data)
    await notificationRepository.registerDeviceToken({ token, platform: 'ANDROID' }).catch(() => {})
    return {
      granted: true,
      token,
      note: 'Đã đăng ký mã thiết bị FCM để nhận thông báo đẩy.',
    }
  } catch {
    const fallback = 'android-local-demo-token'
    await notificationRepository.registerDeviceToken({ token: fallback, platform: 'ANDROID' }).catch(() => {})
    return {
      granted: true,
      token: fallback,
      note: 'Chưa gắn google-services.json: vẫn dùng được thông báo cục bộ; bản APK cấu hình Firebase sẽ nhận FCM thật.',
    }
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
