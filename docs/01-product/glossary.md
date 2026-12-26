# Thuật ngữ

Dùng đúng các tên này trong code, API và tài liệu.

| Thuật ngữ | Tên trong code | Ý nghĩa |
|---|---|---|
| Ví | `Wallet` | Nơi giữ tiền của một người dùng theo một loại tiền tệ |
| Số dư khả dụng | `availableBalance` | Tiền có thể dùng ngay |
| Số dư đang giữ | `heldBalance` | Tiền đã khóa cho lệnh rút chưa kết thúc |
| Tài khoản sổ cái | `LedgerAccount` | Đơn vị hạch toán. Mỗi ví có hai tài khoản: khả dụng và đang giữ |
| Giao dịch sổ cái | `LedgerTransaction` | Nhóm bút toán cân bằng, được ghi nguyên khối |
| Bút toán | `LedgerEntry` | Một dòng ghi nợ (debit) hoặc ghi có (credit) |
| Chuyển tiền | `Transfer` | Lệnh chuyển giữa hai ví |
| Khoản giữ | `Hold` | Phần tiền khóa lại, về sau được chốt hoặc trả |
| Chốt | `capture` | Xác nhận khoản giữ đã rời hệ thống |
| Trả lại | `release` | Đưa khoản giữ về số dư khả dụng |
| Nạp tiền | `Topup` | Tiền từ cổng thanh toán vào ví |
| Rút tiền | `Withdrawal` | Tiền từ ví ra tài khoản ngân hàng |
| Đảo giao dịch | `Reversal` | Giao dịch mới có bút toán ngược với giao dịch gốc |
| Đối soát | `Reconciliation` | So khớp dữ liệu nội bộ với nhau và với cổng thanh toán |
| Hồ sơ sai lệch | `Discrepancy` | Mâu thuẫn cần người xử lý, ví dụ cổng báo thành công sau khi lệnh rút đã `FAILED` |
| Số tiền thực nhận | `receivedAmount` | Số tiền cổng xác nhận đã thu, có thể khác số yêu cầu |
| Khóa idempotency | `Idempotency-Key` | Mã do client tạo cho một ý định, giúp gửi lại an toàn |
| Mã xác minh | `Otp` | Mã dùng một lần để chứng minh quyền sở hữu số điện thoại |
| Xác thực tăng cường | `step-up` | Nhập PIN để lấy token dùng cho đúng một giao dịch |
| Outbox | `OutboxEvent` | Event lưu cùng transaction với dữ liệu nghiệp vụ, gửi đi sau |
