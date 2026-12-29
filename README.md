# Clubee
This is an academic project.

## Chạy khi develop

Cần Node.js 24 trở lên và `make`. Docker chỉ cần khi chạy `make up` hoặc `make watch`.

Cài `make`:

- Windows: `scoop install make` hoặc `winget install ezwinports.make`, rồi mở lại terminal
- macOS: `xcode-select --install`
- Linux (Debian/Ubuntu): `sudo apt install make`

Chạy ở gốc repo:

| Lệnh | Việc |
|---|---|
| `make` | Xem danh sách lệnh |
| `make install` | Cài thư viện cho web |
| `make dev` | Chạy web bằng Vite ở http://localhost:5173, API do mock MSW trả lời. Tự cài thư viện nếu chưa có |
| `make check` | Lint, kiểm tra kiểu, unit test, build |
| `make test` | Chạy unit test |
| `make e2e` | Chạy test Playwright (cần `npx playwright install chromium` trong `web/`) |
| `make e2eDocker` | Chạy toàn bộ E2E trong Docker với API thật và database riêng |
| `make e2eDown` | Dừng môi trường E2E riêng và bỏ dữ liệu tạm |
| `make up` | Build và chạy web, server, PostgreSQL, Mailpit, SeaweedFS bằng Docker |
| `make watch` | Như `make up`, tự cập nhật khi sửa code: web cập nhật ngay, server biên dịch lại và khởi động lại |
| `make down` | Dừng và xóa container Docker |
| `make logs` | Xem log của các container Docker |
| `make ps` | Xem trạng thái container Docker |

Không có `make` thì chạy lệnh npm trong `web/` (xem [web/README.md](web/README.md)).

## E2E với API thật trong Docker

Cần Docker Compose đang chạy, `make` và `server/.env` đã cấu hình `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` và `E2E_PASSWORD`. Tại gốc repo, chạy `make e2eDocker`. Lệnh tạo môi trường `clubee-e2e` riêng, chạy Playwright trên cả 360 px và 1440 px, và lưu kết quả vào `web/test-results/playwright`. Không cần cài Node.js hay Chromium trên máy.

Database và kho tệp E2E dùng bộ nhớ tạm, tách khỏi các volume phát triển. Chạy `make e2eDown` để dừng môi trường và xóa dữ liệu tạm; lần chạy sau sẽ tạo lại dữ liệu mẫu. Giữa các lần chạy khi chưa dừng môi trường, dữ liệu đã thay đổi vẫn còn.

Cấu hình Playwright chọn các spec `real*Flow` cho API thật và giữ các spec mock chưa chuyển. Nhóm độ bao phủ bổ sung kiểm tra tuyển dụng, nhiệm kỳ, lời mời hết hạn, đặt lại mật khẩu, điều hướng và quyền theo phạm vi. Profile `dev,e2e` tạo dữ liệu hết hạn và lịch sử nhiệm kỳ phục vụ các case này. Lệnh trả mã lỗi khi có bài thất bại; xem kết quả trong terminal và `web/test-results/playwright`.

## Chạy bằng Docker

Tạo file cấu hình từ file mẫu:

```bash
cp web/.env.example web/.env
cp server/.env.example server/.env
```

- `web/.env`: cấu hình frontend, chỉ chứa giá trị công khai (`VITE_USE_MOCK`, `VITE_API_BASE_URL`).
- `server/.env`: cấu hình backend và database. Đặt `POSTGRES_PASSWORD` trước khi chạy. PostgreSQL tạo user bằng giá trị này, server cũng dùng nó để kết nối.
- Muốn web gọi server thật thì đặt `VITE_USE_MOCK=false` trong `web/.env`. Để `true` thì API do mock trong trình duyệt trả lời.

Chạy ở gốc repo: `docker compose up --build`, hoặc thêm `--watch` để có hot-reload cho cả web và server.

| Service | Địa chỉ |
|---|---|
| web (Vite dev server) | http://localhost:5173 |
| server | http://localhost:8080, kiểm tra sức khỏe ở `/actuator/health` |
| Swagger UI | http://localhost:8080/swagger-ui.html (spec JSON ở `/v3/api-docs`) |
| PostgreSQL | `localhost:5432` (chỉ mở cho máy đang chạy) |
| Mailpit (hộp thư thử) | http://localhost:8025, SMTP ở `localhost:1025` (chỉ mở cho máy đang chạy) |
| SeaweedFS (lưu tệp qua S3 API) | `localhost:8333` (chỉ mở cho máy đang chạy) |

