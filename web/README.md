# Clubee, web

Frontend web của Clubee, hệ thống quản lý CLB, đội, nhóm (SE100, Nhóm 18). Đặc tả: SRS và báo cáo tiến độ ở `../docs/`.

## Chạy thử

Cần Node.js 24 trở lên.

```bash
npm install
npm run dev
```

Mở http://localhost:5173. Ở chế độ dev, mọi API được trả lời bằng mock MSW chạy trong trình duyệt, chưa cần backend.
Trang đăng nhập có danh sách tài khoản demo theo vai trò (Chủ nhiệm, Trưởng BTC, Thành viên). Mock nhận mọi mật khẩu từ 8 ký tự.
Dữ liệu mock là dữ liệu tổng hợp và nằm trong bộ nhớ, tải lại trang thì về lại dữ liệu ban đầu.

Tắt mock để gọi backend thật (Vite chuyển `/api` sang `http://localhost:8080`): tạo `.env.local` theo `.env.example` với `VITE_USE_MOCK=false`.

## Lệnh

| Lệnh | Việc |
|---|---|
| `npm run dev` | Chạy dev server |
| `npm run check` | Lint, kiểm tra kiểu, unit test, build |
| `npm run test` | Unit test (Vitest; mạng do MSW trả lời, không gọi mạng thật) |
| `npm run e2e` | Mở các trang ở 360 px và 1440 px, kiểm tra không cuộn ngang, chụp màn hình vào `test-results/screens/` |

`npm run e2e` cần Chromium của Playwright: `npx playwright install chromium`.

Chạy E2E với API thật trong môi trường riêng: cài Docker, tạo `server/.env` từ `server/.env.example` và cấu hình PostgreSQL. Trong `server/.env`, đặt `E2E_PASSWORD` là mật khẩu dành riêng cho dữ liệu seed thử (ít nhất 8 ký tự, tối đa 72 byte). Nếu tệp đã tồn tại, giữ các cấu hình hiện tại và thêm biến này.

Từ thư mục gốc, chạy:

```bash
docker compose -p clubee-e2e -f compose.e2e.yaml up -d --build web
docker compose -p clubee-e2e -f compose.e2e.yaml run --rm --build e2e npm run e2e
```

Compose dùng profile `dev,e2e` để tạo seed server trong PostgreSQL riêng. Các test cần dữ liệu ghi tạo tài khoản và dữ liệu riêng cho từng lần thử, nhận thư qua Mailpit và không sửa dữ liệu seed. Các spec `authFlow`, `realAccountFlow`, `registerFlow`, `emailVerificationFlow`, `profileFlow`, `landingFlow`, `visualCheck`, `scanFlow`, `adminFlow`, `clubFlow`, `reportFlow`, `auditFlow`, `contributionFlow`, `newsFlow`, `memberSelfFlow`, `eventReportFlow`, `calendarFlow`, `myActivityFlow`, `realInvitationFlow`, `financeReportFlow`, `realAssetFlow`, `sessionSeriesFlow`, `sessionRegistrationFlow`, `absenceFlow`, `realAttendanceFlow`, `realAttendanceEditFlow`, `realOrgFlow`, `realPublicDirectoryFlow`, `realNavigationFlow`, `realNotificationFlow`, `realGuestRegistrationFlow`, `realTermArchiveFlow`, `realMemberFlow`, `realTaskFlow`, `realEventFlow`, `realTermFlow`, `realRecruitmentFlow`, `realAdvanceFlow`, `realDuesFlow`, `realFinanceFlow`, `realDocumentFlow`, `realRoleFlow`, `realInterviewFlow` và `realEventStaffFlow` được chọn khi `E2E_REAL_API=true`; các spec còn lại tiếp tục chạy ở chế độ mock. Hai project Playwright kiểm tra 360 px và 1440 px. Riêng `scanFlow` cấp quyền camera giả cho Chromium và coi origin Docker là an toàn trong trình duyệt kiểm thử.

`realPresidencyTransferFlow` cũng được chọn khi `E2E_REAL_API=true`. Profile `dev,e2e` tạo CLB riêng cho từng viewport và tình huống chuyển quyền. Các luồng chuyển quyền ghi vào những CLB này và cần database E2E sạch khi chạy lại.

`realHandoverFlow` được chọn khi `E2E_REAL_API=true`. Profile `dev,e2e` tạo CLB riêng cho từng viewport và tình huống bàn giao. Các luồng ghi cần database E2E sạch khi chạy lại.

Để bắt đầu lại với dữ liệu sạch, dừng môi trường E2E riêng bằng `docker compose -p clubee-e2e -f compose.e2e.yaml down`, sau đó chạy lại các lệnh trên. PostgreSQL và lưu trữ tệp của Compose E2E dùng tmpfs nên dữ liệu mất khi container bị xóa; không dùng lệnh này cho môi trường khác.

### Luồng nghiệp vụ với server thật

`npm run e2e:server` đi 18 luồng nghiệp vụ (gia nhập, tuyển thành viên, sinh hoạt, sự kiện, công việc, thu chi, tài sản, tài liệu, bàn giao, báo cáo) bằng nhiều tài khoản mẫu. Mỗi lệnh gọi đi qua đúng repository của web, nên bộ này bắt được cả chỗ web và server lệch nhau.

Trước khi chạy, bật server với dữ liệu mẫu và web ở chế độ `VITE_USE_MOCK=false`, rồi đặt `E2E_PASSWORD` bằng mật khẩu dữ liệu mẫu (`DEMO_PASSWORD` của server). Web ở địa chỉ khác `http://localhost:5173` thì đặt thêm `PLAYWRIGHT_BASE_URL`.

Các luồng ghi dữ liệu thật vào database, nên chỉ chạy trên môi trường thử. Riêng luồng bàn giao đổi Chủ nhiệm của CLB Tiếng Anh; muốn chạy lại trong cùng ngày thì tạo lại dữ liệu mẫu.

## Chạy bằng Docker

Trong Docker, web chạy bằng Vite dev server (stage `dev` của `Dockerfile`) ở http://localhost:5173, và chỉ khởi động khi server cùng PostgreSQL đã healthy. Cấu hình lấy từ `web/.env`. Tạo file này trước:

```bash
cp .env.example .env
```

Sau đó làm theo phần Docker trong [README ở gốc repo](../README.md).
- Để gọi backend thật, đặt `VITE_USE_MOCK=false` trong `web/.env`. Đang chạy kèm `--watch` thì Vite tự nhận giá trị mới; nếu không thì chạy lại `docker compose up --build` (`docker compose restart web` vẫn dùng giá trị cũ trong image). Vite chuyển `/api` sang service `server:8080` theo biến `API_PROXY_TARGET`.
- `.env.local` không được đưa vào image.
- Stage `build` + `runtime` (nginx) vẫn có trong `Dockerfile` để dùng cho production sau này.

## Cấu trúc

```
src/
  app/        router, provider, layout (xác thực, ứng dụng, CLB)
  api/        httpClient (lớp duy nhất gọi mạng), lỗi, phân trang, mock MSW
  shared/     component giao diện, định dạng ngày/tiền, hiệu ứng, theme
  features/   mỗi tính năng theo MVVM: model/ (kiểu + repository), viewModel/ (hook), view/ (component)
docs/         quy ước API, hợp đồng OpenAPI
```

Quy ước REST giữa web và backend: `docs/apiConventions.md`. Hợp đồng API: `docs/openapi.yaml` (test so route mock với spec).
