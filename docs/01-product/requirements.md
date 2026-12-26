# Đặc tả yêu cầu (SRS)

Mức ưu tiên: **M** (bắt buộc), **S** (nên có), **C** (có thì tốt). Cột GĐ là giai đoạn trong [lộ trình](../07-planning/roadmap.md).

## Yêu cầu chức năng

### Tài khoản và xác thực

| ID | Yêu cầu | Ưu tiên | GĐ |
|---|---|---|---|
| FR-ID-01 | Đăng ký bằng số điện thoại, email và mật khẩu; số điện thoại và email là duy nhất trong các tài khoản đã xác minh | M | 2 |
| FR-ID-02 | Đăng nhập, làm mới token, đăng xuất | M | 2 |
| FR-ID-03 | Đặt và đổi PIN 6 số; **cả hai** đều phải nhập lại mật khẩu | M | 2 |
| FR-ID-04 | Sai PIN 5 lần liên tiếp thì khóa PIN 30 phút, kể cả khi các lần thử được gửi song song | M | 2 |
| FR-ID-05 | Nộp KYC giả lập; `OPS` duyệt để nâng từ mức 0 lên mức 1 | M | 2 |
| FR-ID-06 | Tìm người nhận theo số điện thoại, chỉ trả về tên đã che; chỉ tìm được số đã xác minh | M | 2 |
| FR-ID-07 | Xác minh số điện thoại bằng OTP giả lập trước khi tài khoản được kích hoạt | M | 2 |
| FR-ID-08 | Sai mật khẩu 10 lần trong 15 phút thì khóa đăng nhập 15 phút, không phụ thuộc Redis | M | 2 |

### Ví và chuyển tiền

| ID | Yêu cầu | Ưu tiên | GĐ |
|---|---|---|---|
| FR-WA-01 | Tạo ví VND cho người dùng; tạo lặp không sinh ví thứ hai | M | 1 |
| FR-WA-02 | Xem số dư khả dụng và số dư đang giữ của ví mình | M | 1 |
| FR-WA-03 | Chuyển tiền nguyên khối: hoặc cả hai ví thay đổi, hoặc không ví nào | M | 1 |
| FR-WA-04 | Từ chối khi thiếu số dư, vượt hạn mức, ví không hoạt động hoặc tự chuyển cho mình | M | 1 |
| FR-WA-05 | Gửi lại cùng khóa idempotency và nội dung trả về kết quả cũ, không chuyển lần hai | M | 1 |
| FR-WA-06 | Xem lịch sử giao dịch, phân trang bằng cursor | M | 1 |
| FR-WA-07 | Chuyển tiền phải có token step-up khớp người nhận, số tiền và tiền tệ | M | 2 |
| FR-WA-08 | Chuyển tiền yêu cầu KYC mức 1 | M | 2 |
| FR-WA-09 | `OPS` đóng băng/mở băng ví kèm lý do | M | 2 |
| FR-WA-10 | `ADMIN` đảo toàn bộ một lệnh chuyển, tối đa một lần, kèm lý do | S | 2 |

### Nạp và rút

| ID | Yêu cầu | Ưu tiên | GĐ |
|---|---|---|---|
| FR-PA-01 | Tạo lệnh nạp và nhận đường dẫn thanh toán | M | 4 |
| FR-PA-02 | Chỉ cộng tiền khi cổng xác nhận đã thanh toán, đúng số tiền và tiền tệ | M | 4 |
| FR-PA-03 | Webhook gửi lặp hoặc sai thứ tự không làm cộng tiền hai lần | M | 4 |
| FR-PA-04 | Rút tiền: giữ tiền trước, sau đó chốt hoặc trả lại theo kết quả của cổng | M | 4 |
| FR-PA-05 | Kết quả chưa rõ thì giữ trạng thái đang xử lý, không tự coi là thất bại | M | 4 |
| FR-PA-06 | Rút tiền yêu cầu KYC mức 1 và token step-up | M | 4 |
| FR-PA-07 | Đối soát hằng ngày với báo cáo của cổng và ghi lại mọi sai lệch | M | 4 |
| FR-PA-08 | Nạp sai số tiền: lưu số yêu cầu và số thực nhận; `OPS` chọn cộng số thực nhận hoặc hoàn tiền, có mã tham chiếu của cổng | M | 4 |
| FR-PA-09 | Kết quả của cổng mâu thuẫn với lệnh đã kết thúc phải mở hồ sơ sai lệch và cảnh báo, không tự đổi số dư | M | 4 |

### Thông báo

