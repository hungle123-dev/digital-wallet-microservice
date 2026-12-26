# ADR-0004: Idempotency trong PostgreSQL

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Client mất phản hồi sẽ gửi lại. Hệ thống phải biết lệnh đã thực hiện hay chưa, kể cả khi service chết ngay sau commit.

## Quyết định

Lưu khóa idempotency trong cùng DB và cùng transaction với thay đổi tiền, bảo vệ bằng primary key. Chỉ lưu kết quả thành công.

Phạm vi theo loại thao tác:

- **Chuyển tiền:** lưu và trả lại nguyên response đầu tiên.
- **Nạp, rút:** khóa được lưu cùng transaction tạo lệnh, trước khi gọi cổng, nên chưa có kết quả để lưu. Khóa trỏ tới lệnh qua `resource_id`; gửi lại thì đọc trạng thái hiện tại. `payment_db.idempotency_keys` không có cột `response_body`.
- **Giữ tiền (API nội bộ):** lưu cả lời từ chối theo `payment_id`, vì bên gọi là saga và cần đúng một câu trả lời cuối cùng.

## Phương án khác

- **Redis `SETNX`:** nhanh, nhưng không nguyên khối với DB. Service chết giữa hai bước sẽ để lại khóa mà không có giao dịch, hoặc ngược lại.
- **Lưu cả kết quả bị từ chối:** trả lời nhất quán hơn, nhưng cần transaction riêng. Người dùng thiếu tiền rồi nạp thêm sẽ phải đổi khóa mới gửi lại được.

## Hệ quả

- Được: khóa và giao dịch luôn cùng tồn tại hoặc cùng không.
- Mất: thêm một lần ghi; request trùng phải chờ request đầu tiên; cần dọn khóa quá 30 ngày.
