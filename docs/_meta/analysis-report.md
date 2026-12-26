# Báo cáo review trước khi implement

- **Ngày:** 2026-12-26
- **Phạm vi:** 31 file Markdown của dự án, chưa có mã nguồn
- **Cách làm:** skill `docs.analyze`, đọc chéo thiết kế, mô phỏng luồng chuyển tiền trên PostgreSQL 18
- Nội dung từ mục "Kết luận" trở đi mô tả tài liệu **trước khi sửa**

## Tình trạng xử lý (2026-12-26)

Cả 24 phát hiện đã được đưa vào tài liệu.

| Phát hiện | Sửa chính ở |
|---|---|
| D-01, D-02, D-03, D-15, D-23 | [flows.md](../02-architecture/flows.md), [ADR-0005](../04-adr/0005-transactional-outbox.md), [ADR-0006](../04-adr/0006-withdrawal-saga.md), [runbook](../06-operations/runbook.md) |
| D-04, D-05 | [requirements.md](../01-product/requirements.md), [security.md](../02-architecture/security.md) |
| D-06, D-07, D-08, D-13, D-18, D-24 | [data-model.md](../02-architecture/data-model.md) |
| D-09, D-20, D-21 | [conventions.md](../03-api/conventions.md), [endpoints.md](../03-api/endpoints.md), [ADR-0004](../04-adr/0004-idempotency-in-database.md) |
| D-10 | [coding-standards.md](../05-engineering/coding-standards.md), [flows.md](../02-architecture/flows.md) |
| D-11, D-12, D-17 | [security.md](../02-architecture/security.md) |
| D-14 | [ADR-0008](../04-adr/0008-technology-baseline.md) |
| D-16 | [roadmap.md](../07-planning/roadmap.md) |
| D-19, D-22 | [events.md](../03-api/events.md), [requirements.md](../01-product/requirements.md) |

Đã chạy lại trên PostgreSQL 18 với DDL mới: truy vấn kiểm tra bắt được giao dịch trộn tiền tệ (D-07) và khoản giữ lệch (D-08); yêu cầu giữ gửi lại sau khi nạp thêm tiền vẫn bị từ chối (D-01). Các điểm còn lại mới sửa trên thiết kế, sẽ được chứng minh bằng T-15 đến T-19 khi có code.

**Còn mở:** Q-07, cách tạo giao dịch bù khi có sai lệch, cần chốt trước khi kết thúc giai đoạn 4.

## Kết luận

**Lõi chuyển tiền đứng vững. Có 5 lỗi thiết kế mức cao, đều nằm ở giai đoạn 2 và 4.** Giai đoạn 1 có thể bắt đầu sau khi sửa 5 điểm nhỏ: D-06, D-07, D-10, D-18, D-21.

| Mức | Số lượng | Nghĩa |
|---|---:|---|
| Cao | 5 | Có thể mất tiền, giữ tiền sai hoặc chiếm quyền |
| Trung bình | 12 | Thiết kế thiếu hoặc mâu thuẫn, dễ code sai |
| Thấp | 7 | Nên làm rõ |

## Đã kiểm chứng bằng PostgreSQL

