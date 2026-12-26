# Tầm nhìn và phạm vi

## Mục tiêu

Xây dựng một ví điện tử mà số tiền luôn đúng và giải thích được, kể cả khi request bị gửi lặp, service chết giữa chừng, message bị giao trùng hoặc cổng thanh toán không trả lời.

Dự án cũng là nơi thực hành nghiêm túc các kỹ thuật backend: sổ cái kép, xử lý đồng thời, idempotency, outbox, saga, đối soát và quan sát hệ thống.

## Người dùng

| Vai trò | Nhu cầu |
|---|---|
| Người dùng cuối (`USER`) | Nạp, rút, chuyển tiền, xem số dư và lịch sử |
| Nhân viên vận hành (`OPS`) | Tra cứu giao dịch, đóng băng ví, xử lý giao dịch treo |
| Quản trị viên (`ADMIN`) | Quyền của `OPS`, thêm quyền đảo giao dịch |

## Trong phạm vi v1

- Đăng ký, xác minh số điện thoại bằng OTP giả lập, đăng nhập, PIN giao dịch, KYC giả lập
- Mỗi người dùng một ví VND
- Nạp và rút qua cổng thanh toán giả lập
- Chuyển tiền nội bộ giữa hai người dùng
- Lịch sử giao dịch, thông báo
- Đóng băng ví, đảo giao dịch, đối soát

## Ngoài phạm vi v1

- Tiền thật, cổng thanh toán production, eKYC thật
- Đa tiền tệ và quy đổi (schema có sẵn mã tiền tệ để mở rộng)
- Thanh toán merchant, QR, hóa đơn, ví trả sau, lãi suất
- Phí giao dịch
- Ứng dụng web/mobile
- Triển khai đa vùng

## Tiêu chí thành công

1. Bộ test đồng thời và test lỗi chứng minh không mất tiền, không tạo thêm tiền.
2. Mọi thay đổi số dư truy ngược được về bút toán và yêu cầu gốc.
3. Giao dịch treo được hệ thống tự phát hiện và xử lý hoặc cảnh báo.
4. Người mới clone repo có thể chạy hệ thống chỉ bằng tài liệu.

## Lưu ý pháp lý

Cung ứng dịch vụ ví điện tử ở Việt Nam là hoạt động cần được Ngân hàng Nhà nước cấp phép. Các hạn mức và mức KYC trong tài liệu là giả định kỹ thuật, không phải diễn giải quy định pháp luật. Muốn vận hành thật thì phải làm việc với chuyên gia pháp lý trước.
