# Clubee Mobile (Android · React Native + Expo)

Ứng dụng Android của hệ thống quản lý CLB, đội, nhóm **Clubee** (SE100 — Nhóm 18), xây dựng đồng bộ với bản Web (`../web/`) theo **Báo cáo tiến độ lần I** (IF-02: React Native, Android 10+).

## 1. Chạy nhanh trên VS Code + điện thoại Android

Yêu cầu: **Node.js 24+** và ứng dụng **Expo Go** trên điện thoại Android (hoặc Android Emulator).

```bash
cd mobile
npm install
npx expo start
```

Quét mã QR trên terminal bằng **Expo Go** (Android):
- **Đảm bảo điện thoại bật Wi-Fi cùng mạng với laptop** (không dùng 4G khi chạy mặc định).
- Nếu điện thoại dùng **4G** hoặc Wi-Fi trường chặn kết nối LAN giữa các máy, chạy bằng chế độ tunnel:
  ```bash
  npx expo start --tunnel
  ```
- Ngoài ra có thể nhấn phím `w` trên terminal để xem nhanh giao diện trên trình duyệt (`http://localhost:8081`).

- **Chế độ mặc định (`EXPO_PUBLIC_USE_MOCK=true`):** chạy bằng **In-memory Mock Adapter**, chưa cần backend. Trang Đăng nhập có sẵn 4 tài khoản demo (Chủ nhiệm, Thủ quỹ, Trưởng BTC, Thành viên — mật khẩu bất kỳ từ 8 ký tự).
- **Nối Backend Spring Boot thật:** tạo tệp `.env` từ `.env.example`:
  ```env
  EXPO_PUBLIC_USE_MOCK=false
  EXPO_PUBLIC_API_URL=http://<IP_LAN_CUA_MAY_CHU>:8080/api/v1
  ```
  `src/api/httpClient.ts` đã hỗ trợ sẵn **Cookie chứa JWT + `XSRF-TOKEN`** lưu bền trong `expo-secure-store` (không mất đăng nhập khi tắt mở lại app).

## 2. Lệnh kiểm tra

| Lệnh | Tác dụng |
|---|---|
| `npm run start` | Khởi chạy Expo Dev Server |
| `npm run typecheck` | Kiểm tra TypeScript strict (`tsc --noEmit`) |
| `npm run export:android` | Đóng gói thử bundle Android (kiểm tra Babel + NativeWind + Expo Router) |

## 3. Cấu trúc & Phân công 2 người (tối thiểu conflict)

```text
mobile/
├── app/                         # Expo Router (file-based + deep link FCM)
│   ├── (auth)/                  # [Người 1] login, register, forgot-password
│   ├── (tabs)/
│   │   ├── index.tsx            # [Người 1] Trang chủ CLB + nút Quét QR nhanh
│   │   ├── schedule.tsx         # [Người 2] Lịch hoạt động, buổi SH, sự kiện
│   │   ├── scan-tab.tsx         # [Người 1] Nút Quét QR ở giữa Tab Bar
│   │   ├── tasks.tsx            # [Người 2] Công việc của tôi
│   │   └── profile.tsx          # [Người 1] Cá nhân & cài đặt
│   ├── scan.tsx                 # [Người 1] FR-ATT-06 Quét QR (≤ 2 thao tác)
│   ├── notifications.tsx        # [Người 1] FR-NOT-03 Hộp thông báo + thử Push
│   ├── notification-settings.tsx# [Người 1] FR-ACC-07 & FR-NOT-04 Tùy chọn & FCM
│   ├── profile-edit.tsx         # [Người 1] FR-ACC-05 Hồ sơ + ảnh đại diện
│   ├── change-password.tsx      # [Người 1] FR-ACC-04 Đổi mật khẩu
│   ├── join-club.tsx            # [Người 1] FR-MEM-02 Danh bạ CLB & mã mời
│   ├── membership.tsx           # [Người 1] FR-MEM-07 Tạm nghỉ / Xin rời (BR-MEM-03)
│   ├── applications.tsx         # [Người 1] FR-REC-08 Nhận kết quả tuyển
│   └── personal-hub.tsx         # [Người 2] FR-FIN-13, FR-KPI-04, FR-RPT-02
└── src/
    ├── api/                     # httpClient, cookieStore, apiError, pagination, mocks/
    ├── shared/                  # ThemeProvider (Light/Dark + Be Vietnam Pro), format/, lib/, ui/
    └── features/                # Mỗi người làm trong thư mục riêng
```

