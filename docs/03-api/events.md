# Danh mục event

## Envelope

```json
{
  "eventId": "9a3f0c52-8f43-4a6d-9a53-3f4a5f1f7f02",
  "eventType": "TransferCompleted",
  "eventVersion": 1,
  "occurredAt": "2026-12-26T07:00:00Z",
  "producer": "wallet-service",
  "aggregateId": "c1a7e1de-55cb-4d0b-a1f4-0d9f4f0f1c33",
  "data": {}
}
```

`traceparent` được truyền trong Kafka header và được lưu ở cột `outbox_events.headers` để không đứt trace.

## Danh sách

| Topic | Event | Key | Nơi nhận |
|---|---|---|---|
| `identity.user.v1` | `UserRegistered` | `userId` | wallet |
| `identity.user.v1` | `KycLevelChanged` | `userId` | notification |
| `wallet.wallet.v1` | `WalletFrozen`, `WalletUnfrozen` | `walletId` | notification |
| `wallet.transfer.v1` | `TransferCompleted`, `TransferReversed` | `transferId` | notification |
| `payment.topup.v1` | `TopupCompleted` | `topupId` | notification |
| `payment.withdrawal.v1` | `WithdrawalCompleted`, `WithdrawalFailed` | `withdrawalId` | notification |

## Nội dung `data`

| Event | Trường |
|---|---|
| `UserRegistered` | `userId` |
| `KycLevelChanged` | `userId`, `level` |
| `WalletFrozen`, `WalletUnfrozen` | `walletId`, `userId` |
| `TransferCompleted`, `TransferReversed` | `transferId`, `fromUserId`, `toUserId`, `amount`, `currency` |
| `TopupCompleted` | `topupId`, `userId`, `amount`, `currency` |
| `WithdrawalCompleted` | `withdrawalId`, `userId`, `amount`, `currency` |
| `WithdrawalFailed` | `withdrawalId`, `userId`, `amount`, `currency`, `failureCode` |

Event không chứa số điện thoại, email, số tài khoản, ghi chú hay lý do đóng băng.

`amount` của `TopupCompleted` là số thực nhận đã cộng vào ví. `UserRegistered` chỉ phát sau khi số điện thoại được xác minh.

## Quy tắc cho consumer

1. Giao hàng **ít nhất một lần**: lưu `eventId` vào `inbox_events` cùng transaction với thay đổi dữ liệu.
2. Commit offset sau khi transaction DB commit.
3. Thứ tự chỉ được giữ trong cùng một key. Không giả định thứ tự giữa các topic.
4. Lỗi tạm thời thì retry có backoff. Lỗi không thể phục hồi hoặc hết lượt thì chuyển sang DLT `<topic>.<consumer>.dlt`, kèm cảnh báo.
5. Bỏ qua `eventType` không quan tâm.

`notification-service` bỏ qua, nhưng vẫn ghi inbox, các event có `occurredAt` cũ hơn 24 giờ (BR-12). Nhờ vậy, khi bật publisher ở giai đoạn 3, outbox tích lũy từ giai đoạn trước không gây ra loạt thông báo cũ. Các consumer khác vẫn xử lý bình thường; ví dụ `UserRegistered` cũ vẫn tạo ví.

Gửi email không thể nguyên khối với DB. `notification-service` lưu thông báo trước rồi mới gửi; nếu chết ngay sau khi gửi, người nhận có thể nhận trùng email. FR-NO-02 đảm bảo một bản ghi thông báo, không đảm bảo tuyệt đối một email.

## Tiến hóa schema

Thêm trường tùy chọn thì giữ nguyên phiên bản. Thay đổi phá vỡ tương thích thì tạo topic `.v2`, phát song song cho tới khi mọi consumer chuyển xong. Mỗi event có contract test ở cả bên phát và bên nhận.

Topic có retention 7 ngày. DLT giữ 30 ngày.
