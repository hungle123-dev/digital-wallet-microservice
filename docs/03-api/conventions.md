# Quy ước API

## Chung

- Đường dẫn công khai: `/v1/...`. Nội bộ: `/internal/v1/...`. Vận hành: `/admin/v1/...`.
- JSON `camelCase`, mã hóa UTF-8. ID là UUID. Thời gian theo ISO 8601 UTC, ví dụ `2026-12-26T07:00:00Z`.
- Số tiền là **số nguyên theo đơn vị nhỏ nhất**, luôn đi kèm tiền tệ:

```json
{ "amount": 50000, "currency": "VND" }
```

- `amount` phải là số nguyên JSON. `1000.9`, `1e3` và `"1000"` đều bị từ chối với 400, không làm tròn hay tự đổi kiểu.
- Dùng số thay vì chuỗi vì VND không có phần lẻ. Mọi số tiền và số dư phải nhỏ hơn 2^53 để client JavaScript đọc chính xác. Thêm loại tiền có giá trị lớn hơn thì phải xem lại.
- Giá trị enum có thể được bổ sung; client phải có nhánh xử lý cho giá trị lạ.
- Response của API có xác thực có `Cache-Control: no-store`. Đây là mặc định của Spring Security, không được tắt.

- Thêm trường mới là thay đổi tương thích; client phải bỏ qua trường lạ. Xóa, đổi tên, đổi kiểu hoặc đổi ý nghĩa thì cần phiên bản mới.
- Không đưa số điện thoại, email hay token vào URL.

## Header

| Header | Bắt buộc | Ý nghĩa |
|---|---|---|
| `Authorization: Bearer <token>` | Trừ đăng ký, xác minh OTP, đăng nhập, làm mới token, webhook | Access token hoặc service token |
| `Idempotency-Key` | `POST` tạo transfer, topup, withdrawal | 16–64 ký tự, nên dùng UUID; mỗi ý định một khóa |
| `X-Step-Up-Token` | Chuyển tiền (từ giai đoạn 2) và rút tiền | Token lấy sau khi nhập PIN |
| `traceparent` | Không | W3C Trace Context; gateway tạo nếu thiếu |

API nội bộ dùng khóa tự nhiên trong body hoặc đường dẫn (`paymentId`, `holdId`) thay cho `Idempotency-Key`.

## Idempotency

- Phạm vi của khóa: người dùng + loại thao tác.
- Cùng khóa, cùng nội dung: không tạo lệnh mới, kèm header `Idempotency-Replayed: true`.
  - **Chuyển tiền** xong ngay trong một request, nên trả đúng HTTP status và body như lần đầu.
  - **Nạp và rút** xử lý bất đồng bộ, nên trả cùng HTTP status với **trạng thái hiện tại** của lệnh đã tạo. Nhờ vậy client mất phản hồi vẫn lấy được `paymentUrl`.
- Cùng khóa, khác nội dung: 422 `IDEMPOTENCY_KEY_REUSED`.
- Yêu cầu bị từ chối không được lưu, nên gửi lại sẽ được đánh giá lại. Ngoại lệ là API nội bộ giữ tiền: lời từ chối được lưu theo `paymentId`.
- Khóa được giữ tối thiểu 30 ngày. Client không được gửi lại khóa cũ hơn thời hạn này.

Nội dung so sánh là SHA-256 của các trường nghiệp vụ đã chuẩn hóa, không tính token hay header khác.

## Phân trang

Dùng cursor: `GET /v1/wallets/me/entries?limit=20&cursor=...`. `limit` mặc định 20, tối đa 100. Cursor là chuỗi mờ, client không tự phân tích.

```json
{ "items": [], "nextCursor": null }
```

## Lỗi

Theo RFC 9457, `Content-Type: application/problem+json`:

