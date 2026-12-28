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

Thử xác thực với API thật trong môi trường E2E riêng: cài Docker, tạo `server/.env` từ `server/.env.example` và cấu hình PostgreSQL. Từ thư mục gốc, đặt biến môi trường `E2E_PASSWORD` với mật khẩu dành riêng cho dữ liệu thử (ít nhất 8 ký tự, tối đa 72 byte), rồi chạy:

Trong PowerShell, có thể tạo mật khẩu tạm cho phiên hiện tại bằng `$env:E2E_PASSWORD = [guid]::NewGuid().ToString()`.

```bash
docker compose -p clubee-e2e -f compose.e2e.yaml up -d --build web
docker compose -p clubee-e2e -f compose.e2e.yaml run --rm --build e2e npm run e2e -- e2e/authFlow.spec.ts
```

Server và Playwright dùng cùng mật khẩu đó. Nếu thay mật khẩu sau khi đã seed, cần tạo lại môi trường E2E riêng để dữ liệu seed được tạo lại. Spec xác thực chỉ được chọn khi `E2E_REAL_API=true`; các test mock vẫn chạy với cấu hình mock thông thường. Hai project Playwright kiểm tra 360 px và 1440 px.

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