- PostgreSQL và server khởi động song song. Web chỉ khởi động khi cả hai đã healthy (server healthy nghĩa là đã kết nối được DB). Lần chạy đầu server cần biên dịch nên web chờ khoảng 1–2 phút.
- Web trong Docker dùng cổng 5173, trùng với `npm run dev` trên máy, nên không chạy cả hai cùng lúc.
- Đổi cổng bằng biến `SERVER_PORT`, `DB_PORT`, `MAILPIT_PORT`, `MAILPIT_SMTP_PORT`, `S3_PORT` (đặt trong shell hoặc trong file `.env` ở gốc repo, file này không bắt buộc).
- PostgreSQL chỉ tạo user lúc khởi tạo dữ liệu lần đầu. Đổi `POSTGRES_PASSWORD` sau đó thì phải xóa dữ liệu bằng `docker compose down -v`.
- Chạy server ngoài Docker: chạy `./mvnw spring-boot:run` trong `server/` (PostgreSQL, Mailpit, SeaweedFS vẫn chạy bằng Docker: `docker compose up postgres mailpit seaweedfs`). Spring Boot đọc `server/.env`. Nếu đổi `DB_PORT` khác 5432 thì đặt thêm `DB_PORT` cùng giá trị trong `server/.env`.

## Gửi thư và lưu tệp

