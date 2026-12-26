# Môi trường phát triển và CI

## Yêu cầu

- JDK 25
- Docker có Compose v2
- Git

Không cần cài Maven vì repo có Maven Wrapper.

## Lệnh thường dùng

Chạy từ thư mục gốc của repo. Lần đầu, tạo file cấu hình local:

```powershell
Copy-Item .env.example .env
```

| Việc | Lệnh |
|---|---|
| Kiểm tra toàn bộ (cần Docker đang chạy) | `.\mvnw.cmd verify` |
| Tự định dạng code | `.\mvnw.cmd spotless:apply` |
| Chạy PostgreSQL | `docker compose --env-file .env -f deploy/compose/compose.yml up -d --wait` |
| Chạy service từ source | `.\mvnw.cmd -pl services/wallet-service -am spring-boot:run` |
| Chạy tất cả bằng container | `docker compose --env-file .env -f deploy/compose/compose.yml --profile app up -d --build --wait` |
| Tắt | `docker compose --env-file .env -f deploy/compose/compose.yml --profile app down` |

Service sẵn sàng khi `http://localhost:9082/actuator/health/readiness` trả `UP`.

Kéo bản mới về mà thiếu biến môi trường thì so lại `.env` với `.env.example`.

Script tạo database chỉ chạy khi volume còn trống. Đổi mật khẩu trong `.env` sau đó thì phải tắt với `down -v`, lệnh này xóa toàn bộ dữ liệu local.

## Cổng local

| Thành phần | Cổng |
|---|---|
| api-gateway | 8080 |
| identity-service | 8081 |
| wallet-service | 8082 |
| payment-service | 8083 |
| notification-service | 8084 |
| payment-simulator | 8090 |
| PostgreSQL | 15432 |
| Redis | 6379 |
| Kafka | 9092 |
| Mailpit (hộp thư giả, nhận cả OTP) | 8025 |
| Grafana | 3000 |
| Prometheus | 9090 |

Actuator của mỗi service dùng cổng riêng bằng cổng ứng dụng cộng 1000, ví dụ wallet-service là 9082. PostgreSQL dùng image bản 18.

Local dùng một PostgreSQL chứa nhiều database, mỗi service hai tài khoản riêng không có quyền trên database khác: một tài khoản sở hữu schema để chạy migration, một tài khoản lúc chạy chỉ có quyền được migration cấp. Cách này tiết kiệm tài nguyên mà vẫn giữ ranh giới dữ liệu.

Tổng kết nối tới một PostgreSQL phải nhỏ hơn `max_connections` (mặc định 100): `pool × số instance`, cộng một kết nối riêng của outbox publisher cho mỗi instance và kết nối của Flyway. Tăng pool không làm giao dịch trên cùng một ví nhanh hơn, vì chúng chờ khóa của nhau.

## CI

Định nghĩa ở `.github/workflows/ci.yml`. Mỗi PR chạy hai job song song:

- **build:** `verify` (định dạng, biên dịch, unit, ArchUnit, integration), rồi quét lỗ hổng của mọi dependency
- **repository:** quét secret trong lịch sử Git và kiểm tra link trong tài liệu

Khi merge vào `main` có thêm build và quét image. E2E được thêm khi có từ hai service.

Quy tắc cho pipeline:

- Khai báo `permissions: contents: read`, chỉ mở thêm ở job cần.
- Ghim GitHub Action theo commit SHA kèm chú thích phiên bản, vì tag có thể bị trỏ sang code khác. Dependabot cập nhật.
- Không dùng `pull_request_target` để chạy code của PR.
- Maven Wrapper có `distributionSha256Sum`.
- Image chỉ build một lần; bản đã qua E2E là bản được dùng tiếp, xác định bằng digest.

## Quy tắc image

Multi-stage build, chạy bằng user không phải root, có health check, gắn tag bằng commit SHA. Không dùng tag `latest`.

`ENTRYPOINT` viết dạng mảng để JVM nhận trực tiếp tín hiệu dừng. Bộ nhớ heap đặt theo phần trăm container (`-XX:MaxRAMPercentage`), không ghi số cứng.

## Dừng service

Khi nhận tín hiệu dừng: báo chưa sẵn sàng, ngừng nhận request mới, xử lý nốt request đang chạy, rồi dừng publisher, worker và consumer. Spring có tối đa 20 giây, nên `stop_grace_period` trong Compose đặt 30 giây; mặc định của Docker là 10 giây sẽ cắt ngang.

Dừng êm chỉ để giảm lỗi cho client. Tính đúng của tiền không được dựa vào nó, vì tiến trình có thể chết bất cứ lúc nào (NFR-04).
