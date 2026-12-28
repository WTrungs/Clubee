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
  - **Điện thoại thật:** `<IP_LAN_CUA_MAY_CHU>` là IP Wi-Fi của máy chạy server (Windows: gõ `ipconfig`, xem dòng IPv4), hai máy cùng mạng và tường lửa cho phép cổng 8080. **Máy ảo Android** dùng `10.0.2.2`.
  - **Wi-Fi trường chặn kết nối giữa các máy:** cắm cáp USB, bật gỡ lỗi USB, chạy `adb reverse tcp:8080 tcp:8080` rồi dùng `http://localhost:8080/api/v1`.
  - `--tunnel` chỉ mở đường cho gói giao diện, không mở cổng 8080: điện thoại vẫn phải vào được máy chủ qua mạng.
  - Sửa `.env` xong phải chạy lại bằng `npx expo start --clear`.
  - **Liên kết trong email** (xác thực, đặt lại mật khẩu, lời mời) mở ra bản web. Trên app: sao chép liên kết rồi dán vào ô tương ứng.
  - **Đơn ứng tuyển:** server chưa có API `/me/applications`, app coi lỗi 404 là chưa có đơn. **Thông báo đẩy:** Expo Go không nhận được; server mới lưu mã thiết bị của bản APK chứ chưa gửi.

  `src/api/cookieStore.ts` tự giữ cookie phiên và `XSRF-TOKEN` của server trong `expo-secure-store` rồi gắn vào từng yêu cầu, nên tắt mở lại app không mất đăng nhập (phiên hết hạn sau 7 ngày). Gặp lỗi CSRF thì app xin mã mới và gửi lại một lần.

## 2. Lệnh kiểm tra

| Lệnh | Tác dụng |
|---|---|
| `npm run start` | Khởi chạy Expo Dev Server |
| `npm run typecheck` | Kiểm tra TypeScript strict (`tsc --noEmit`) |
| `npm test` | Chạy mọi kiểm thử trong `tests/` (Node test runner, không thêm thư viện) |
| `npm run test:member` | Kiểm thử nghiệp vụ và tích hợp mock của phần Người 2 (Node test runner, không thêm thư viện) |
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
- **Foundation:** Expo Router, NativeWind v4, Light/Dark Theme copy bảng màu từ `web/src/shared/styles/theme.css`, font `Be Vietnam Pro`, bộ UI Kit tương thích màn hình nhỏ 360dp → tablet (`ScreenContainer`, `ClubBannerHeader`, `Button`, `Card`, `Badge`, `Input`, `BottomSheet`, `ConfirmDialog`, `ReasonDialog`, `SearchInput`, `FilterChip`, `SegmentedTabs`, `FilterBar`, `FilterSheet`, `FilterGroup`, `LoadMoreFooter`, `FilePickerButton` ≤ 15 MB, `Toast`).
- **P0:** `FR-ACC-01` Đăng ký, `FR-ACC-02` Đăng nhập/xuất, `FR-ACC-03` Quên MK, `FR-ACC-05` Hồ sơ + avatar, `FR-ACC-06` Chọn CLB làm việc, `FR-MEM-02` Xin gia nhập CLB / mã mời (`DEMO-INVITE-PHOTO`), `FR-ATT-06` Quét QR điểm danh bằng camera (`NFR-USA-02` ≤ 2 thao tác), `FR-NOT-03` Hộp thông báo.
- **P1:** `FR-ACC-04` Đổi MK, `FR-MEM-07` Tạm nghỉ / Xin rời + tồn đọng `BR-MEM-03`, `FR-REC-08` Nhận kết quả tuyển (thử bằng tài khoản `Lê Thu Hà`), `FR-NOT-04` Push Notification & Deep Link Android.
- **P2:** `FR-ACC-07` Tùy chọn thông báo 10 loại.

### Hướng dẫn và phạm vi Người 2
> **Lưu ý cho Người 2 & AI Agent:** Đọc đầy đủ tài liệu chi tiết tại [`HANDOFF_PERSON2.md`](./HANDOFF_PERSON2.md) (có đủ bảng 13 FR kèm file tham chiếu bên `web/`, quy tắc tránh conflict và 7 lỗi NativeWind/Android cần tránh).

1. Pull nhánh nền tảng về máy, chạy `cd mobile && npm install && npx expo start`.
2. Tách nhánh riêng (ví dụ `mobile/p0-schedule-tasks`).
3. Code phần thành viên nằm trong các thư mục độc lập ở `src/features/` (`schedule/`, `event/`, `task/`, `finance/`, `contribution/`, `report/`). Mock riêng tại `src/api/mocks/memberFeaturesMock.ts`, được nối vào cuối `mockRouter.ts`. Ba route chính dùng lại màn hình feature:
   - `app/(tabs)/schedule.tsx` (`FR-EVT-11`, `FR-ATT-09`, `FR-ATT-03`, `FR-ATT-04`, `FR-EVT-13`, `FR-ATT-10`)
   - `app/(tabs)/tasks.tsx` (`FR-TASK-02`, `FR-TASK-03`, `FR-RPT-01`, `FR-TASK-07`)
   - `app/personal-hub.tsx` (`FR-FIN-13`, `FR-KPI-04`, `FR-RPT-02`)
4. **Dùng lại UI Kit có sẵn** trong `src/shared/ui/` (`ScreenContainer`, `ClubBannerHeader`, `Card`, `Badge`, `Button`, `SearchInput`, `FilterChip`, `SegmentedTabs`, `LoadMoreFooter`, `BottomSheet`, `ReasonDialog`, `ConfirmDialog`, `FilePickerButton`) và `useSession()` để lấy `activeClubId` — đảm bảo 100% tương thích mọi cỡ màn hình Android và Dark Mode.

