# Danh mục API

Quy ước chung và mã lỗi nằm ở [conventions.md](conventions.md). OpenAPI chi tiết được sinh từ code tại `/v3/api-docs` của từng service, chỉ bật ở môi trường không phải production.

## identity-service

| Method | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| POST | `/v1/auth/register` | Công khai | Đăng ký, gửi OTP |
| POST | `/v1/auth/phone/verify` | Công khai | Xác minh OTP, kích hoạt tài khoản |
| POST | `/v1/auth/phone/resend` | Công khai | Gửi lại OTP; luôn trả 202 dù số có tồn tại hay không |
| POST | `/v1/auth/login` | Công khai | Đăng nhập |
| POST | `/v1/auth/refresh` | Refresh token trong body | Làm mới token |
| POST | `/v1/auth/logout` | USER | Thu hồi phiên hiện tại |
| POST | `/v1/auth/step-up` | USER | Đổi PIN lấy step-up token |
| GET | `/v1/users/me` | USER | Hồ sơ của mình |
| PUT | `/v1/users/me/pin` | USER | Đặt hoặc đổi PIN; luôn cần mật khẩu |
| POST | `/v1/users/me/kyc` | USER | Nộp KYC |
| POST | `/v1/recipients/resolve` | USER | Tìm người nhận theo số điện thoại |
| POST | `/admin/v1/kyc/{id}/approve` | OPS, ADMIN | Duyệt KYC |
| POST | `/admin/v1/kyc/{id}/reject` | OPS, ADMIN | Từ chối KYC |
| GET | `/internal/v1/users/{id}/contact` | `identity.contacts.read` | Thông tin liên hệ để gửi thông báo |
| POST | `/oauth2/token` | Client credentials | Cấp service token; không có route ở gateway |
| GET | `/.well-known/jwks.json` | Công khai | Khóa công khai |

```http
POST /v1/auth/step-up
Authorization: Bearer <access-token>

{
  "pin": "******",
  "operation": "TRANSFER",
  "amount": 50000,
  "currency": "VND",
  "destination": "0b6f7c1e-3c55-4b1e-9f0e-5b1c7d1e2a11"
}
```

Với `WITHDRAWAL`, `destination` có dạng `<bankCode>:<accountNumber>`. Token chỉ chứa bản băm SHA-256 của giá trị này.

## wallet-service

| Method | Đường dẫn | Quyền | Mô tả | GĐ |
|---|---|---|---|---|
| GET | `/v1/wallets/me` | USER | Ví và số dư | 1 |
| GET | `/v1/wallets/me/entries` | USER | Lịch sử thay đổi số dư khả dụng | 1 |
| POST | `/v1/transfers` | USER | Chuyển tiền | 1 |
| GET | `/v1/transfers/{id}` | USER là một bên của giao dịch | Chi tiết lệnh chuyển | 1 |
| GET | `/admin/v1/wallets/{id}` | OPS, ADMIN | Tra cứu ví | 2 |
| GET | `/admin/v1/transfers/{id}` | OPS, ADMIN | Tra cứu lệnh chuyển và bút toán | 2 |
| POST | `/admin/v1/wallets/{id}/freeze` | OPS, ADMIN | Đóng băng, cần `reason` | 2 |
| POST | `/admin/v1/wallets/{id}/unfreeze` | OPS, ADMIN | Mở băng, cần `reason` | 2 |
| POST | `/admin/v1/transfers/{id}/reversal` | ADMIN | Đảo giao dịch, cần `reason` | 2 |
| POST | `/internal/v1/wallets` | `wallet.wallets.write` | Tạo ví, idempotent theo người dùng và tiền tệ | 1 |
| POST | `/internal/v1/topups` | `wallet.topups.write` | Cộng tiền nạp, idempotent theo `paymentId` | 1 |
| POST | `/internal/v1/holds` | `wallet.holds.write` | Giữ tiền, idempotent theo `paymentId`; gọi lặp trả kết quả cũ, kể cả lời từ chối | 4 |
| POST | `/internal/v1/holds/{id}/capture` | `wallet.holds.write` | Chốt; gọi lặp trả kết quả cũ | 4 |
| POST | `/internal/v1/holds/{id}/release` | `wallet.holds.write` | Trả lại; gọi lặp trả kết quả cũ | 4 |
| GET | `/internal/v1/ledger-transactions` | `wallet.ledger.read` | Đối soát theo khoảng thời gian | 4 |

