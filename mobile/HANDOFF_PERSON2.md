# Hướng dẫn triển khai Mobile Android — Phần việc Người 2 (13 FR còn lại)

> **Dành cho Người 2 và AI Coding Agent của Người 2.**
> Đọc kỹ toàn bộ tài liệu này trước khi viết code để đảm bảo đồng bộ 100% với phần nền tảng của Người 1, **không dính lỗi NativeWind/Android đã từng gặp**, và **không gây merge conflict**.

---

## 1. Bối cảnh & Cách bắt đầu

- **Thư mục làm việc:** `mobile/` (Expo SDK 58 · React Native · Expo Router · NativeWind v4 · TypeScript strict · TanStack Query · React Hook Form + Zod).
- **Mục tiêu nền tảng:** Android 10+ (API 29+), giao diện phẳng đồng bộ bản Web (`../web/`), hỗ trợ đầy đủ **Light Mode + Dark Mode**, màn hình nhỏ `360dp` → tablet, và chạy mượt ở chế độ **Mock** (`EXPO_PUBLIC_USE_MOCK=true`) lẫn **Backend Spring Boot thật** (`EXPO_PUBLIC_USE_MOCK=false`).
- **Tách nhánh từ `origin/mobile/foundation`:**
  ```bash
  git fetch origin
  git checkout -b mobile/member-features origin/mobile/foundation
  cd mobile
  npm install
  npx expo start
  ```
  *(Nếu điện thoại Android dùng 4G hoặc Wi-Fi trường chặn LAN, chạy `npx expo start --tunnel`.)*

---

## 2. Phạm vi chính xác: 13 FR của Người 2 (theo thứ tự ưu tiên)

Chỉ làm **phía thành viên trên Android (`W+A`)**, **KHÔNG** port các màn hình quản trị Ban chủ nhiệm chỉ có trên Web (`W` — như tạo sự kiện, duyệt chi, quản lý quỹ CLB, tạo đợt tuyển, giao việc cho người khác…).

### Mức P0 — Làm trước (cốt lõi, không được cắt)
| FR | Tên chức năng | Màn hình đích | File tham chiếu bên `../web/src/features/` |
|---|---|---|---|
| **FR-EVT-11** | Đăng ký tham dự sự kiện (nhận chỗ ngay hoặc vào danh sách chờ khi đủ chỉ tiêu; kiểm tra xung đột/hạn ĐK) | `app/(tabs)/schedule.tsx` (+ chi tiết sự kiện) | `event/model/eventTypes.ts`, `event/model/eventRepository.ts`, `event/view/EventListPage.tsx`, `EventDetailPage.tsx`, `event/viewModel/registrationRules.test.ts` |
| **FR-TASK-02** | Công việc của tôi (tổng hợp việc across CLB / ban / sự kiện; lọc theo trạng thái, hạn, mức ưu tiên, CLB; phân biệt người làm chính vs người phối hợp) | `app/(tabs)/tasks.tsx` | `task/model/taskTypes.ts`, `task/model/taskRepository.ts`, `task/view/MyTasksPage.tsx`, `TaskFiltersBar.tsx`, `task/viewModel/taskDisplay.ts` |
| **FR-TASK-03** | Cập nhật tiến độ & nộp kết quả công việc (chuyển `TODO` → `IN_PROGRESS` → nộp kết quả `SUBMITTED` kèm ghi chú & tệp đính kèm `≤ 15 MB`; **người phối hợp chỉ xem**, không có nút nộp; giữ `version` chống `409 VERSION_CONFLICT`) | `app/(tabs)/tasks.tsx` (hoặc sheet/route chi tiết việc) | `task/view/TaskDetailSheet.tsx`, `TaskActionDialogs.tsx`, `task/viewModel/useTaskTransition.ts` |
| **FR-RPT-01** | Tìm kiếm không dấu, lọc đa tiêu chí, phân trang / tải thêm nhất quán trên các danh sách | Áp dụng chung cho Lịch, Công việc, Quỹ, Lịch sử | Dùng sẵn `SearchInput`, `FilterChip`, `LoadMoreFooter` (`src/shared/ui/ListControls.tsx`) + `matchesKeyword` (`src/shared/lib/searchText.ts`) |