Một hàm SQL mô phỏng thứ tự khóa trong [flows.md](../02-architecture/flows.md#chuyển-tiền), chạy với 32 kết nối:

| Kịch bản | Kết quả |
|---|---|
| Chuyển ngẫu nhiên giữa 10 ví (T-01, T-02) | 14.680 lượt gọi, 0 deadlock, tổng tiền giữ nguyên 1.000.000, không ví âm |
| 3.200 request dùng chung 100 khóa (T-04) | Đúng 100 lệnh chuyển |
| 640 lệnh đồng thời, hạn mức chỉ đủ 20 (T-06) | Đúng 20 lệnh được nhận |
| `lock_timeout` khi chờ khóa idempotency trùng | Có tác dụng |
| Hai truy vấn kiểm tra sau các bài trên | 0 dòng sai lệch |

Đây là kiểm chứng thuật toán, không thay cho test của ứng dụng Java. Số đo tốc độ trong lúc mô phỏng không đại diện cho NFR-02.

## Mức cao

### D-01: Khoản giữ mồ côi do request đến muộn (GĐ 4)

Wallet không lưu lần giữ tiền bị từ chối. Kịch bản lỗi:

1. Payment gửi yêu cầu giữ, bị timeout; request vẫn còn trên đường.
2. Payment gọi lại, ví báo thiếu số dư, lệnh thành `REJECTED`.
3. Người dùng nạp thêm tiền, rồi request đầu tiên tới và giữ tiền thành công.

Lệnh rút đã kết thúc nên không ai chốt hoặc trả khoản giữ. RB-05 cũng không có trường hợp này.

**Đề xuất:** thêm trạng thái `REJECTED` cho `holds` và lưu theo `payment_id`, để mỗi `paymentId` chỉ có một câu trả lời cuối cùng.

### D-02: Cổng báo thành công sau khi đã trả tiền (GĐ 4)

Trạng thái `FAILED` của lệnh rút không có lối ra. Nếu cổng đổi kết quả từ thất bại sang thành công, hoặc `OPS` kết luận nhầm, người dùng nhận tiền hai lần mà hệ thống không phản ứng. RB-06 lại hướng dẫn "để worker xử lý", trong khi worker bỏ qua lệnh đã kết thúc.

**Đề xuất:** lưu mọi kết quả đến muộn, mâu thuẫn thì mở hồ sơ sai lệch và cảnh báo khẩn. Không tự trừ tiền. Sửa RB-06.

### D-03: Nạp sai số tiền thiếu dữ liệu và hạch toán (GĐ 4)

- Tài liệu nói cộng theo số cổng thực nhận, nhưng không có cột lưu số đó và event chỉ có một `amount`.
- `OPS` từ chối thì lệnh thành `FAILED`, trong khi tiền đã nằm ở cổng. Không nơi nào ghi việc hoàn lại.

**Đề xuất:** tách `requested_amount` và `received_amount`; thêm trạng thái hoàn tiền kèm mã tham chiếu của cổng.

### D-04: Không xác minh số điện thoại (GĐ 2)

FR-ID-01 không yêu cầu xác minh, trong khi FR-ID-06 dùng số điện thoại để tìm người nhận. Ai đó có thể đăng ký số của người khác và nhận tiền gửi nhầm.

**Đề xuất:** thêm OTP giả lập; chỉ số đã xác minh mới tìm được.

### D-05: Đặt PIN lần đầu không cần mật khẩu (GĐ 2)

FR-ID-03 chỉ đòi mật khẩu khi **đổi** PIN. Kẻ lấy được access token của người chưa có PIN có thể tự đặt PIN rồi chuyển tiền, làm mất tác dụng của step-up.

**Đề xuất:** luôn yêu cầu mật khẩu khi đặt hoặc đổi PIN.

## Mức trung bình

| ID | Phát hiện | Đề xuất | GĐ |
|---|---|---|---|
| D-06 | [events.md](../03-api/events.md) yêu cầu lưu `traceparent` cùng outbox, nhưng DDL không có cột | Thêm cột `headers JSONB` | 1 |
| D-07 | Truy vấn INV-1 không phát hiện giao dịch trộn tiền tệ. **Đã tái hiện:** nợ 5 USD, có 5 VND vẫn trả 0 dòng | Kiểm tra tiền tệ trong cả truy vấn lẫn trigger | 1 |
| D-08 | Không đối chiếu `holds` với `held_balance`. **Đã tái hiện:** khoản giữ `ACTIVE` 500 trên ví đang giữ 0 không bị phát hiện | Thêm truy vấn thứ ba | 4 |
| D-09 | Quy ước nói gửi lại nhận đúng body cũ, nhưng nạp và rút lưu khóa trước khi có `paymentUrl` hay kết quả | Với nạp/rút, trả trạng thái hiện tại của lệnh đã tạo; bổ sung ADR-0004 | 4 |
| D-10 | Nếu JPA đã nạp ví trước khi khóa, truy vấn khóa có thể trả entity cũ trong persistence context, dẫn tới dùng số dư cũ | Quy định: khóa là lần đọc ví đầu tiên trong transaction, hoặc dùng SQL trả projection; có test riêng | 1 |
| D-11 | Bộ đếm sai PIN có thể bị rollback cùng exception, hoặc bị vượt qua bằng nhiều request song song | Tăng bộ đếm nguyên tử, commit độc lập; test 50 lần thử đồng thời | 2 |
| D-12 | Redis hỏng thì rate limit mở, mà đăng nhập không có khóa trong DB: có thể dò mật khẩu không giới hạn | Khóa đăng nhập trong DB như PIN | 2 |
| D-13 | Tài liệu bảo mật hứa có audit, nhưng duyệt KYC và kết luận thanh toán không có bảng lưu | Thêm bảng audit chỉ thêm | 2, 4 |
| D-14 | Gateway bản WebMVC giới hạn tốc độ bằng Bucket4j theo tài liệu Spring, chưa được nhắc trong thiết kế | Thêm Bucket4j với Redis vào ADR-0008, kiểm chứng khi dựng gateway | 2 |
| D-15 | Lệnh nạp ở `CREATED` không có lối thoát nếu cổng không bao giờ trả lời | Thêm chuyển sang `EXPIRED` | 4 |
| D-16 | Giai đoạn 2 chưa có Kafka và tài liệu không nói ai gọi API tạo ví | Ghi rõ: script hoặc test gọi; chuyển sang event ở giai đoạn 3 | 2 |
| D-17 | Không nói gì về việc bảo vệ `/actuator` | Tách cổng quản trị, chỉ mở `health` và `prometheus` | 1–2 |

## Mức thấp

| ID | Phát hiện | GĐ |
|---|---|---|
| D-18 | Không ghi phiên bản PostgreSQL. `UNIQUE NULLS NOT DISTINCT` cần từ bản 15 | 1 |
| D-19 | Outbox tích lũy từ giai đoạn 1; bật publisher ở giai đoạn 3 có thể gửi thông báo cho giao dịch rất cũ | 3 |
| D-20 | Sai PIN trả 401, nhiều client sẽ hiểu là token hết hạn và tự làm mới. Nên dùng 403 với mã riêng | 2 |
| D-21 | Thiếu response mẫu cho lịch sử ví, lệnh nạp và lệnh rút | 1, 4 |
| D-22 | Event đóng băng ví, đổi KYC, đảo giao dịch gửi tới notification nhưng không có yêu cầu FR-NO tương ứng | 3 |
| D-23 | Advisory lock gắn với kết nối; cần nói rõ publisher giữ một kết nối riêng ngoài pool | 3 |
| D-24 | Job kiểm tra mỗi giờ quét toàn bộ bút toán, sẽ chậm dần. Về sau cần kiểm tra tăng dần theo mốc | 5 |

## Chất lượng tài liệu

| Kiểm tra | Kết quả |
|---|---|
| Điểm trung bình từ `validate_docs.py` | 94,2/100 trên 29 file trong `docs/` |
| Link và anchor nội bộ | 0 lỗi |
| Placeholder | 0 |
| Sơ đồ Mermaid | 7/7 đúng cú pháp |

Script báo một link hỏng tới `CONTRIBUTING.md`. Đây là báo sai, vì script chạy trên bản sao chỉ có `docs/`. Cảnh báo còn lại chủ yếu là thiếu YAML frontmatter, không cần cho dự án này.

Điểm này đo **hình thức**, không đo độ đúng của thiết kế: tài liệu đạt 94 điểm vẫn có 5 lỗi mức cao.

### Độ phủ Diátaxis

Phân loại bằng cách đọc, vì script không nhận diện được nội dung tiếng Việt.

| Loại | Hiện có | Nhận xét |
|---|---|---|
| Reference | SRS, dữ liệu, API, event, thuật ngữ | Tốt, thiếu D-21 |
| Explanation | Kiến trúc, luồng, bảo mật, 8 ADR | Tốt |
| How-to | CONTRIBUTING, development, runbook | Một phần; lệnh chưa chạy thử được |
| Tutorial | Chưa có | Hợp lý lúc này; viết sau giai đoạn 1 |

### Hành trình người đọc

| Người đọc | Kết quả |
|---|---|
| Người mới tìm hiểu dự án | Đủ |
| Người bắt đầu code giai đoạn 1 | Đủ sau khi sửa 5 điểm chặn |
| Người tích hợp API nạp/rút | Chưa đủ: D-09, D-21 |
| Người vận hành | Khung đã có, chưa diễn tập |

## Thứ tự xử lý đề xuất

1. **Trước khi code:** D-06, D-07, D-10, D-18, D-21 (phần lịch sử ví).
2. **Sửa tài liệu cùng đợt:** D-01 đến D-05, vì chúng đổi yêu cầu và máy trạng thái.
3. **Trước giai đoạn tương ứng:** các mục còn lại.
