# Chiến lược kiểm thử

Rủi ro lớn nhất nằm ở đồng thời, transaction và lỗi giữa chừng. Mock không phát hiện được các lỗi này, nên phần lớn công sức đặt vào integration test với PostgreSQL và Kafka thật.

## Các tầng

| Tầng | Phạm vi | Công cụ | Chạy khi |
|---|---|---|---|
| Unit | `domain`: Money, bút toán, chuyển trạng thái | JUnit, AssertJ | Mọi lần build |
| Kiến trúc | Chiều phụ thuộc giữa package | ArchUnit | Mọi lần build |
| Integration | Use case, SQL, API, outbox | Testcontainers | Mọi PR |
| Contract | REST nội bộ, event | JSON mẫu dùng chung, WireMock | Mọi PR |
| E2E | Vài luồng chính qua gateway | Docker Compose | Merge vào `main` |
| Tải | NFR-02, NFR-03 | k6 | Thủ công, cuối giai đoạn |

Không dùng H2 thay PostgreSQL: khóa, `ON CONFLICT`, deferred trigger và `SKIP LOCKED` hoạt động khác hoặc không có.

## Test bắt buộc cho tiền

Mỗi test kết thúc bằng việc chạy ba [truy vấn kiểm tra](../02-architecture/data-model.md#truy-vấn-kiểm-tra) và so tổng số dư.

| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| T-01 | 1.000 lệnh chuyển đồng thời, ngẫu nhiên giữa 10 ví | Tổng tiền không đổi, không ví âm |
| T-02 | A → B và B → A đồng thời, lặp nhiều lần | Không có deadlock |
| T-03 | Ví có 100.000, gửi đồng thời 20 lệnh 10.000 với khóa khác nhau | Đúng 10 lệnh thành công |
| T-04 | 50 request đồng thời cùng khóa, cùng nội dung | Một lệnh chuyển, 50 response giống nhau |
| T-05 | Cùng khóa, khác số tiền | 422, không đổi số dư |
| T-06 | Nhiều lệnh đồng thời gần chạm hạn mức ngày | Tổng không vượt hạn mức |
| T-07 | Lỗi được cài vào sau từng bước ghi | Rollback toàn bộ, gồm khóa và outbox |
| T-08 | `UPDATE`/`DELETE` bút toán, hoặc chèn giao dịch lệch | DB từ chối |
| T-09 | Kafka tắt khi chuyển tiền, sau đó bật lại | Chuyển thành công, event được gửi sau |
| T-10 | Publisher chết sau khi gửi, trước khi đánh dấu | Event trùng, consumer chỉ xử lý một lần |
| T-11 | Webhook gửi 10 lần, và sai thứ tự | Cộng tiền một lần |
| T-12 | Cổng timeout nhưng thực tế đã chi | Giữ `PROCESSING`, sau đó chốt, không trả lại |
| T-13 | Kill `payment-service` ở mỗi trạng thái của saga | Khởi động lại thì đi tới trạng thái cuối đúng |
| T-14 | Chốt và trả cùng một khoản giữ đồng thời | Đúng một thao tác thành công |
| T-15 | Cổng báo thành công sau khi lệnh rút đã `FAILED`, và ngược lại với `COMPLETED` | Một hồ sơ sai lệch, số dư không đổi |
| T-16 | Yêu cầu giữ bị từ chối; nạp thêm tiền; gửi lại cùng `paymentId` | Vẫn bị từ chối, không có khoản giữ |
| T-17 | Transaction A chờ khóa ví trong khi B đổi số dư và commit | A dùng số dư mới |
| T-18 | 50 lần nhập PIN sai đồng thời | Đúng 5 lần được so PIN, còn lại `PIN_LOCKED`; bộ đếm không mất |
| T-19 | Cổng thu khác số tiền yêu cầu; thử cả cộng tiền và hoàn tiền | Cộng đúng `receivedAmount`, hoặc `REFUNDED` và số dư không đổi |

T-01 đến T-08 và T-17 thuộc giai đoạn 1, T-18 thuộc giai đoạn 2, T-09 và T-10 thuộc giai đoạn 3, còn lại thuộc giai đoạn 4.

Với T-01, hạn mức ngày được cấu hình đủ cao để không ảnh hưởng, và lệnh bị từ chối vì thiếu số dư là kết quả hợp lệ. Lỗi 5xx thì không.

## Test bảo mật

Mỗi endpoint có test cho: không token, sai vai trò, tài nguyên của người khác. Thao tác tiền có thêm test step-up token hết hạn, đã dùng và sai nội dung.

Identity có thêm test cho: đặt PIN lần đầu thiếu mật khẩu, tìm người nhận chưa xác minh, khóa đăng nhập khi Redis tắt. Mỗi service có test xác nhận cổng ứng dụng không phục vụ `/actuator`.

## Quy tắc

- Test không phụ thuộc thứ tự chạy và không dùng `Thread.sleep`; chờ bằng Awaitility, đồng bộ luồng bằng latch hoặc barrier.
- Test đồng thời cho các luồng xuất phát cùng lúc và gọi `Future.get()` cho **mọi** tác vụ. Bỏ qua bước này thì lỗi trong luồng con biến mất và test vẫn xanh.
- Test lỗi kiểm tra cả trạng thái sau đó: số dư, bút toán, outbox không đổi. Chỉ kiểm tra có exception là chưa đủ.
- Test đồng thời không đặt `@Transactional` ở lớp test, vì dữ liệu phải commit thật.
- Sửa bug thì viết test tái hiện trước.
- Coverage dùng để tìm chỗ chưa được test. Ngưỡng CI: 90% nhánh cho package `domain`; các phần khác chỉ báo cáo.
- Độ phủ không nói lên test có kiểm tra gì không. Cuối giai đoạn 1 chạy PIT cho `domain`; đột biến còn sống thì thêm test hoặc ghi lý do.
- Test chập chờn được coi là bug, không chạy lại cho qua.

## Load test

- Dùng mô hình mở: k6 `ramping-arrival-rate` gửi theo tốc độ đặt trước. Nếu chỉ cố định số người dùng ảo, hệ thống chậm thì tải tự giảm và kết quả đẹp giả.
- `dropped_iterations` phải bằng 0, nếu không máy bắn tải chưa đạt mức yêu cầu và kết quả không dùng được.
- Từ chối nghiệp vụ có chủ đích không tính là lỗi; 5xx và timeout thì có.
- Chạy hai kịch bản: ví phân tán và nhiều lệnh dồn vào một ví.
- Sau mỗi lần chạy, ba truy vấn kiểm tra phải trả 0 dòng. Nhanh mà sai tiền là không đạt.
