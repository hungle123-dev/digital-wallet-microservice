# Luồng nghiệp vụ

## Chuyển tiền

```mermaid
sequenceDiagram
    actor C as Client
    participant I as identity
    participant W as wallet
    participant D as wallet_db
    participant K as Kafka

    C->>I: PIN + người nhận + số tiền
    I-->>C: step-up token (2 phút)
    C->>W: POST /v1/transfers + Idempotency-Key
    W->>D: BEGIN, INSERT idempotency key
    alt Khóa đã tồn tại
        D-->>W: Không chèn được
        W-->>C: Kết quả đã lưu, hoặc 422 nếu nội dung khác
    else Khóa mới
        W->>W: Kiểm tra step-up token, KYC
        W->>D: Khóa hai ví theo thứ tự id
        W->>W: Kiểm tra trạng thái, hạn mức, số dư
        W->>D: transfer + bút toán + số dư + outbox
        W->>D: COMMIT
        W-->>C: 201 Created
        W--)K: TransferCompleted (qua outbox)
    end
```

### Chi tiết bắt buộc

**Thứ tự khóa.** Khóa idempotency trước, sau đó khóa các ví theo `id` tăng dần:

```sql
SELECT * FROM wallets WHERE id IN (:from, :to) ORDER BY id FOR UPDATE;
```

Mọi luồng khóa ví đều theo thứ tự này, kể cả luồng đảo giao dịch. Luồng có khoản giữ thì khóa `holds` trước rồi tới `wallets`.

**Mức cô lập** là `READ COMMITTED`. Số dư và tổng chuyển trong ngày chỉ được đọc **sau khi** đã khóa ví nguồn. Vì mọi lệnh chuyển từ ví đó phải chờ cùng khóa, hai lệnh đồng thời không thể cùng vượt qua kiểm tra. `lock_timeout` là 3 giây; quá thời gian thì rollback và trả 503 để client gửi lại với cùng khóa. Deadlock (`40P01`) được xử lý giống vậy và ghi `ERROR`, vì thứ tự khóa cố định nghĩa là nó không được phép xảy ra. Server không tự chạy lại transaction.

**Lần đọc ví đầu tiên phải là lần khóa.** Nếu JPA đã nạp ví vào persistence context trước đó, truy vấn khóa có thể trả lại entity cũ với số dư cũ. Trước khi khóa chỉ được tra `id` ví bằng projection, không nạp entity.

**Idempotency:**

1. `INSERT ... ON CONFLICT DO NOTHING`. Nếu có request cùng khóa đang chạy, PostgreSQL chờ transaction đó kết thúc.
2. Không chèn được thì đọc bản ghi cũ. `request_hash` giống thì trả response đã lưu, khác thì trả `IDEMPOTENCY_KEY_REUSED`.
3. Kiểm tra token step-up diễn ra **sau** bước này. Nhờ vậy client mất phản hồi vẫn gửi lại được dù token đã hết hạn.
4. Nếu nghiệp vụ bị từ chối, toàn bộ rollback, bao gồm khóa. Gửi lại sẽ được đánh giá lại từ đầu. Client phải tạo khóa mới cho mỗi ý định mới.

`resource_id` được sinh trước, còn `response_body` là response thành công, được dựng trong bộ nhớ sau khi xử lý. Vì hai cột này là `NOT NULL`, bước 1 chèn giá trị tạm `{}` và cập nhật trước khi commit; transaction khác không bao giờ thấy giá trị tạm.

## Nạp tiền

```mermaid
sequenceDiagram
    actor C as Client
    participant P as payment
    participant G as Cổng thanh toán
    participant W as wallet

    C->>P: POST /v1/topups + Idempotency-Key
    P->>P: Lưu CREATED, commit
    P->>G: Tạo thanh toán (merchantRef = topupId)
    G-->>P: paymentUrl
    P-->>C: PENDING + paymentUrl
    C->>G: Thanh toán
    G->>P: Webhook có chữ ký
    P->>P: Xác minh, lưu event, chuyển CREDITING
    P-->>G: 200 OK
    P->>W: POST /internal/v1/topups (paymentId)
    W-->>P: Đã cộng tiền
    P->>P: COMPLETED + outbox
```

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PENDING: có paymentUrl
    CREATED --> EXPIRED: quá hạn, cổng không trả lời
    PENDING --> CREDITING: cổng xác nhận đã trả
    PENDING --> FAILED: cổng báo thất bại
    PENDING --> EXPIRED: quá hạn
    EXPIRED --> CREDITING: tiền tới muộn
    FAILED --> CREDITING: cổng xác nhận đã trả
    CREDITING --> COMPLETED: ví đã cộng
    PENDING --> NEEDS_REVIEW: sai số tiền hoặc tiền tệ
    EXPIRED --> NEEDS_REVIEW: sai số tiền hoặc tiền tệ
    FAILED --> NEEDS_REVIEW: sai số tiền hoặc tiền tệ
    CREDITING --> NEEDS_REVIEW: ví từ chối
    NEEDS_REVIEW --> CREDITING: OPS chọn cộng tiền
    NEEDS_REVIEW --> REFUNDING: OPS chọn hoàn tiền
    REFUNDING --> REFUNDED: có mã hoàn tiền của cổng
    COMPLETED --> [*]
    REFUNDED --> [*]