## 4. Phần thành viên Người 2 đã triển khai

- **Lịch, sinh hoạt, sự kiện:** danh sách/lịch tháng theo CLB; tìm không dấu, lọc loại hoạt động, phân trang; đăng ký nhận chỗ/danh sách chờ; hủy trong hạn; xác nhận lại khi dời lịch; gửi/rút đơn xin vắng. Chi tiết dùng chung một màn hình cho sinh hoạt và sự kiện.
- **Công việc:** tổng hợp từ mọi CLB/BTC, lọc nhiều trạng thái và mức ưu tiên, CLB/sự kiện/hạn; cập nhật Đang làm và nộp kết quả với ghi chú/tệp; bình luận kèm tệp và ẩn bình luận. Chỉ người chính nộp; mọi thao tác theo `allowedActions` và `version` API trả về.
- **Cá nhân:** khoản đóng quỹ, miễn giảm và lịch sử nộp; tổng điểm và nguồn cộng/trừ; báo cáo chuyên cần/công việc/quỹ/điểm theo tháng, học kỳ, nhiệm kỳ hoặc khoảng ngày; lịch sử cá nhân của CLB đã rời. Bộ chọn kỳ và các khối thống kê được dùng lại giữa các màn hình.
- API chưa hỗ trợ tìm kiếm lịch sử/điểm ở máy chủ: client đọc tiếp các trang trong kỳ bằng `collectPageContent` rồi mới tìm/lọc/phân trang, tránh tìm kiếm chỉ trên trang hiện tại.

### Các quyết định hợp đồng API

- Trạng thái công việc dùng tên của web/OpenAPI: `ASSIGNED → IN_PROGRESS → PENDING_REVIEW → DONE`; `TODO`/`SUBMITTED` trong handoff chỉ là tên mô tả cũ.
- Mobile đọc vòng đời sự kiện từ API, hỗ trợ cả nhãn `SETTLED` khi backend triển khai bước Đã quyết toán của SRS; không thay vòng đời quản trị web.
- `GET /me/contributions?clubId=...&period=...&key=...` dùng hợp đồng OpenAPI `ContributionSummary`. Kỳ `CUSTOM` dùng `from` và `to`. API trả tổng điểm, tổng theo nguồn và bản ghi trong kỳ cho thành viên đang có tư cách.
- Các kiểm thử hiện tại chạy trên mock trong bộ nhớ, không chứng minh khả năng chịu tải/transaction, phân quyền hoặc lưu trữ thật của backend. Tải lại app sẽ đặt lại dữ liệu demo.

### Thử nhanh bằng tài khoản Lê Thu Hà

1. Tab **Lịch**: buổi Sinh hoạt Tuần 12 và Đêm nhạc Mùa Thu đang diễn ra, cùng ID với demo quét QR nền tảng. Các hoạt động khác nằm ở những ngày sau; bấm mũi tên sang tháng tiếp theo nếu cần.
2. **Workshop Acoustic cuối tuần** đã đủ 2 chỗ: đăng ký sẽ vào danh sách chờ. **Ngày hội Guitar mở rộng** còn chỗ. **Giao lưu các CLB âm nhạc** cần xác nhận lại; **Mini show tối nay** có đăng ký đã qua hạn hủy.
3. Buổi **Workshop luyện nhịp & hòa âm** có giới hạn chỗ. Buổi **Tập dượt Đêm nhạc Mùa Thu** cho thử gửi/rút đơn xin phép vắng trước giờ bắt đầu.
4. Tab **Việc**: tìm `thiet ke poster dem`, mở việc làm chính để nộp kết quả. Những thẻ **Bạn phối hợp** không có nút nộp nhưng bình luận được. Dữ liệu đủ nhiều để thử phân trang.
5. **Cá nhân → Báo cáo cá nhân**: mở **Bộ lọc**, chọn CLB Nhiếp ảnh & Media (Đã rời), tháng 8/2026, rồi mở **Lịch sử tham gia**. Không cho vào nội dung nội bộ của CLB đã rời.

6. **Cá nhân → Hồ sơ cá nhân → Đổi email**: gửi yêu cầu rồi bấm **Mô phỏng bấm link xác thực email** để email mới có hiệu lực. Nút này chỉ có ở mock.

### Kiểm tra trước PR

Chạy trong `mobile/`: `npm run typecheck`, `npm test`, `npm run export:android`.

Đã kiểm tra bản web preview ở 360 px cho đăng ký danh sách chờ, tìm không dấu, nộp việc, báo cáo, điểm, lịch sử CLB đã rời và giao diện sáng/tối. Vẫn cần kiểm tra trên **Android thật**: bàn phím không che nút của form xin vắng/nộp việc/bình luận; chọn tệp đúng/sai định dạng và giới hạn 15 MB; đổi CLB/đổi tài khoản; camera QR và push của nền tảng. Chưa tạo PR hoặc xác nhận nghiệm thu trên thiết bị thật.

## 5. Nguồn ảnh

| Tệp | Tác giả | Ảnh gốc |
|---|---|---|
| `assets/loginBanner/musicNight.webp` | ActionVance | https://unsplash.com/photos/eXVd7gDPO9A |
| `assets/loginBanner/campfire.webp` | Marcus Woodbridge | https://unsplash.com/photos/xOmGOa6n6c8 |
| `assets/loginBanner/beachCleanup.webp` | OCG Saving The Ocean | https://unsplash.com/photos/bWAArZ5M4Ag |
| `assets/loginBanner/footballHuddle.webp` | Maximilian Müller | https://unsplash.com/photos/TdjvE-SnB34 |

Logo trong `assets/` và `src/shared/ui/LogoMark.tsx` lấy từ logo của bản web.