API nội bộ trả 422 `IDEMPOTENCY_KEY_REUSED` nếu cùng `paymentId` nhưng khác số tiền, tiền tệ hoặc người dùng. Chốt một khoản đã trả (và ngược lại) trả 409 `INVALID_STATE`.

### Tạo ví

`POST /internal/v1/wallets` với `{"userId": "...", "currency": "VND"}` luôn trả 200 kèm ví như [Xem ví](#xem-ví), dù ví vừa được tạo hay đã có sẵn.

### Xem ví

```json
{
  "id": "7d0f7a2e-6f0b-4a56-8d0e-0a2f0f7c9b10",
  "status": "ACTIVE",
  "currency": "VND",
  "availableBalance": 70000,
  "heldBalance": 0
}
```

### Lịch sử ví

`GET /v1/wallets/me/entries?limit=20`

```json
{
  "items": [
    {
      "id": "1042",
      "type": "TRANSFER",
      "direction": "OUT",
      "amount": 30000,
      "currency": "VND",
      "balanceAfter": 70000,
      "referenceId": "c1a7e1de-55cb-4d0b-a1f4-0d9f4f0f1c33",
      "createdAt": "2026-12-26T07:00:00Z"
    }
  ],
  "nextCursor": null
}
```

`type` là loại giao dịch sổ cái ở [data-model.md](../02-architecture/data-model.md#cách-hạch-toán). `direction` là `IN` hoặc `OUT` theo góc nhìn của chủ ví, không phải nợ/có. Lịch sử theo số dư khả dụng nên có `HOLD` và `HOLD_RELEASE`, không có `HOLD_CAPTURE`. Mới nhất đứng trước.

### Chuyển tiền

```http
POST /v1/transfers
Authorization: Bearer <access-token>
Idempotency-Key: 5b0d2c0e-54a2-4b0c-8d6b-0f1f3a3c9e21
X-Step-Up-Token: <step-up-token>

{
  "toUserId": "0b6f7c1e-3c55-4b1e-9f0e-5b1c7d1e2a11",
  "amount": 30000,
  "currency": "VND",
  "note": "Tiền ăn trưa"
}
```

```http
HTTP/1.1 201 Created
Location: /v1/transfers/c1a7e1de-55cb-4d0b-a1f4-0d9f4f0f1c33

{
  "id": "c1a7e1de-55cb-4d0b-a1f4-0d9f4f0f1c33",
  "status": "COMPLETED",
  "fromUserId": "3f2a9c10-7b1d-4e8a-b6c5-9d8e7f6a5b40",
  "toUserId": "0b6f7c1e-3c55-4b1e-9f0e-5b1c7d1e2a11",
  "amount": 30000,
  "currency": "VND",
  "note": "Tiền ăn trưa",
  "createdAt": "2026-12-26T07:00:00Z"
}
```

Ví nguồn được xác định từ token nên không có trong request. Response không chứa số dư của người nhận. `GET /v1/transfers/{id}` trả cùng dạng này cho cả hai bên.

Lỗi có thể gặp: `VALIDATION_ERROR`, `STEP_UP_REQUIRED`, `KYC_REQUIRED`, `RESOURCE_NOT_FOUND`, `INSUFFICIENT_BALANCE`, `LIMIT_EXCEEDED`, `WALLET_NOT_ACTIVE`, `SELF_TRANSFER_NOT_ALLOWED`, `IDEMPOTENCY_KEY_REUSED`, `SERVICE_UNAVAILABLE`.

### Cộng tiền nạp

```http
POST /internal/v1/topups

{
  "paymentId": "e2c1b3a4-0f5d-4c6b-9a87-1b2c3d4e5f60",
  "userId": "3f2a9c10-7b1d-4e8a-b6c5-9d8e7f6a5b40",
  "amount": 100000,
  "currency": "VND"
}
```

Trả 204 cho cả lần đầu lẫn các lần gọi lặp, vì kết quả như nhau.

Trong giai đoạn 1, API này được test gọi trực tiếp để có tiền trong ví, vì `payment-service` chưa tồn tại.

## payment-service

| Method | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| POST | `/v1/topups` | USER | Tạo lệnh nạp, trả 201 |
| GET | `/v1/topups/{id}` | USER sở hữu | Trạng thái nạp |
| POST | `/v1/withdrawals` | USER | Tạo lệnh rút, trả 202 |
| GET | `/v1/withdrawals/{id}` | USER sở hữu | Trạng thái rút |
| POST | `/webhooks/v1/{gateway}` | Chữ ký của cổng | Nhận kết quả thanh toán |
| GET | `/admin/v1/payments?status=NEEDS_REVIEW` | OPS, ADMIN | Danh sách cần xử lý |
| POST | `/admin/v1/payments/{id}/resolve` | OPS, ADMIN | Kết luận thủ công, cần `outcome` và `reason` |
| POST | `/admin/v1/topups/{id}/refund-confirmation` | OPS, ADMIN | Xác nhận đã hoàn tiền, cần `refundReference` |
| GET | `/admin/v1/discrepancies` | OPS, ADMIN | Danh sách hồ sơ sai lệch |
| POST | `/admin/v1/discrepancies/{id}/close` | OPS, ADMIN | Đóng hồ sơ, cần `reason`; không đổi số dư |

`outcome` là `CREDIT` hoặc `REFUND` với lệnh nạp, `PAID` hoặc `NOT_PAID` với lệnh rút.

### Lệnh nạp

```http
POST /v1/topups
Idempotency-Key: 0d5f4c1b-7a0e-4b5e-8a51-6a3c9e1f2b77

{ "amount": 100000, "currency": "VND" }
```

```json
{
  "id": "e2c1b3a4-0f5d-4c6b-9a87-1b2c3d4e5f60",
  "status": "PENDING",
  "requestedAmount": 100000,
  "receivedAmount": null,
  "currency": "VND",
  "paymentUrl": "http://localhost:8090/pay/e2c1b3a4",
  "expiresAt": "2026-12-26T07:15:00Z",
  "createdAt": "2026-12-26T07:00:00Z"
}
```

`paymentUrl` là `null` nếu cổng chưa trả lời. Client đọc lại `GET /v1/topups/{id}`.

### Lệnh rút

```http
POST /v1/withdrawals
Idempotency-Key: 8f0a6d52-1c3e-4f7b-9d20-7e5b4a3c2d11
X-Step-Up-Token: <step-up-token>

{
  "amount": 50000,
  "currency": "VND",
  "bankCode": "DEMO",
  "accountNumber": "0000000001"
}
```

```json
{
  "id": "4a7c9e10-2b3d-4f5a-8c6e-1d2e3f4a5b6c",
  "status": "PROCESSING",
  "amount": 50000,
  "currency": "VND",
  "bankCode": "DEMO",
  "accountNumberLast4": "0001",
  "failureCode": null,
  "createdAt": "2026-12-26T07:00:00Z"
}
```

### Trạng thái trả cho client

Client thấy trạng thái đã rút gọn, không phụ thuộc vào các bước nội bộ:

| API | Trạng thái nội bộ |
|---|---|
| `PENDING` | `CREATED`, `PENDING` của lệnh nạp |
| `PROCESSING` | `CREATED` của lệnh rút, `HELD`, `PROCESSING`, `CREDITING`, `CAPTURING`, `RELEASING`, `REFUNDING`, `NEEDS_REVIEW` |
| `COMPLETED` | `COMPLETED` |
| `FAILED` | `FAILED`, `REJECTED` (kèm `failureCode`) |
| `EXPIRED` | `EXPIRED` |
| `REFUNDED` | `REFUNDED` |

## notification-service

Không có API công khai trong v1.
