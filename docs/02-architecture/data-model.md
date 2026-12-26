# Mô hình dữ liệu và sổ cái

## Bất biến

Đây là những điều luôn phải đúng. Mọi thay đổi liên quan đến tiền đều được kiểm tra theo danh sách này.

| ID | Bất biến | Cơ chế bảo vệ |
|---|---|---|
| INV-1 | Mỗi giao dịch sổ cái có tổng nợ bằng tổng có, cùng một tiền tệ | Kiểm tra ở domain và deferred constraint trigger, gồm cả tiền tệ |
| INV-2 | `available_balance` và `held_balance` bằng số dư tính từ bút toán | Cập nhật cùng transaction, job kiểm tra |
| INV-3 | Không số dư ví nào âm | Khóa dòng và `CHECK (... >= 0)` |
| INV-4 | Giao dịch sổ cái và bút toán không bị sửa hoặc xóa | Trigger chặn, quyền DB chỉ `SELECT, INSERT` |
| INV-5 | Mỗi yêu cầu gốc chỉ có một hiệu ứng tiền | Unique constraint |
| INV-6 | Mỗi khoản giữ kết thúc tối đa một lần: chốt hoặc trả | Khóa dòng, chuyển trạng thái có điều kiện |
| INV-7 | Đã commit thay đổi nghiệp vụ thì event tương ứng cũng đã được lưu | Outbox cùng transaction |
| INV-8 | `held_balance` bằng tổng các khoản giữ `ACTIVE` của ví | Cập nhật cùng transaction, job kiểm tra |

## Biểu diễn tiền

- Lưu bằng `BIGINT` theo đơn vị nhỏ nhất của tiền tệ, kèm mã ISO 4217. VND không có phần lẻ nên 50.000 VND lưu là `50000`.
- Trong code dùng value object `Money(long amount, Currency currency)`. Cộng trừ bằng `Math.addExact` / `Math.subtractExact`.
- Cấm `float` và `double` cho tiền.

## Cách hạch toán

Tiền trong ví là khoản hệ thống **nợ** người dùng, nên tài khoản ví là tài khoản nợ phải trả: ghi có làm tăng, ghi nợ làm giảm.

| Tài khoản | Loại | Số dư tăng khi | Ý nghĩa |
|---|---|---|---|
| `USER_AVAILABLE` | Nợ phải trả | Ghi có | Tiền khả dụng của một ví |
| `USER_HELD` | Nợ phải trả | Ghi có | Tiền đang giữ của một ví |
| `GATEWAY_CLEARING` | Tài sản | Ghi nợ | Tiền nằm ở cổng thanh toán |

| Nghiệp vụ | `type` | Ghi nợ | Ghi có |
|---|---|---|---|
| Nạp | `TOPUP` | `GATEWAY_CLEARING` | `USER_AVAILABLE` |
| Chuyển A → B | `TRANSFER` | `USER_AVAILABLE` (A) | `USER_AVAILABLE` (B) |
| Giữ tiền | `HOLD` | `USER_AVAILABLE` | `USER_HELD` |
| Chốt khoản giữ | `HOLD_CAPTURE` | `USER_HELD` | `GATEWAY_CLEARING` |
| Trả khoản giữ | `HOLD_RELEASE` | `USER_HELD` | `USER_AVAILABLE` |
| Đảo lệnh chuyển | `TRANSFER_REVERSAL` | `USER_AVAILABLE` (B) | `USER_AVAILABLE` (A) |

Ví dụ: Lan nạp 100.000, chuyển cho Minh 30.000, rồi rút 50.000 thành công.

| Bước | Lan khả dụng | Lan đang giữ | Minh khả dụng | Clearing |
|---|---:|---:|---:|---:|
| Nạp | 100.000 | 0 | 0 | 100.000 |
| Chuyển | 70.000 | 0 | 30.000 | 100.000 |
| Giữ | 20.000 | 50.000 | 30.000 | 100.000 |
| Chốt | 20.000 | 0 | 30.000 | 50.000 |

Ở mọi bước, tài sản (clearing) bằng tổng tiền nợ người dùng.

**Tài khoản hệ thống không lưu số dư tức thời.** Nếu lưu, mọi lệnh nạp sẽ tranh khóa trên cùng một dòng `GATEWAY_CLEARING`. Số dư của nó được tính từ bút toán khi báo cáo.

## `wallet_db`

