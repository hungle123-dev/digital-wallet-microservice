# Tổng quan kiến trúc

## Nguyên tắc

1. **Đúng tiền trước, nhanh sau.** Nhất quán mạnh cho số dư, nhất quán cuối cho phần còn lại.
2. **Mỗi service sở hữu dữ liệu của mình.** Không đọc DB hay dùng chung bảng của service khác.
3. **Giả định mọi lời gọi có thể lặp, trễ hoặc mất phản hồi.** Mọi thao tác ghi đều idempotent.
4. **Không giữ transaction DB khi gọi mạng.**
5. **Chỉ tách service khi có lý do.** Xem [ADR-0001](../04-adr/0001-service-boundaries.md).

## Bối cảnh và container

```mermaid
flowchart TB
    user["Người dùng"]
    ops["OPS / ADMIN"]
    gw["api-gateway"]
    id["identity-service"]
    wa["wallet-service"]
    pa["payment-service"]
    no["notification-service"]
    kafka[["Kafka"]]
    redis[("Redis")]
    iddb[("identity_db")]
    wadb[("wallet_db")]
    padb[("payment_db")]
    nodb[("notification_db")]
    psp["Cổng thanh toán giả lập"]
    mail["Máy chủ email"]

    user -->|HTTPS| gw
    ops -->|HTTPS| gw
    gw --> id
    gw --> wa
    gw --> pa
    gw --> redis
    pa -->|"REST nội bộ"| wa
    no -->|"REST nội bộ"| id
    pa <-->|"API và webhook"| psp
    id --> iddb
    wa --> wadb
    pa --> padb
    no --> nodb
    id --> kafka
    wa --> kafka
    pa --> kafka
    kafka --> wa
    kafka --> no
    no --> mail
    id -->|"OTP giả lập"| mail
```

Webhook từ cổng thanh toán cũng đi qua `api-gateway`, nhưng được xác thực bằng chữ ký thay vì JWT. Sơ đồ vẽ tắt để dễ đọc.

## Trách nhiệm

| Service | Sở hữu | Không làm |
|---|---|---|
| `api-gateway` | Routing, kiểm tra JWT, rate limit, gắn trace | Logic nghiệp vụ, gộp dữ liệu |
| `identity-service` | Người dùng, thông tin đăng nhập, OTP, PIN, KYC, phát hành token | Số dư, hạn mức tiền |
| `wallet-service` | Ví, sổ cái, chuyển tiền, khoản giữ, hạn mức | Gọi cổng thanh toán |
| `payment-service` | Vòng đời lệnh nạp/rút, tích hợp cổng, đối soát | Tự thay đổi số dư |
| `notification-service` | Mẫu, lịch sử gửi, gửi lại | Quyết định trạng thái giao dịch |

## Giao tiếp

| Kiểu | Dùng khi | Ví dụ |
|---|---|---|
| Transaction nội bộ | Cần nguyên khối | Hai ví và bút toán của lệnh chuyển |
| REST đồng bộ | Bên gọi cần kết quả để đi tiếp | Payment yêu cầu giữ tiền |
| Kafka | Bên phát không cần chờ | Gửi thông báo, tạo ví sau đăng ký |

Mọi lời gọi REST giữa service có timeout, xác thực service và khóa idempotency tự nhiên (`paymentId`, `holdId`). Chỉ retry lỗi mạng, 429 và 5xx, có backoff và jitter.

- **Retry ở đúng một tầng.** Với lệnh nạp/rút, tầng đó là worker; HTTP client bên dưới không tự retry. Hai tầng cùng thử 3 lần sẽ thành 9 lời gọi đúng lúc hệ thống bên kia đang yếu.
- **Ngân sách thời gian.** Timeout của bên gọi phải dài hơn tổng thời gian tệ nhất của bên được gọi, gồm cả 3 giây chờ khóa ví.
- **Circuit breaker** chỉ đếm lỗi mạng, timeout và 5xx. Từ chối nghiệp vụ (4xx) không tính, nếu không vài người thiếu số dư sẽ ngắt dịch vụ của mọi người. Khi breaker mở, lệnh giữ nguyên trạng thái và chờ lần chạy sau.

## Hành vi khi có sự cố

| Thành phần hỏng | Ảnh hưởng | Cách phục hồi |
|---|---|---|
| Kafka | Thông báo trễ; ví của người dùng mới tạo trễ | Event nằm trong outbox, gửi tiếp khi Kafka trở lại |
| `notification-service` | Không gửi thông báo | Đọc tiếp từ offset cũ |
| `identity-service` | Không đăng nhập hoặc xác nhận PIN được; token còn hạn vẫn dùng để đọc số dư | JWKS được cache ở resource server |
| `wallet-service` | Dừng thao tác tiền; lệnh nạp/rút chờ ở trạng thái trung gian | Worker của payment gọi lại |
| Cổng thanh toán | Lệnh nạp/rút treo | Hỏi lại trạng thái, đối soát |
| Redis | Không đếm được rate limit | Fail-open ở gateway và cảnh báo, riêng `/v1/auth/**` chuyển sang bộ đếm trong RAM; khóa đăng nhập và khóa PIN nằm trong DB nên không bị ảnh hưởng |
| PostgreSQL | Service sở hữu DB đó dừng | Trả 503, không nhận lệnh ghi |

## Công nghệ

| Nhóm | Lựa chọn |
|---|---|
| Ngôn ngữ, framework | Java 25 LTS, Spring Boot 4.2.x, Spring Cloud 2026.0.x |
| Build | Maven Wrapper, multi-module |
| Dữ liệu | PostgreSQL 18, Flyway, Redis |
| Message | Kafka chế độ KRaft |
| Khả năng chịu lỗi | Resilience4j |
| Rate limit ở gateway | Bucket4j với Redis |
| Test | JUnit, AssertJ, Testcontainers, WireMock, ArchUnit, k6 |
| Quan sát | Micrometer, OpenTelemetry, Prometheus, Grafana, Tempo, Loki |
| Chạy local | Docker Compose |

Phiên bản cụ thể được ghim trong parent POM và tag image khi dựng khung dự án.

## Cấu trúc repo dự kiến

```text
digital-wallet/
├── pom.xml
├── platform/
│   ├── common-web/          # định dạng lỗi, trace, cấu hình bảo mật chung
│   └── common-messaging/    # envelope, outbox, inbox
├── services/
│   ├── api-gateway/
│   ├── identity-service/
│   ├── wallet-service/
│   ├── payment-service/
│   └── notification-service/
├── tools/payment-simulator/ # cổng thanh toán giả lập
├── deploy/compose/
├── tests/{e2e,load}/
└── docs/
```

Cấu trúc bên trong từng service ở [source-structure.md](../05-engineering/source-structure.md).

Module `platform` chỉ chứa phần kỹ thuật. Không đặt entity, DTO nghiệp vụ hay enum trạng thái vào đó, vì làm vậy sẽ buộc các service phải phát hành cùng nhau.
