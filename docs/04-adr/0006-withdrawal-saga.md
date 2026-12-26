# ADR-0006: Saga điều phối cho rút tiền

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Rút tiền liên quan tới `wallet-service` và cổng thanh toán bên ngoài. Không có transaction chung, và cổng có thể timeout dù đã chi tiền.

## Quyết định

`payment-service` điều phối: giữ tiền, gọi cổng, rồi chốt hoặc trả lại. Trạng thái được lưu trước mỗi lời gọi mạng. Worker tiếp tục các lệnh dang dở. Lời gọi sang ví dùng REST vì bước sau cần kết quả của bước trước.

Kết quả không rõ thì chờ và hỏi lại, không bù trừ. Ví lưu cả lời từ chối giữ tiền để request đến muộn không tạo khoản giữ mồ côi. Kết quả của cổng mâu thuẫn với lệnh đã kết thúc thì mở hồ sơ sai lệch cho người xử lý, không tự đảo tiền.

## Phương án khác

- **Choreography qua Kafka:** luồng nằm rải rác ở nhiều service, khó theo dõi và khó xử lý lệnh treo.
- **Temporal hoặc Camunda:** mạnh và phù hợp khi có nhiều luồng, nhưng quá nặng cho một saga, đồng thời che mất phần dự án muốn thực hành.
- **Trừ tiền ngay rồi hoàn nếu lỗi:** người dùng không phân biệt được tiền đang xử lý với tiền đã mất.

## Hệ quả

- Được: một nơi duy nhất để xem trạng thái và phục hồi.
- Mất: payment phụ thuộc đồng bộ vào wallet; tiền có thể bị giữ lâu khi cổng không trả lời, nên cần cảnh báo và quy trình xử lý tay.