```mermaid
erDiagram
    wallets ||--|{ ledger_accounts : has
    ledger_transactions ||--|{ ledger_entries : contains
    ledger_accounts ||--o{ ledger_entries : records
    wallets ||--o{ transfers : sends
    wallets ||--o{ transfers : receives
    wallets ||--o{ holds : has
    transfers ||--o| transfer_reversals : has
    wallets ||--o{ wallet_status_history : has

    wallets {
        uuid id PK
        uuid user_id
        char currency
        varchar status
        bigint available_balance
        bigint held_balance
    }
    ledger_accounts {
        uuid id PK
        uuid wallet_id FK
        varchar type
        char currency
    }
    ledger_transactions {
        uuid id PK
        varchar type
        uuid reference_id
        timestamptz created_at
    }
    ledger_entries {
        bigint id PK
        uuid transaction_id FK
        uuid account_id FK
        varchar direction
        bigint amount
        bigint balance_after
    }
    transfers {
        uuid id PK
        uuid from_wallet_id FK
        uuid to_wallet_id FK
        bigint amount
        varchar status
        date business_date
    }
    holds {
        uuid id PK
        uuid wallet_id FK
        uuid payment_id
        bigint amount
        varchar status
        date business_date
    }
    transfer_reversals {
        uuid id PK
        uuid transfer_id FK
        uuid actor_id
        varchar reason
    }
    wallet_status_history {
        bigint id PK
        uuid wallet_id FK
        varchar new_status
        uuid actor_id
        varchar reason
    }
```

Sơ đồ chỉ giữ các cột chính. Ba bảng kỹ thuật không có khóa ngoại là `idempotency_keys`, `outbox_events` và `inbox_events`.

### DDL tham chiếu

Yêu cầu PostgreSQL 15 trở lên vì có `UNIQUE NULLS NOT DISTINCT`; dự án dùng bản 18. Đây là thiết kế cho migration đầu tiên. Khi có code, file Flyway là nguồn chuẩn.

```sql
CREATE TABLE wallets (
    id                UUID PRIMARY KEY,
    user_id           UUID        NOT NULL,
    currency          CHAR(3)     NOT NULL,
    status            VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN')),
    available_balance BIGINT      NOT NULL DEFAULT 0 CHECK (available_balance >= 0),
    held_balance      BIGINT      NOT NULL DEFAULT 0 CHECK (held_balance >= 0),
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, currency)
);

CREATE TABLE ledger_accounts (
    id        UUID PRIMARY KEY,
    wallet_id UUID REFERENCES wallets (id),
    type      VARCHAR(32) NOT NULL
        CHECK (type IN ('USER_AVAILABLE', 'USER_HELD', 'GATEWAY_CLEARING')),
    currency  CHAR(3)     NOT NULL,
    CHECK ((type = 'GATEWAY_CLEARING') = (wallet_id IS NULL)),
    UNIQUE NULLS NOT DISTINCT (wallet_id, type, currency)
);

CREATE TABLE ledger_transactions (
    id           UUID PRIMARY KEY,
    type         VARCHAR(32) NOT NULL,
    reference_id UUID        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (type, reference_id)
);

CREATE TABLE ledger_entries (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id UUID       NOT NULL REFERENCES ledger_transactions (id),
    account_id     UUID       NOT NULL REFERENCES ledger_accounts (id),
    direction      VARCHAR(6) NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount         BIGINT     NOT NULL CHECK (amount > 0),
    balance_after  BIGINT     -- NULL với tài khoản hệ thống
);
CREATE INDEX ix_entries_transaction ON ledger_entries (transaction_id);
CREATE INDEX ix_entries_account ON ledger_entries (account_id, id DESC);

CREATE TABLE transfers (
    id             UUID PRIMARY KEY,
    from_wallet_id UUID        NOT NULL REFERENCES wallets (id),
    to_wallet_id   UUID        NOT NULL REFERENCES wallets (id),
    amount         BIGINT      NOT NULL CHECK (amount > 0),
    currency       CHAR(3)     NOT NULL,
    note           VARCHAR(140),
    status         VARCHAR(16) NOT NULL CHECK (status IN ('COMPLETED', 'REVERSED')),
    step_up_jti    UUID UNIQUE, -- NULL chỉ trong giai đoạn 1
    business_date  DATE        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    CHECK (from_wallet_id <> to_wallet_id)
);
CREATE INDEX ix_transfers_daily ON transfers (from_wallet_id, business_date);

CREATE TABLE holds (
    id            UUID PRIMARY KEY,
    wallet_id     UUID        NOT NULL REFERENCES wallets (id),
    payment_id    UUID        NOT NULL UNIQUE,
    amount        BIGINT      NOT NULL CHECK (amount > 0),
    currency      CHAR(3)     NOT NULL,
    status        VARCHAR(16) NOT NULL
        CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED', 'REJECTED')),
    rejection_code VARCHAR(32),
    business_date DATE        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CHECK ((status = 'REJECTED') = (rejection_code IS NOT NULL))
);
CREATE INDEX ix_holds_daily ON holds (wallet_id, business_date);

CREATE TABLE idempotency_keys (
    user_id       UUID        NOT NULL,
    operation     VARCHAR(32) NOT NULL,
    idem_key      VARCHAR(64) NOT NULL,
    request_hash  CHAR(64)    NOT NULL,
    resource_id   UUID        NOT NULL,
    response_body JSONB       NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, operation, idem_key)
);

CREATE TABLE outbox_events (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id     UUID         NOT NULL UNIQUE,
    topic        VARCHAR(100) NOT NULL,
    message_key  VARCHAR(64)  NOT NULL,
    headers      JSONB        NOT NULL DEFAULT '{}', -- traceparent
    payload      JSONB        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX ix_outbox_pending ON outbox_events (id) WHERE published_at IS NULL;

CREATE TABLE inbox_events (
    consumer     VARCHAR(64) NOT NULL,
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer, event_id)
);
```

