# ADR-0005: Outbox với polling publisher

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Commit DB rồi gửi Kafka có thể mất event nếu service chết ở giữa. Gửi trước rồi commit có thể phát event cho giao dịch không tồn tại.

## Quyết định

Ghi event vào `outbox_events` cùng transaction nghiệp vụ. Một publisher trong mỗi service đọc bảng và gửi Kafka; publisher được chọn bằng advisory lock mức session trên một kết nối riêng ngoài pool. Không đi qua PgBouncer ở chế độ transaction pooling vì chế độ đó làm mất ý nghĩa của khóa session. Consumer khử trùng bằng `inbox_events`.

## Phương án khác

- **Debezium CDC:** độ trễ thấp hơn, nhưng phải vận hành Kafka Connect và replication slot.
- **Transaction của Kafka:** không bao trùm được transaction PostgreSQL.

## Hệ quả

- Được: không mất event, ít hạ tầng, dễ debug bằng SQL.
- Mất: có độ trễ polling, có thể gửi trùng, bảng outbox cần dọn.
- Xem lại khi: không đạt NFR-05 dù đã tăng kích thước lô.
