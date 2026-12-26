# Quyết định kiến trúc (ADR)

| ADR | Quyết định | Trạng thái |
|---|---|---|
| [0001](0001-service-boundaries.md) | Năm service, ví và sổ cái ở chung | Đã chấp nhận |
| [0002](0002-double-entry-ledger.md) | Sổ cái kép chỉ thêm, kèm số dư lưu sẵn | Đã chấp nhận |
| [0003](0003-pessimistic-locking.md) | Khóa bi quan theo thứ tự | Đã chấp nhận |
| [0004](0004-idempotency-in-database.md) | Idempotency trong PostgreSQL | Đã chấp nhận |
| [0005](0005-transactional-outbox.md) | Outbox với polling publisher | Đã chấp nhận |
| [0006](0006-withdrawal-saga.md) | Saga điều phối cho rút tiền | Đã chấp nhận |
| [0007](0007-identity-provider.md) | Tự xây identity-service | Đã chấp nhận |
| [0008](0008-technology-baseline.md) | Java 25, Spring Boot 4.2, Maven, PostgreSQL | Đã chấp nhận |

Cả 8 ADR được chủ dự án duyệt ngày 2026-12-26. ADR mới bắt đầu ở "Đề xuất". Viết ADR mới theo [mẫu](template.md).
