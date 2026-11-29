import { Platform } from 'react-native'

/**
 * Mặc định chạy chế độ mock in-memory khi dev để 2 người code UI mà chưa cần backend.
 * Để nối Spring Boot thật, đặt `EXPO_PUBLIC_USE_MOCK=false` và `EXPO_PUBLIC_API_URL=http://<IP_LAN>:8080/api/v1` trong `mobile/.env`.
 */
export const USE_MOCK = process.env.EXPO_PUBLIC_USE_MOCK !== 'false'

const DEFAULT_HOST = Platform.OS === 'android' ? 'http://10.0.2.2:8080' : 'http://localhost:8080'

export const API_BASE_URL = (process.env.EXPO_PUBLIC_API_URL ?? `${DEFAULT_HOST}/api/v1`).replace(/\/+$/, '')
