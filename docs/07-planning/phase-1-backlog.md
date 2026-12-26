# Backlog giai đoạn 1: Lõi tiền

Làm theo thứ tự. Mỗi mục là một PR và phải đạt [Definition of Done](../../CONTRIBUTING.md#definition-of-done).

## WAL-01: Dựng khung dự án

- [x] Parent POM, Maven Wrapper, module `common-web` và `wallet-service`
- [x] Compose có PostgreSQL 18; service khởi động và health check đạt
- [x] Actuator ở cổng riêng, chỉ có `health` và `prometheus`
- [x] Spotless, ArchUnit, Testcontainers chạy trong `mvnw verify`
- [ ] CI chạy trên mỗi PR, theo [quy tắc pipeline](../05-engineering/development.md#ci)
- [x] Dừng container giữa lúc có request: request đang chạy vẫn hoàn tất
- [x] Kiểm chứng tương thích các thư viện nêu ở [ADR-0008](../04-adr/0008-technology-baseline.md)
- [x] Các lệnh trong [development.md](../05-engineering/development.md) đã chạy thử và cập nhật

Kết quả: Resilience4j 2.4.0 và springdoc 3.3.1 chạy được với Spring Boot 4.2.1; Bucket4j kiểm tra khi dựng gateway. Workflow CI đã viết, các công cụ quét đã chạy thử trên máy local, nhưng **chưa chạy trên GitHub** vì chưa có repo từ xa.

## WAL-02: Schema sổ cái

- [ ] Migration theo [DDL tham chiếu](../02-architecture/data-model.md#ddl-tham-chiếu), gồm tài khoản `GATEWAY_CLEARING` cho VND
- [ ] Trigger chặn sửa/xóa và deferred trigger kiểm tra cân bằng, gồm trường hợp trộn tiền tệ
- [ ] Tài khoản DB lúc chạy không có quyền `UPDATE`, `DELETE` trên hai bảng sổ cái
- [ ] T-08 đạt

## WAL-03: Domain

- [ ] `Money` chặn tràn số, khác tiền tệ và số tiền không hợp lệ
- [ ] `LedgerTransaction` không thể được tạo khi mất cân bằng
- [ ] `Wallet` kiểm tra trạng thái và số dư
- [ ] Phủ nhánh `domain` từ 90%

## WAL-04: Ghi sổ, tạo ví và nạp nội bộ

- [ ] `LedgerPostingService` là nơi duy nhất thay đổi số dư
- [ ] Tạo ví sinh đủ hai tài khoản sổ cái; gọi lặp hoặc đồng thời vẫn một ví
- [ ] Nạp nội bộ idempotent theo `paymentId`; khác nội dung thì trả 422
- [ ] API nội bộ kiểm tra scope

## WAL-05: Chuyển tiền

- [ ] `POST /v1/transfers` theo [luồng thiết kế](../02-architecture/flows.md#chuyển-tiền)
- [ ] Kiểm tra BR-01, BR-02, BR-07 và FR-WA-04
- [ ] Truy vấn khóa là lần nạp ví đầu tiên trong transaction
- [ ] `amount` là số lẻ, chuỗi, thiếu hoặc âm đều nhận 400
- [ ] Ghi `TransferCompleted` vào outbox cùng transaction, kèm `traceparent` trong `headers`
- [ ] T-01, T-02, T-03, T-06, T-07, T-17 đạt

## WAL-06: Idempotency

- [ ] Hành vi theo [quy ước](../03-api/conventions.md#idempotency)
- [ ] Nằm trong cùng transaction với lệnh chuyển
- [ ] T-04, T-05 đạt; T-07 được mở rộng để kiểm tra khóa cũng rollback

WAL-05 và WAL-06 phải cùng xong trước khi API chuyển tiền được coi là dùng được.

## WAL-07: Truy vấn

- [ ] `GET /v1/wallets/me`, `/v1/wallets/me/entries`, `/v1/transfers/{id}`
- [ ] Lịch sử theo đúng [response mẫu](../03-api/endpoints.md#lịch-sử-ví)
- [ ] Phân trang không trùng, không sót khi có giao dịch mới xen vào
- [ ] Người không liên quan nhận 404

## WAL-08: Kiểm tra bất biến và quan sát

- [ ] Job mỗi giờ chạy ba truy vấn kiểm tra và xuất metric
- [ ] Test cố ý tạo sai lệch, metric phản ánh đúng
- [ ] Có metric chuyển tiền, log có `traceId`

## Ngoài phạm vi giai đoạn này

Đăng ký, OTP, PIN, gateway, Kafka, khoản giữ và cổng thanh toán. Bảng `holds` có sẵn trong schema nhưng chưa có API.