### Đã hoàn thiện (Người 1 — Nền tảng + 13 FR)
- **Foundation:** Expo Router, NativeWind v4, Light/Dark Theme copy bảng màu từ `web/src/shared/styles/theme.css`, font `Be Vietnam Pro`, bộ UI Kit tương thích màn hình nhỏ 360dp → tablet (`ScreenContainer`, `ClubBannerHeader`, `Button`, `Card`, `Badge`, `Input`, `BottomSheet`, `ConfirmDialog`, `ReasonDialog`, `SearchInput`, `FilterChip`, `SegmentedTabs`, `LoadMoreFooter`, `FilePickerButton` ≤ 15 MB, `Toast`).
- **P0:** `FR-ACC-01` Đăng ký, `FR-ACC-02` Đăng nhập/xuất, `FR-ACC-03` Quên MK, `FR-ACC-05` Hồ sơ + avatar, `FR-ACC-06` Chọn CLB làm việc, `FR-MEM-02` Xin gia nhập CLB / mã mời (`DEMO-INVITE-PHOTO`), `FR-ATT-06` Quét QR điểm danh bằng camera (`NFR-USA-02` ≤ 2 thao tác), `FR-NOT-03` Hộp thông báo.
- **P1:** `FR-ACC-04` Đổi MK, `FR-MEM-07` Tạm nghỉ / Xin rời + tồn đọng `BR-MEM-03`, `FR-REC-08` Nhận kết quả tuyển (thử bằng tài khoản `Lê Thu Hà`), `FR-NOT-04` Push Notification & Deep Link Android.
- **P2:** `FR-ACC-07` Tùy chọn thông báo 10 loại.

### Hướng dẫn bắt đầu nhanh cho Người 2 (13 FR còn lại)
> **Lưu ý cho Người 2 & AI Agent:** Đọc đầy đủ tài liệu chi tiết tại [`HANDOFF_PERSON2.md`](./HANDOFF_PERSON2.md) (có đủ bảng 13 FR kèm file tham chiếu bên `web/`, quy tắc tránh conflict và 7 lỗi NativeWind/Android cần tránh).

1. Pull nhánh nền tảng về máy, chạy `cd mobile && npm install && npx expo start`.
2. Tách nhánh riêng (ví dụ `mobile/p0-schedule-tasks`).
3. Chỉ cần thêm code vào các thư mục độc lập trong `src/features/` (`schedule/`, `event/`, `task/`, `finance/`, `contribution/`, `report/`), thêm route mock tương ứng vào `src/api/mocks/` (tách file handler riêng rồi import vào `mockRouter.ts`), và thay nội dung placeholder ở 3 màn hình:
   - `app/(tabs)/schedule.tsx` (`FR-EVT-11`, `FR-ATT-09`, `FR-ATT-03`, `FR-ATT-04`, `FR-EVT-13`, `FR-ATT-10`)
   - `app/(tabs)/tasks.tsx` (`FR-TASK-02`, `FR-TASK-03`, `FR-RPT-01`, `FR-TASK-07`)
   - `app/personal-hub.tsx` (`FR-FIN-13`, `FR-KPI-04`, `FR-RPT-02`)
4. **Dùng lại UI Kit có sẵn** trong `src/shared/ui/` (`ScreenContainer`, `ClubBannerHeader`, `Card`, `Badge`, `Button`, `SearchInput`, `FilterChip`, `SegmentedTabs`, `LoadMoreFooter`, `BottomSheet`, `ReasonDialog`, `ConfirmDialog`, `FilePickerButton`) và `useSession()` để lấy `activeClubId` — đảm bảo 100% tương thích mọi cỡ màn hình Android và Dark Mode.