| ID | Yêu cầu | Ưu tiên | GĐ |
|---|---|---|---|
| FR-NO-01 | Thông báo khi chuyển, nhận, nạp thành công, rút thành công hoặc thất bại | M | 3 |
| FR-NO-02 | Mỗi event chỉ tạo một thông báo cho mỗi người nhận và kênh | M | 3 |
| FR-NO-03 | Lỗi gửi thông báo không ảnh hưởng giao dịch tiền | M | 3 |
| FR-NO-04 | Thông báo khi giao dịch bị đảo, ví bị đóng/mở băng, mức KYC thay đổi | S | 3 |

## Quy tắc nghiệp vụ

Các giá trị dưới đây là cấu hình, có thể đổi mà không sửa code. Ngày được tính theo múi giờ `Asia/Ho_Chi_Minh`.

| ID | Quy tắc | Giá trị mặc định |
|---|---|---|
| BR-01 | Chuyển tiền tối thiểu / tối đa mỗi lệnh | 1.000 / 20.000.000 VND |
| BR-02 | Tổng chuyển đi mỗi ngày mỗi ví | 50.000.000 VND |
| BR-03 | Nạp tối thiểu / tối đa mỗi lệnh | 10.000 / 20.000.000 VND |
| BR-04 | Rút tối thiểu / tối đa mỗi lệnh | 50.000 / 20.000.000 VND |
| BR-05 | Tổng rút mỗi ngày mỗi ví, không tính khoản giữ bị từ chối hoặc đã trả lại | 50.000.000 VND |
| BR-06 | Lệnh nạp hết hạn nếu chưa thanh toán sau | 15 phút |
| BR-10 | OTP có hiệu lực / số lần thử tối đa / chờ giữa hai lần gửi | 5 phút / 5 lần / 60 giây |
| BR-11 | Đăng ký chưa xác minh bị xóa sau | 24 giờ |
| BR-12 | Không gửi thông báo cho event cũ hơn | 24 giờ |
| BR-13 | Độ dài mật khẩu tối thiểu / tối đa | 15 / 128 ký tự |

- **BR-07:** ví `FROZEN` không được chuyển đi, nhận chuyển khoản hay tạo khoản giữ mới. Khoản nạp đã thanh toán và việc kết thúc khoản giữ cũ vẫn được xử lý, vì tiền thật đã di chuyển.
- **BR-08:** đảo giao dịch bị từ chối nếu người nhận không đủ số dư khả dụng. Hệ thống không để số dư âm. Đảo giao dịch được phép trên ví `FROZEN`.
- **BR-09:** lệnh chuyển đã đảo vẫn tính vào tổng chuyển trong ngày, để tránh lách hạn mức.
- **BR-13:** theo NIST SP 800-63B bản 4, vì đăng nhập chỉ có một yếu tố. Không ép chữ hoa, số, ký tự đặc biệt và không bắt đổi định kỳ; thay vào đó từ chối mật khẩu nằm trong danh sách phổ biến hoặc đã lộ. Nếu sau này có MFA, mức tối thiểu có thể giảm còn 8.

## Yêu cầu phi chức năng

| ID | Nhóm | Mục tiêu | Cách kiểm chứng |
|---|---|---|---|
| NFR-01 | Đúng đắn | Không vi phạm [bất biến](../02-architecture/data-model.md#bất-biến) nào | Test đồng thời, job kiểm tra |
| NFR-02 | Hiệu năng | Chuyển tiền p95 < 200 ms ở 200 TPS, các cặp ví phân tán | Load test, ghi rõ cấu hình máy |
| NFR-03 | Hiệu năng | Đọc số dư p95 < 100 ms ở 500 RPS | Load test |
| NFR-04 | Bền vững | Giao dịch đã trả thành công không mất khi tiến trình service chết | Test kill tiến trình |
| NFR-05 | Độ trễ event | 99% event được publish trong 5 giây khi Kafka bình thường | Metric outbox |
| NFR-06 | Chịu lỗi | Kafka hoặc notification ngừng thì chuyển tiền vẫn chạy | Test tắt thành phần |
| NFR-07 | Bảo mật | Không có lỗ hổng Critical/High đã biết và đã có bản vá trong dependency | Quét trong CI |
| NFR-08 | Quan sát | Truy vết được một giao dịch qua mọi service bằng `traceId` | Kiểm tra trên môi trường local |
| NFR-09 | Khởi động | Chạy toàn bộ hệ thống local bằng một lệnh | Làm theo tài liệu trên máy sạch |

Mục tiêu hiệu năng là giả định ban đầu và sẽ được chỉnh sau lần đo đầu tiên. Số TPS trên một cặp ví thấp hơn nhiều vì các lệnh phải chờ khóa của nhau; đó là chủ đích.