```

- `EXPIRED` và `FAILED` không phải là hết hẳn: nếu cổng xác nhận tiền đã trả thì vẫn phải cộng cho người dùng.
- Webhook chỉ xác minh, lưu và trả 200. Việc cộng tiền do worker làm để cổng không phải chờ.
- Mất webhook thì worker chủ động hỏi trạng thái từ cổng.
- Nếu cổng không trả lời lúc tạo thanh toán, lệnh ở `CREATED` và worker gọi lại với cùng `merchantRef` cho tới khi hết hạn.
- Lệnh lưu riêng `requested_amount` và `received_amount`. Số tiền được cộng, và số tiền trong event, luôn là `received_amount`.
- Từ `NEEDS_REVIEW`, `OPS` chọn cộng số thực nhận hoặc hoàn tiền. Trong v1, `OPS` hoàn tiền trên trang của cổng rồi nhập mã tham chiếu để kết thúc lệnh.
- Tiền đang ở `NEEDS_REVIEW` hoặc `REFUNDING` chưa vào sổ cái. Đối soát với cổng phải liệt kê riêng khoản này là "tiền chưa phân bổ".
- Gửi lại cùng khóa idempotency trả **trạng thái hiện tại** của lệnh, không phải response đầu tiên.

## Rút tiền

`payment-service` điều phối saga. Lý do ở [ADR-0006](../04-adr/0006-withdrawal-saga.md).

```mermaid
sequenceDiagram
    actor C as Client
    participant P as payment
    participant W as wallet
    participant G as Cổng thanh toán

    C->>P: POST /v1/withdrawals + step-up token
    P->>P: Lưu CREATED, commit
    P-->>C: 202 Accepted
    P->>W: Tạo khoản giữ (paymentId)
    W-->>P: holdId
    P->>P: HELD
    P->>P: PROCESSING, commit trước khi gọi cổng
    P->>G: Chi tiền (merchantRef = withdrawalId)
    alt Cổng báo thành công
        G-->>P: SUCCESS
        P->>P: CAPTURING
        P->>W: Chốt khoản giữ
        P->>P: COMPLETED + outbox
    else Cổng báo thất bại dứt khoát
        G-->>P: FAILED
        P->>P: RELEASING
        P->>W: Trả khoản giữ
        P->>P: FAILED + outbox
    else Timeout hoặc không rõ
        P->>P: Giữ PROCESSING
        P->>G: Worker hỏi lại trạng thái
    end
```

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> HELD: giữ tiền thành công
    CREATED --> REJECTED: ví từ chối
    HELD --> PROCESSING: chuẩn bị gọi cổng
    PROCESSING --> CAPTURING: cổng thành công
    PROCESSING --> RELEASING: cổng thất bại
    PROCESSING --> NEEDS_REVIEW: quá 24 giờ chưa rõ
    NEEDS_REVIEW --> CAPTURING: OPS xác nhận đã chi
    NEEDS_REVIEW --> RELEASING: OPS xác nhận chưa chi
    CAPTURING --> COMPLETED
    RELEASING --> FAILED
    COMPLETED --> [*]
    FAILED --> [*]
    REJECTED --> [*]
```

- **Timeout không phải thất bại.** Trả tiền lại ví khi chưa rõ kết quả có thể khiến người dùng nhận tiền hai lần.
- Khoản giữ **không tự hết hạn**. Khoản giữ quá lâu sinh cảnh báo để xử lý theo [runbook](../06-operations/runbook.md).
- Cổng trả "không tìm thấy giao dịch" thì gửi lại với cùng `merchantRef`. Cách này dựa trên giả định cổng idempotent theo `merchantRef`; phải kiểm chứng giả định khi tích hợp cổng khác.

### Giữ tiền chỉ có một kết quả

