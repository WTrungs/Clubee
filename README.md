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
| `make up` | Build và chạy web, server, PostgreSQL bằng Docker |
| `make watch` | Như `make up`, tự cập nhật khi sửa code: web cập nhật ngay, server biên dịch lại và khởi động lại |
| `make down` | Dừng và xóa container Docker |
| `make logs` | Xem log của các container Docker |
| `make ps` | Xem trạng thái container Docker |

Không có `make` thì chạy lệnh npm trong `web/` (xem [web/README.md](web/README.md)).

## Chạy bằng Docker

Tạo file cấu hình từ file mẫu:

```bash
cp web/.env.example web/.env
cp server/.env.example server/.env
```

- `web/.env`: cấu hình frontend, chỉ chứa giá trị công khai (`VITE_USE_MOCK`, `VITE_API_BASE_URL`).
- `server/.env`: cấu hình backend và database. Đặt `POSTGRES_PASSWORD` trước khi chạy. PostgreSQL tạo user bằng giá trị này, server cũng dùng nó để kết nối.

Chạy ở gốc repo: `docker compose up --build`, hoặc thêm `--watch` để có hot-reload cho cả web và server.

| Service | Địa chỉ |
|---|---|
| web (Vite dev server) | http://localhost:5173 |
| server | http://localhost:8080, kiểm tra sức khỏe ở `/actuator/health` |
| Swagger UI | http://localhost:8080/swagger-ui.html (spec JSON ở `/v3/api-docs`) |
| PostgreSQL | `localhost:5432` (chỉ mở cho máy đang chạy) |

- PostgreSQL và server khởi động song song. Web chỉ khởi động khi cả hai đã healthy (server healthy nghĩa là đã kết nối được DB). Lần chạy đầu server cần biên dịch nên web chờ khoảng 1–2 phút.
- Web trong Docker dùng cổng 5173, trùng với `npm run dev` trên máy, nên không chạy cả hai cùng lúc.
- Đổi cổng server và DB bằng biến `SERVER_PORT`, `DB_PORT` (đặt trong shell hoặc trong file `.env` ở gốc repo, file này không bắt buộc).
- PostgreSQL chỉ tạo user lúc khởi tạo dữ liệu lần đầu. Đổi `POSTGRES_PASSWORD` sau đó thì phải xóa dữ liệu bằng `docker compose down -v`.
- Chạy server ngoài Docker: chạy `./mvnw spring-boot:run` trong `server/` (PostgreSQL vẫn chạy bằng Docker). Spring Boot đọc `server/.env`. Nếu đổi `DB_PORT` khác 5432 thì đặt thêm `DB_PORT` cùng giá trị trong `server/.env`.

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
| CLB Tiếng Anh Giao tiếp | `bao.tran@demo.test` |
| Đội Tình nguyện Xanh | `ha.le@demo.test` |

CLB mẫu được nhận diện theo tên: CLB đã có thì được giữ nguyên, CLB đã đổi tên thì CLB mẫu được tạo lại. Chưa có tài khoản chủ nhiệm thì CLB đó được bỏ qua.
