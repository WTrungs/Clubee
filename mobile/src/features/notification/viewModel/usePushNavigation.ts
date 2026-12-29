import * as Notifications from 'expo-notifications'
import { useRouter } from 'expo-router'
import { useEffect, useRef, useState } from 'react'
import { Platform } from 'react-native'
import { useSession } from '@/features/club/viewModel/ClubContext'
import { useToast } from '@/shared/ui/ToastProvider'
import type { NotificationTarget } from '../model/notificationTypes'
import { checkFreshNotificationAccess } from './pushService'
import { createPushResponseGate } from './responseGate'

/** FR-NOT-04 & BR-SEC-02: bấm thông báo đẩy thì kiểm tra quyền rồi mở màn hình đích, mỗi lượt bấm đúng một lần. */
export function usePushNavigation(): void {
  const { user, selectClub, selectStaffEvent, refreshSession } = useSession()
  const router = useRouter()
  const toast = useToast()
  const [passGate] = useState(createPushResponseGate)

  // Đọc người dùng qua ref để kiểm quyền theo dữ liệu mới nhất mà không phải đăng ký lại listener.
  const userRef = useRef(user)
  useEffect(() => {
    userRef.current = user
  }, [user])
  const userId = user?.id

  useEffect(() => {
    if (!userId || Platform.OS === 'web') return
    let active = true

    const openTarget = async (response: Notifications.NotificationResponse | null) => {
      if (!active || !response || !passGate(response)) return
      // Xóa lượt bấm đã xử lý, nếu không lần mở app hoặc đăng nhập sau sẽ nhảy lại màn hình cũ.
      try {
        Notifications.clearLastNotificationResponse()
      } catch {
        // Máy không hỗ trợ xóa thì vẫn mở màn hình đích.
      }
      const data = response.notification.request.content.data as { target?: NotificationTarget } | undefined
      const access = await checkFreshNotificationAccess(data?.target ?? null, userRef.current, refreshSession)
      if (!active) return
      if (!access.allowed) {
        toast.error(access.reason)
        return
      }
      if (access.switchClubId) selectClub(access.switchClubId)
      else if (access.switchStaffEventId) selectStaffEvent(access.switchStaffEventId)
      router.push(access.route)
    }

    void Notifications.getLastNotificationResponseAsync().then(openTarget).catch(() => {})
    const sub = Notifications.addNotificationResponseReceivedListener((response) => void openTarget(response))
    return () => {
      active = false
      sub.remove()
    }
  }, [userId, passGate, router, selectClub, selectStaffEvent, refreshSession, toast])
}