```json
{
  "type": "https://digital-wallet.example/problems/insufficient-balance",
  "title": "Insufficient balance",
  "status": 422,
  "detail": "Số dư khả dụng không đủ để thực hiện giao dịch.",
  "code": "INSUFFICIENT_BALANCE",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736"
}
```

Client xử lý theo `code`, không theo `title` hay `detail`. `type` là mã định danh dạng URI sinh từ `code`, không cần mở được. Không dùng `about:blank`, vì RFC khi đó muốn `title` chỉ là tên của HTTP status. Lỗi kiểm tra dữ liệu có thêm mảng `errors` gồm `field` và `message`. Không trả stack trace hay chi tiết nội bộ.

| HTTP | `code` | Ý nghĩa | Gửi lại cùng khóa? |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | Dữ liệu sai định dạng hoặc thiếu trường, header | Không |
| 401 | `UNAUTHENTICATED` | Thiếu token, token sai hoặc hết hạn | Có, sau khi lấy token mới |
| 401 | `INVALID_CREDENTIALS` | Sai tài khoản hoặc mật khẩu, hoặc đăng nhập đang bị khóa | Không áp dụng |
| 403 | `FORBIDDEN` | Không đủ quyền | Không |
| 403 | `INVALID_PIN` | Sai PIN. Không dùng 401 để client không nhầm với token hết hạn | Không áp dụng |
| 403 | `PHONE_NOT_VERIFIED` | Đúng mật khẩu nhưng chưa xác minh số điện thoại | Không áp dụng |
| 403 | `STEP_UP_REQUIRED` | Token step-up thiếu, sai, hết hạn, đã dùng hoặc không khớp | Có, với step-up token mới |
| 403 | `KYC_REQUIRED` | Chưa đạt mức KYC | Có, sau khi nâng KYC |
| 404 | `RESOURCE_NOT_FOUND` | Không tồn tại hoặc không thuộc về bạn | Không |
| 405 | `METHOD_NOT_ALLOWED` | Đường dẫn không hỗ trợ phương thức này | Không |
| 406 | `NOT_ACCEPTABLE` | Không có định dạng phản hồi phù hợp với `Accept` | Không |
| 409 | `RESOURCE_ALREADY_EXISTS` | Trùng số điện thoại hoặc email | Không |
| 409 | `INVALID_STATE` | Trạng thái hiện tại không cho phép thao tác | Không |
| 413 | `PAYLOAD_TOO_LARGE` | Nội dung gửi lên quá lớn | Không |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | `Content-Type` không được hỗ trợ | Không |
| 422 | `INSUFFICIENT_BALANCE` | Không đủ số dư khả dụng | Theo ý người dùng |
| 422 | `LIMIT_EXCEEDED` | Vượt hạn mức | Theo ý người dùng |
| 422 | `WALLET_NOT_ACTIVE` | Ví nguồn hoặc ví đích không hoạt động | Theo ý người dùng |
| 422 | `SELF_TRANSFER_NOT_ALLOWED` | Chuyển cho chính mình | Không |
| 422 | `IDEMPOTENCY_KEY_REUSED` | Khóa đã dùng cho nội dung khác | Không |
| 422 | `INVALID_OTP` | OTP sai, hết hạn hoặc quá số lần thử | Không áp dụng |
| 423 | `PIN_LOCKED` | PIN đang bị khóa | Không áp dụng |
| 429 | `RATE_LIMITED` | Quá nhiều yêu cầu; xem `Retry-After` | Có |
| 500 | `INTERNAL_ERROR` | Lỗi không lường trước | Có |
| 503 | `SERVICE_UNAVAILABLE` | Tạm thời không phục vụ được, gồm chờ khóa quá lâu | Có |

Với timeout hoặc 5xx, client **phải** gửi lại bằng cùng khóa. Tạo khóa mới lúc này có thể gây chuyển tiền hai lần. Các lần gửi lại phải giãn dần, có jitter, có giới hạn số lần và tôn trọng `Retry-After`.