- Server không gửi thư ra ngoài khi develop. Thư xác thực email, đặt lại mật khẩu, đổi email nằm ở Mailpit (http://localhost:8025); mở thư và bấm liên kết trong đó.
- Thư được gửi sau vài giây. Gửi lỗi thì thử lại tối đa 3 lần (sau 1, 5, 15 phút).
- Liên kết xác thực email hết hạn sau 24 giờ. Chưa xác thực thì đăng nhập rồi bấm "Gửi lại thư xác thực"; mỗi tài khoản gửi lại cách lần trước ít nhất 15 phút, khi có thư mới thì liên kết cũ mất hiệu lực. Đổi hai thời gian này bằng `VERIFICATION_LINK_LIFETIME`, `VERIFICATION_RESEND_INTERVAL` trong `server/.env`.
- Thư đặt lại mật khẩu và thư đổi email được giới hạn riêng: mỗi loại tối đa một thư trong 60 giây cho một tài khoản.
- Ảnh đại diện lưu ở SeaweedFS, dữ liệu nằm trong volume `seaweedfs-data`. Server bỏ metadata của ảnh trước khi lưu.
- Cấu hình SMTP và S3 khác mặc định: xem các biến trong `server/.env.example`. Để trống `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` thì SeaweedFS không yêu cầu xác thực, chỉ dùng cách này khi develop; profile `prod` bắt buộc có hai khóa này.

## Thông báo đẩy Android

Server gửi thông báo đẩy qua Firebase Cloud Messaging (FCM). Chưa cấu hình thì server vẫn chạy bình thường: thông báo vẫn vào hộp thông báo và email, chỉ không đẩy tới điện thoại.

1. Trong Firebase Console, mở Cài đặt dự án → Tài khoản dịch vụ → Tạo khóa riêng tư mới, tải tệp JSON về. Không đưa tệp này lên git.
2. Mã hóa tệp thành base64 trên một dòng rồi đặt vào `FCM_SERVICE_ACCOUNT_BASE64` trong `server/.env`:
   - Linux: `base64 -w0 khoa.json`
   - macOS: `base64 -i khoa.json`
   - PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\khoa.json"))`
3. Khởi động lại server. Log có dòng `Push is disabled` nghĩa là chưa đặt khóa hoặc khóa không đọc được.

Cách hoạt động:

- Chỉ gửi tới người bật kênh push cho loại thông báo đó và đã đăng nhập trên ứng dụng Android. Ứng dụng phải build từ cùng dự án Firebase.
- Thông báo được gửi sau vài giây; gửi cho nhiều máy thì chia lượt, mỗi lượt 20 tin rồi nghỉ 5 giây. FCM lỗi tạm thời thì thử lại tối đa 3 lần (sau 1, 5, 15 phút, hoặc lâu hơn nếu FCM yêu cầu). FCM báo mã thiết bị không còn hợp lệ thì server xóa mã đó.
- Mã thiết bị gắn với phiên đăng nhập. Đăng xuất hoặc phiên hết hạn (7 ngày không mở ứng dụng) thì máy đó ngừng nhận thông báo đẩy tới khi đăng nhập lại. Đổi mật khẩu thì các máy khác ngừng nhận; đặt lại mật khẩu hoặc bị khóa tài khoản thì mọi máy ngừng nhận.

## Dữ liệu mẫu (seed)

Server chạy ở profile `dev` sẽ tự tạo các tài khoản và CLB mẫu mỗi lần khởi động. Docker Compose đã bật sẵn profile này. Không bật profile `dev` trên môi trường triển khai thật.

1. Đặt `DEMO_PASSWORD` trong `server/.env` (ít nhất 8 ký tự, tối đa 72 byte). Đây là mật khẩu chung của mọi tài khoản mẫu. Để trống thì không tạo tài khoản nào.
2. Chạy `docker compose up --build`. Chạy ngoài Docker thì dùng `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` trong `server/` (PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`).

| Email | Loại tài khoản |
|---|---|
| `anh.nguyen@demo.test` (và 21 thành viên khác) | Người dùng, đang hoạt động |
| `admin@demo.test` | Quản trị, đang hoạt động |
| `khanh.vuong@demo.test` | Người dùng, đã khóa |
| `lan.to@demo.test` | Người dùng, chờ xác thực email |

Email đã có trong database thì được giữ nguyên. Đổi `DEMO_PASSWORD` không đổi mật khẩu của tài khoản đã tạo.

| CLB mẫu | Chủ nhiệm |
|---|---|
| CLB Guitar Sinh viên | `anh.nguyen@demo.test` |
| CLB Tiếng Anh Giao tiếp | `tu.chau@demo.test` |
| Đội Tình nguyện Xanh | `tam.duong@demo.test` |

CLB mẫu được nhận diện theo tên: CLB đã có thì được giữ nguyên, CLB đã đổi tên thì CLB mẫu được tạo lại. Chưa có tài khoản chủ nhiệm thì CLB đó được bỏ qua. Khi chạy profile `dev`, `SeedRunner` tự tạo thêm dữ liệu mẫu cho nhiệm kỳ, ban chuyên môn, thành viên, chức vụ/role/nhóm quyền, tin tức, sự kiện (kèm ảnh bìa), buổi sinh hoạt & điểm danh, công việc & timeline, tài sản & phiếu mượn, quỹ/thu chi/đóng quỹ/tạm ứng, điểm đóng góp, tài liệu, tuyển thành viên, thông báo và nhật ký (idempotent khi khởi động lại).

Bên cạnh đó, CLB Guitar có một đơn xin rời CLB đang chờ xử lý. Kho SeaweedFS cần sẵn sàng để tạo ảnh và tài liệu mẫu; khi kho không sẵn sàng, dữ liệu tệp có thể bị bỏ qua.

Bốn đợt tuyển mẫu đủ để đi hết luồng tuyển thành viên. Đợt mẫu cũng được nhận diện theo tên, nên đổi tên rồi khởi động lại thì đợt đó được tạo lại:

| CLB | Trạng thái đợt | Dùng để thử |
|---|---|---|
| CLB Guitar Sinh viên | Đang mở | Nộp đơn (`tam.duong@demo.test` chưa nộp), xét vòng, ca phỏng vấn, chấm phiếu (giám khảo `linh.dang@demo.test`, `ha.le@demo.test`) |
| CLB Tiếng Anh Giao tiếp | Đang xét | Đề xuất và chốt kết quả, các đơn đã xét xong mọi vòng |
| Đội Tình nguyện Xanh | Đã có kết quả | Nhận hoặc từ chối kết quả (`vy.hoang@demo.test`), gọi người dự bị vào một chỗ trống, đóng đợt |
| CLB Guitar Sinh viên | Đã đóng (năm học trước) | Cảnh báo ứng viên cũ ở đơn của `dat.ho@demo.test` |