### Mức P1 — Hoàn thiện luồng nghiệp vụ
| FR | Tên chức năng | Màn hình đích | File tham chiếu bên `../web/src/features/` |
|---|---|---|---|
| **FR-ATT-09** | Lịch hoạt động dạng **Danh sách** và **Lịch tháng** (hiển thị cả buổi sinh hoạt & sự kiện theo CLB đang chọn, bấm vào ngày/mục để xem chi tiết) | `app/(tabs)/schedule.tsx` (dùng `SegmentedTabs`) | `calendar/model/calendarTypes.ts`, `calendar/model/calendarRepository.ts`, `calendar/view/CalendarPage.tsx`, `calendar/viewModel/calendarDisplay.ts` |
| **FR-ATT-03** | Đăng ký & hủy đăng ký buổi sinh hoạt giới hạn chỗ (hỗ trợ danh sách chờ / waitlist) | Chi tiết buổi sinh hoạt từ `schedule.tsx` | `attendance/model/sessionTypes.ts`, `sessionRepository.ts`, `attendance/view/SessionDetailPage.tsx`, `SessionSeatPanel.tsx` |
| **FR-ATT-04** | Gửi đơn xin phép vắng buổi sinh hoạt trước giờ bắt đầu (bắt buộc nhập lý do `REASON_MIN`–`REASON_MAX` ký tự, xem trạng thái Chờ duyệt / Đã duyệt / Từ chối) | Chi tiết buổi sinh hoạt từ `schedule.tsx` (dùng `ReasonDialog`) | `attendance/view/MyAbsenceCard.tsx`, `attendance/viewModel/useAbsenceViewModel.ts`, `absenceRules.test.ts` |
| **FR-EVT-13** | Hủy đăng ký sự kiện (chặn nếu sát giờ theo quy tắc `< 24h`) & **xác nhận lại tham dự** khi sự kiện bị dời lịch | Chi tiết sự kiện từ `schedule.tsx` | `event/viewModel/rescheduleRules.test.ts`, `event/viewModel/registrationRules.test.ts` |
| **FR-ATT-10** | Lịch sử tham gia & tỷ lệ chuyên cần của tôi (gồm cả các CLB đã rời; tính `rate = (Có mặt + Đi muộn) / (tổng − Vắng có phép)`, hiện dấu sửa nếu bị chỉnh sau khi chốt) | Tab phụ trong `schedule.tsx` hoặc mục trong `personal-hub.tsx` | `report/model/myReportTypes.ts`, `report/model/myReportRepository.ts`, `report/view/MyActivityPage.tsx` |
| **FR-RPT-02** | Báo cáo cá nhân theo kỳ (chọn khoảng thời gian / tháng / học kỳ / nhiệm kỳ; tổng hợp chuyên cần, công việc đúng hạn/trễ/quá hạn, các đợt đóng quỹ) | `app/personal-hub.tsx` (`section=report`) | `report/model/myReportTypes.ts`, `report/model/reportPeriodTypes.ts`, `report/view/MyActivityPage.tsx`, `ReportBlocks.tsx` |