Bảng `transfer_reversals` và `wallet_status_history` được thêm ở giai đoạn 2. `transfer_reversals.transfer_id` có unique constraint để mỗi lệnh chỉ đảo được một lần.

`reference_id` trỏ tới đối tượng gốc: `transfers.id`, `holds.id`, `transfer_reversals.id`, hoặc `paymentId` với lệnh nạp.

Khoản giữ `REJECTED` được lưu để mỗi `payment_id` chỉ có một câu trả lời cuối cùng. Nó không có bút toán và không tính vào hạn mức. Lý do ở [flows.md](flows.md#giữ-tiền-chỉ-có-một-kết-quả).

### Truy vấn kiểm tra

Cả ba truy vấn phải trả về 0 dòng.

```sql
-- INV-1: giao dịch không cân bằng, thiếu bút toán hoặc trộn tiền tệ
SELECT t.id
FROM ledger_transactions t
LEFT JOIN ledger_entries e ON e.transaction_id = t.id
LEFT JOIN ledger_accounts a ON a.id = e.account_id
GROUP BY t.id
HAVING COUNT(e.id) < 2
    OR COUNT(DISTINCT a.currency) <> 1
    OR SUM(CASE e.direction WHEN 'DEBIT' THEN e.amount ELSE -e.amount END) <> 0;

-- INV-2: số dư ví lệch sổ cái
SELECT w.id
FROM wallets w
LEFT JOIN ledger_accounts a ON a.wallet_id = w.id
LEFT JOIN ledger_entries e ON e.account_id = a.id
GROUP BY w.id
HAVING w.available_balance <> COALESCE(SUM(
           CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END
       ) FILTER (WHERE a.type = 'USER_AVAILABLE'), 0)
    OR w.held_balance <> COALESCE(SUM(
           CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END
       ) FILTER (WHERE a.type = 'USER_HELD'), 0);

-- INV-8: số dư đang giữ lệch danh sách khoản giữ
SELECT w.id
FROM wallets w
LEFT JOIN holds h ON h.wallet_id = w.id AND h.status = 'ACTIVE'
GROUP BY w.id
HAVING w.held_balance <> COALESCE(SUM(h.amount), 0);
```

Quét toàn bộ sẽ chậm dần khi dữ liệu lớn. Từ giai đoạn 5, job mỗi giờ chuyển sang kiểm tra tăng dần: lưu mốc `(wallet_id, last_entry_id, số dư)` và chỉ cộng bút toán sau mốc. Cách này an toàn vì bút toán của một ví được ghi tuần tự dưới khóa ví. Bản quét toàn bộ vẫn chạy mỗi ngày, vào giờ thấp điểm.

## Các DB khác

| DB | Bảng chính | Ràng buộc đáng chú ý |
|---|---|---|
| `identity_db` | `users`, `credentials`, `pin_credentials`, `phone_otps`, `kyc_submissions`, `refresh_tokens`, `audit_log`, `outbox_events` | Unique index một phần cho số điện thoại, email của tài khoản đã xác minh. Refresh token và OTP chỉ lưu bản băm. Bộ đếm sai mật khẩu và PIN nằm trong DB |
| `payment_db` | `topups`, `withdrawals`, `gateway_events`, `reconciliation_runs`, `reconciliation_items`, `discrepancies`, `audit_log`, `idempotency_keys`, `outbox_events` | `topups` có `requested_amount`, `received_amount`, `refund_reference`. Unique `gateway_event_id`; unique `(gateway, gateway_txn_id)`; unique `step_up_jti` của lệnh rút |
| `notification_db` | `notifications`, `delivery_attempts` | Unique `(event_id, user_id, channel)` |

`audit_log` ghi `actor_id`, `action`, `target_id`, `reason`, `created_at` trong cùng transaction với thao tác của `OPS`/`ADMIN`. Tài khoản ứng dụng chỉ có quyền `SELECT, INSERT`. Ở `wallet_db`, `wallet_status_history` và `transfer_reversals` giữ vai trò này.

Schema chi tiết được bổ sung khi bắt đầu giai đoạn tương ứng.

## Quy tắc migration

- File đã merge thì không sửa, chỉ thêm file mới.
- Thay đổi phá vỡ tương thích đi theo hai bước: mở rộng trước, thu gọn ở bản phát hành sau.
- Tài khoản DB chạy migration khác tài khoản ứng dụng dùng lúc chạy.
