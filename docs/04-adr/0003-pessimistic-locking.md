# ADR-0003: Khóa bi quan theo thứ tự

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Hai lệnh đồng thời trên một ví có thể cùng đọc số dư cũ và chi quá số tiền. Hạn mức ngày cũng gặp vấn đề tương tự.

## Quyết định

Dùng `READ COMMITTED` và `SELECT ... FOR UPDATE` trên ví, theo `id` tăng dần. Đọc số dư và hạn mức sau khi có khóa. Đặt `lock_timeout` 3 giây. Ràng buộc `CHECK` là lớp bảo vệ cuối.

## Phương án khác

- **Khóa lạc quan (`@Version`):** ít giữ khóa hơn, nhưng ví nhiều giao dịch sẽ xung đột và phải chạy lại liên tục.
- **`UPDATE ... WHERE balance >= amount`:** rất gọn cho kiểm tra số dư, nhưng hạn mức và trạng thái vẫn cần khóa.
- **`SERIALIZABLE`:** đúng, nhưng phải xử lý chạy lại ở mọi nơi và khó dự đoán khi tải cao.
- **Khóa Redis:** thêm một hệ thống có thể mất khóa khi failover, trong khi DB đã làm được việc này.

## Hệ quả

- Được: dễ lập luận về tính đúng, không cần chạy lại do xung đột.
- Mất: giao dịch trên cùng một ví chạy tuần tự. Ví nhận tiền rất nhiều sẽ là điểm nóng.
- Xem lại khi: có ví merchant nhận tiền với tần suất cao.