Yêu cầu giữ tiền có thể bị timeout rồi tới muộn, sau khi lần gọi lại đã nhận câu trả lời "thiếu số dư". Nếu ví không nhớ lần từ chối đó, yêu cầu đến muộn có thể giữ tiền cho một lệnh rút đã kết thúc. Vì vậy, trong một transaction ví làm như sau:

1. Khóa ví, rồi tìm `holds` theo `payment_id`. Đã có thì trả kết quả cũ, kể cả khi là `REJECTED`. Bước tìm này đọc thường, không khóa dòng `holds`, để không ngược thứ tự khóa với luồng chốt và trả.
2. Chưa có thì kiểm tra trạng thái, hạn mức, số dư.
3. Lưu `ACTIVE` kèm bút toán, hoặc `REJECTED` kèm mã lỗi, rồi **commit**. Lời từ chối trả về sau khi commit, không phải bằng exception gây rollback.

`payment-service` chỉ chuyển sang `REJECTED` khi nhận được từ chối đã lưu (422). Lỗi 404 vì chưa có ví không được lưu, nên được coi là lỗi tạm thời: gọi lại và cảnh báo.

### Kết quả đến muộn và mâu thuẫn

Cổng có thể đổi kết quả sau khi lệnh đã xử lý, hoặc `OPS` có thể kết luận nhầm.

| Trạng thái lệnh rút | Cổng báo thêm | Rủi ro |
|---|---|---|
| `RELEASING`, `FAILED` | Thành công | Người dùng có cả tiền trong ví lẫn ngoài ngân hàng |
| `CAPTURING`, `COMPLETED` | Thất bại | Người dùng mất tiền |

Hệ thống lưu event, tạo một dòng `discrepancies` (unique theo lệnh và kết quả) và cảnh báo khẩn. Trạng thái lệnh và số dư **không** tự thay đổi. Xử lý theo [RB-07](../06-operations/runbook.md#rb-07-cổng-báo-kết-quả-mâu-thuẫn). Kết quả trùng với trạng thái hiện tại thì bỏ qua.

## Worker phục hồi

Mỗi lệnh chưa kết thúc có `next_attempt_at` và `attempt_count`. Worker:

1. Lấy lệnh đến hạn bằng `FOR UPDATE SKIP LOCKED`, đặt lease (`next_attempt_at` lùi về sau), rồi commit.
2. Gọi mạng ngoài transaction.
3. Cập nhật trạng thái có điều kiện: `UPDATE ... WHERE id = ? AND status = ?`. Nếu 0 dòng bị ảnh hưởng thì tiến trình khác đã xử lý, bỏ qua.

Service chết ở bất kỳ bước nào thì lease hết hạn và lần chạy sau tiếp tục. Điều này an toàn vì mọi lời gọi đều idempotent.

## Outbox

- Publisher đọc các dòng chưa gửi theo `id`, gửi Kafka với `acks=all`, đợi xác nhận rồi mới đặt `published_at`.
- Mỗi service chỉ có một publisher hoạt động tại một thời điểm, chọn bằng PostgreSQL advisory lock mức session. Khóa này gắn với kết nối, nên publisher giữ **một kết nối riêng ngoài connection pool**; mất kết nối thì dừng gửi và giành lại khóa. Cách này giữ thứ tự gửi và đủ cho mục tiêu tải hiện tại.
- Chết sau khi gửi nhưng trước khi đánh dấu thì event được gửi lại. Consumer phải khử trùng bằng `eventId`.
- Dòng đã gửi được xóa sau 7 ngày.

## Đảo giao dịch

`ADMIN` gửi yêu cầu kèm lý do. Trong một transaction: khóa `transfers`, khóa hai ví theo thứ tự `id`, kiểm tra lệnh đang `COMPLETED` và người nhận đủ số dư, ghi bút toán ngược, đổi trạng thái thành `REVERSED`, ghi outbox. Bút toán gốc không thay đổi.

## Đối soát

| Loại | Tần suất | So sánh |
|---|---|---|
| Nội bộ | Mỗi giờ | Ba [truy vấn kiểm tra](data-model.md#truy-vấn-kiểm-tra) |
| Giữa service | Hằng ngày | Lệnh `COMPLETED` ở payment với giao dịch sổ cái ở wallet, qua API nội bộ |
| Với cổng | Hằng ngày | Báo cáo của cổng với `topups` và `withdrawals`, kèm danh sách tiền chưa phân bổ |

Sai lệch được ghi vào `reconciliation_items` và cảnh báo. Hệ thống không tự sửa số dư; việc điều chỉnh luôn là một giao dịch mới có người chịu trách nhiệm.
