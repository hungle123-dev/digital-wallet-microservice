# Lộ trình

Mỗi giai đoạn tạo ra thứ chạy được và kiểm chứng được. Chỉ sang giai đoạn sau khi đạt điều kiện hoàn thành.

| GĐ | Mục tiêu | Yêu cầu |
|---|---|---|
| 0 | Tài liệu nền tảng | Duyệt tài liệu và ADR |
| 1 | Lõi tiền đúng | FR-WA-01 đến FR-WA-06 |
| 2 | Người dùng và bảo mật | FR-ID, FR-WA-07 đến FR-WA-10 |
| 3 | Event và thông báo | FR-NO |
| 4 | Nạp và rút | FR-PA |
| 5 | Sẵn sàng vận hành | NFR |

## Giai đoạn 1: Lõi tiền

`wallet-service` với sổ cái, chuyển tiền, idempotency và lịch sử. Chi tiết ở [backlog](phase-1-backlog.md).

**Hoàn thành khi:** T-01 đến T-08 và T-17 đạt trong CI.

Giai đoạn này đã kiểm tra JWT, với token do test tự ký. Bảng outbox được ghi ngay từ đầu, publisher làm ở giai đoạn 3.

## Giai đoạn 2: Người dùng và bảo mật

`identity-service`, `api-gateway`, OTP, PIN và step-up, KYC giả lập, đóng băng ví, đảo giao dịch.

**Hoàn thành khi:** luồng đăng ký → KYC → chuyển tiền có PIN chạy qua gateway; T-18 và test phân quyền đạt.

Giai đoạn này chưa có Kafka, nên ví được tạo bằng script vận hành gọi `POST /internal/v1/wallets`; `identity-service` không gọi trực tiếp. `UserRegistered` vẫn được ghi vào outbox. Khi bật Kafka, event cũ được phát lại và không tạo ví trùng, vì thao tác tạo ví là idempotent.

## Giai đoạn 3: Event và thông báo

Kafka, publisher outbox, inbox, DLT, `notification-service`, tạo ví từ `UserRegistered`.

**Hoàn thành khi:** T-09 và T-10 đạt; tắt Kafka không ảnh hưởng chuyển tiền.

## Giai đoạn 4: Nạp và rút

`payment-service`, cổng giả lập có thể tạo timeout, lỗi, webhook trùng và trễ; khoản giữ, worker, đối soát.

**Hoàn thành khi:** T-11 đến T-16 và T-19 đạt; đối soát phát hiện được sai lệch cố ý; Q-07 đã chốt.

## Giai đoạn 5: Sẵn sàng vận hành

Dashboard, cảnh báo, kiểm tra bất biến tăng dần, load test, E2E, quét image, diễn tập runbook.

**Hoàn thành khi:** có báo cáo tải kèm cấu hình máy; người chưa biết dự án chạy được hệ thống bằng tài liệu.

Trace, log có cấu trúc và CI cơ bản có từ giai đoạn 1; giai đoạn 5 chỉ hoàn thiện.
