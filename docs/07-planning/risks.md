# Rủi ro và câu hỏi mở

## Rủi ro

| ID | Rủi ro | Khả năng | Ảnh hưởng | Giảm thiểu |
|---|---|---|---|---|
| R-01 | Lỗi đồng thời làm sai số dư | Trung bình | Rất cao | T-01 đến T-08 và T-17, ràng buộc DB, job kiểm tra |
| R-02 | Phạm vi quá lớn, dự án dở dang | Cao | Cao | Mỗi giai đoạn tự có giá trị; giai đoạn 1 đủ để trình bày độc lập |
| R-03 | Thư viện chưa hỗ trợ Spring Boot 4 | Trung bình | Trung bình | Kiểm chứng ở WAL-01, có thể thay hoặc bỏ thư viện |
| R-04 | Máy local thiếu tài nguyên khi chạy đủ hệ thống | Trung bình | Trung bình | Compose profile, bật từng nhóm; một PostgreSQL chung |
| R-05 | Lỗi bảo mật trong identity tự xây | Trung bình | Cao | Dùng thư viện chuẩn, test tấn công, không dùng cho người thật |
| R-06 | Cổng thật khác cổng giả lập | Cao nếu tích hợp thật | Cao | Adapter riêng cho từng cổng, kiểm chứng giả định idempotency |
| R-07 | Tài liệu lệch với code | Cao | Trung bình | Mỗi thông tin một nguồn chuẩn, DoD yêu cầu cập nhật |

## Câu hỏi mở

Mỗi câu có mặc định đang dùng, nên không chặn giai đoạn 1.

| ID | Câu hỏi | Mặc định hiện tại | Cần chốt trước |
|---|---|---|---|
| Q-01 | Dự án dùng tiền thật hay chỉ học tập/portfolio? | Học tập/portfolio | Duyệt GĐ 0 |
| Q-02 | Hạn mức ở BR-01 đến BR-06 có phù hợp không? | Giữ như SRS | GĐ 1 |
| Q-03 | Có cần đổi, khôi phục mật khẩu và khôi phục PIN trong v1? Nếu có, đổi mật khẩu phải thu hồi mọi phiên | Không | GĐ 2 |
| Q-04 | Có tích hợp sandbox của VNPay hoặc MoMo? | Chỉ dùng cổng giả lập | GĐ 4 |
| Q-05 | Có triển khai lên cloud hoặc Kubernetes? | Chỉ Docker Compose | GĐ 5 |
| Q-06 | Đảo giao dịch có cần hai người duyệt? | Không, chỉ `ADMIN` kèm audit | GĐ 2 |
| Q-07 | Giao dịch bù khi có sai lệch: ai duyệt, và nếu ví không đủ số dư để thu hồi thì sao? | Chưa có API; chỉ đóng băng và ghi hồ sơ | Kết thúc GĐ 4 |