### Mức P2 — Làm sau khi P0 & P1 chạy ổn định
| FR | Tên chức năng | Màn hình đích | File tham chiếu / Quy tắc |
|---|---|---|---|
| **FR-TASK-07** | Bình luận trong công việc (gửi nội dung + tệp đính kèm `≤ 15 MB`, ẩn bình luận của chính mình nếu được phép) | Chi tiết công việc | `task/view/TaskComments.tsx`, `task/viewModel/useTaskCommentsViewModel.ts` |
| **FR-FIN-13** | Khoản đóng quỹ của tôi (danh sách đợt đóng quỹ của CLB đang chọn: hạn nộp, số phải đóng, đã nộp, còn thiếu, trạng thái Miễn giảm / Đủ / Quá hạn; định dạng tiền VND) | `app/personal-hub.tsx` (`section=dues`) | `finance/model/duesTypes.ts`, `finance/view/MyDuesPanel.tsx`, `finance/viewModel/duesDisplay.ts`, `useMyDuesViewModel.ts` |
| **FR-KPI-04** | Điểm đóng góp cá nhân của tôi (xem tổng điểm trong kỳ/nhiệm kỳ & danh sách chi tiết từng nguồn cộng/trừ điểm: buổi sinh hoạt, sự kiện, công việc, điều chỉnh thủ công kèm lý do) | `app/personal-hub.tsx` (`section=contribution`) | *(Bên web phần này ở PR #11 chưa merge vào `dev`, hãy dựng model sạch theo đúng SRS: `GET /clubs/{clubId}/my-contributions?period=...` trả về tổng điểm, xếp loại nếu có, và bảng nguồn điểm phân trang)* |

---

## 3. Phân quyền file & Quy tắc tránh Merge Conflict

### Được phép tạo mới / chỉnh sửa (phần của Người 2)
- **Thay thế nội dung 3 màn placeholder sẵn có:**
  - `app/(tabs)/schedule.tsx`
  - `app/(tabs)/tasks.tsx`
  - `app/personal-hub.tsx` *(nhận query `?section=dues | contribution | report` từ `profile.tsx` & push deep link — nhớ gắn `SegmentedTabs` để chuyển nhanh giữa 3 mục này!)*
- **Được phép thêm màn chi tiết mới trong `app/`** (ví dụ `app/sessions/[id].tsx`, `app/events/[id].tsx`, `app/tasks/[id].tsx`) — nếu thêm, chỉ cần bổ sung dòng `<Stack.Screen name="..." options={{ title: '...' }} />` vào cuối danh sách `<Stack>` trong `app/_layout.tsx`.
- **Tạo code nghiệp vụ trong các thư mục riêng dưới `src/features/`:**
  - `src/features/schedule/`
  - `src/features/event/`
  - `src/features/task/`
  - `src/features/finance/`
  - `src/features/contribution/`
  - `src/features/report/`
- **Mock API tách file riêng để không đụng `mockDb.ts`:**
  - Tạo file riêng `src/api/mocks/memberFeaturesMock.ts` export hàm `dispatchMemberFeatureMock(method, path, query, body, currentUser): unknown | undefined` (trả `undefined` nếu không khớp route).
  - Dữ liệu mock gắn với các ID demo có sẵn trong `mockDb.ts`:
    - Users: `u-anh` (Chủ nhiệm), `u-mai` (Thủ quỹ), `u-bao` (Trưởng BTC), `u-ha` (Thành viên 2 CLB).
    - Clubs: `c-guitar` (CLB Guitar Sinh viên), `c-english` (CLB Tiếng Anh Giao tiếp), `c-volunteer` (Đội SVTN), `c-photo` (CLB Nhiếp ảnh & Media).
  - Trong `src/api/mocks/mockRouter.ts`, **chỉ thêm đúng 1 dòng `import` và gọi `dispatchMemberFeatureMock(...)` ngay trước dòng `problem(404, ...)` ở cuối file**.

### KHÔNG tự ý sửa (thuộc Người 1 / nền tảng chung)
- ❌ **KHÔNG** sửa bất kỳ file nào trong `../web/`.
- ❌ **KHÔNG** sửa các feature của Người 1: `src/features/account/`, `club/`, `member/`, `notification/`, `qrScan/`, `recruitment/` và các màn `app/(auth)/*`, `app/(tabs)/index.tsx`, `app/(tabs)/profile.tsx`, `app/scan.tsx`, `app/notifications.tsx`, `app/notification-settings.tsx`, `app/profile-edit.tsx`, `app/change-password.tsx`, `app/join-club.tsx`, `app/membership.tsx`, `app/applications.tsx`.
- ❌ **KHÔNG** sửa `src/api/httpClient.ts`, `cookieStore.ts`, `apiError.ts`, `src/api/mocks/mockDb.ts`, hoặc các file trong `src/shared/ui/` (nếu thực sự cần thêm prop nhỏ, phải đảm bảo backward-compatible 100%).

---

## 4. Kho component & tiện ích đã xây sẵn (BẮT BUỘC tái sử dụng)

Toàn bộ đã hỗ trợ Light/Dark Mode, `360dp` → tablet, font `Be Vietnam Pro` và xử lý bàn phím Android:

| Nhóm | Import path | Các export chính |
|---|---|---|
| **Khung màn hình & Header CLB** | `@/shared/ui/ScreenContainer`, `@/shared/ui/ClubBannerHeader` | `ScreenContainer` (`keyboard`, `refreshing`, `onRefresh`, `header`, `footer`), `ClubBannerHeader` *(luôn hiện tên CLB hiện hành theo `IF-01`)* |
| **Điều khiển cơ bản** | `@/shared/ui/Button`, `Card`, `Badge`, `Avatar` | `Button` (`primary`/`secondary`/`outline`/`ghost`/`destructive`), `Card` (có `onPress`), `Badge` (6 tone: `neutral`/`info`/`success`/`warning`/`danger`/`progress`), `Avatar` |
| **Form & Input** | `@/shared/ui/Input` | `FormField`, `Input`, `PasswordInput`, `FormAlert` |
| **Modal / Sheet / Dialog** | `@/shared/ui/BottomSheet`, `@/shared/ui/Dialogs` | `BottomSheet`, `ConfirmDialog`, `ReasonDialog` *(đã fix đẩy trọn nút xanh lên trên bàn phím Android)* |
| **Tìm kiếm, Lọc, Tab, Phân trang** | `@/shared/ui/ListControls` | `SearchInput`, `FilterChip`, `SegmentedTabs`, `LoadMoreFooter` |
| **Upload tệp ≤ 15 MB (`IF-05`)** | `@/shared/ui/FilePickerButton`, `@/shared/lib/validateUploadFile` | `FilePickerButton` (tự chặn sai định dạng `JPG/PNG/PDF/DOCX/XLSX/PPTX` và `> 15 MB`), `validateUploadFile`, `formatFileSize` |
| **Trạng thái & Toast** | `@/shared/ui/StateViews`, `@/shared/ui/ToastProvider` | `EmptyState`, `ErrorState`, `LoadingBlock`, `SectionHeader`, `useToast()` (`toast.success/error/info`) |
| **Theme & Phiên CLB** | `@/shared/theme/ThemeProvider`, `@/features/club/viewModel/ClubContext` | `useAppTheme()` (`colors`, `isDark`), `useSession()` (`user`, `activeClub`, `activeClubId`, `activeWorkspace`) |
| **Mạng & Lỗi** | `@/api/httpClient`, `@/api/apiError`, `@/api/pagination` | `httpClient`, `ApiError`, `getErrorMessage`, `isConflict` (`409`), `isForbidden` (`403`), `Page<T>` |
| **Format & Luật dùng chung** | `@/shared/format/formatDate`, `formatMoney`, `@/shared/lib/searchText`, `reasonRules` | `formatDate` (`dd/mm/yyyy`), `formatDateTime`, `formatMoney` (VND), `matchesKeyword` (tìm tiếng Việt không dấu), `REASON_MIN` (5), `REASON_MAX` (500) |

---

## 5. 7 Lỗi thực tế trên Expo SDK 58 + NativeWind v4 + Android (CẤM LẶP LẠI!)

Đây là các lỗi đã gặp và sửa trực tiếp trên máy Android thật trong lúc dựng Foundation — **bắt buộc tuân thủ**:

1. **TUYỆT ĐỐI KHÔNG dùng `<Pressable style={(state) => ...}>` (function-style):**
   NativeWind v4 + React Native 0.88 làm mất toàn bộ `backgroundColor` và `flexDirection` khi truyền hàm vào `style` của `Pressable` (nút sẽ tàng hình trong Dark Mode và sập layout). Luôn dùng `<TouchableOpacity activeOpacity={0.75} style={{ ... }}>` hoặc `<Pressable style={{ ... }}>` dạng object/array tĩnh.
2. **KHÔNG để chuỗi text trôi ngoài `<Text>`:**
   Tránh `{someString && <Text>...</Text>}` (nếu `someString === ""` sẽ crash Android: *Text strings must be rendered within a `<Text>` component*). Luôn viết `{Boolean(someString) && <Text>...</Text>}`.
3. **KHÔNG tự tạo `<Modal>` mới cho form có bàn phím:**
   `<Modal statusBarTranslucent>` trên Android bỏ qua `KeyboardAvoidingView` và bị thanh 3 nút điều hướng che nút xác nhận. Luôn dùng `BottomSheet` hoặc `ReasonDialog` có sẵn.
4. **KHÔNG dùng `queryClient.clear()`:**
   Gọi `queryClient.clear()` sẽ ngắt observer của `sessionQueryKey` và làm app văng về màn Login. Chỉ gọi `queryClient.invalidateQueries({ queryKey: ['...'] })` theo từng module.
5. **KHÔNG dùng regex `\p{Diacritic}` hay phụ thuộc locale `Intl` trên Hermes:**
   Dùng `matchesKeyword` trong `@/shared/lib/searchText` và `formatDate` / `formatDateTime` / `formatMoney` trong `@/shared/format/`.
6. **Tương thích mọi màn hình Android (`360dp` → tablet) & Dark Mode:**
   - KHÔNG hardcode màu nền/chữ (`#fff`, `#000`, `bg-white`, `text-black`); luôn lấy từ `useAppTheme().colors`.
   - Mọi bảng dữ liệu bên web chuyển sang **Card dọc**, dùng `flex-1 min-w-0` tránh tràn chữ, đặt `maxFontSizeMultiplier={1.25}` cho tab/badge/header.
   - Thanh filter chip luôn bọc `<ScrollView horizontal showsHorizontalScrollIndicator={false}>`.
   - Vùng bấm tối thiểu `44×44 dp`.
7. **Xử lý lỗi nghiệp vụ đúng SRS (`NFR-REL-03`, `NFR-REL-04`):**
   - Chỉ hiện `toast.success(...)` **sau khi** mutation trả về thành công.
   - Khi gặp `409` (`isConflict(err)`) hoặc `403` (`isForbidden(err)`), hiển thị rõ `getErrorMessage(err)` (và refetch dữ liệu nếu là `409`).

---

## 6. Kiểm tra bắt buộc trước khi commit & mở PR

Chạy đủ 2 lệnh sau trong thư mục `mobile/` và đảm bảo **exit code 0**:

```bash
npm run typecheck
npm run export:android
```

Sau đó mở Expo Go trên điện thoại Android test nhanh các điểm sau:
- [ ] Chuyển đổi giữa **Light Mode** và **Dark Mode** — không có nút/chữ bị trùng màu nền.
- [ ] Đổi CLB trên `ClubBannerHeader` (`CLB Guitar` ↔ `CLB Tiếng Anh`) — dữ liệu Lịch, Quỹ, Điểm, Báo cáo cập nhật đúng theo `activeClubId`.
- [ ] Bật bàn phím ảo trên mọi form (`Xin phép vắng`, `Nộp kết quả việc`, `Bình luận`) — nút xác nhận vẫn thấy rõ, không bị che.
- [ ] Thử chọn tệp sai định dạng hoặc `> 15 MB` bằng `FilePickerButton` — bị chặn ngay trước khi gửi.
- [ ] Đẩy nhánh `mobile/member-features` lên GitHub và tạo PR vào `mobile/foundation` (hoặc `dev` theo thống nhất nhóm) kèm ảnh chụp màn hình trên máy thật.
