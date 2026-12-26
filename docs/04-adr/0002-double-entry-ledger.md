# ADR-0002: Sổ cái kép chỉ thêm, kèm số dư lưu sẵn

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Chỉ có cột số dư thì không giải thích được tiền đến từ đâu và không phát hiện được lỗi. Chỉ có bút toán thì đọc số dư phải cộng toàn bộ lịch sử.

## Quyết định

Mọi thay đổi tiền ghi bút toán kép không sửa, không xóa. `wallets` lưu sẵn số dư, cập nhật trong cùng transaction. Bút toán là nguồn sự thật; số dư lưu sẵn là bản dẫn xuất được kiểm tra định kỳ. Khoản giữ cũng là bút toán giữa hai tài khoản của cùng ví.

Tài khoản hệ thống không lưu số dư để tránh tranh chấp khóa.

## Phương án khác

- **Chỉ cập nhật số dư và ghi log:** log có thể lệch mà không ràng buộc nào phát hiện.
- **Event sourcing toàn phần:** cũng truy vết được, nhưng tăng độ phức tạp ở snapshot, phiên bản event và truy vấn mà bài toán chưa cần.

## Hệ quả

- Được: truy vết đầy đủ, tự kiểm tra được.
- Mất: ghi nhiều dòng hơn; bảng bút toán tăng mãi.
- Xem lại khi: kích thước bảng làm chậm truy vấn, lúc đó cân nhắc partition theo thời gian.
