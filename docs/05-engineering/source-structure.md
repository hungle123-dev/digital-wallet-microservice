# Cấu trúc source code và cách viết từng file

Tài liệu này trả lời hai câu hỏi: **file này đặt ở đâu** và **bên trong viết gì**. Quy tắc chung nằm ở [quy chuẩn code](coding-standards.md).

Ví dụ là code thật của `wallet-service`. Tài liệu chỉ trích đoạn đáng chú ý và dẫn link tới file, vì chép lại cả file thì sớm muộn cũng lệch.

## Toàn bộ repo

```text
digital-wallet/
├── pom.xml                      # phiên bản và plugin chung, không có code
├── mvnw, mvnw.cmd, .mvn/
├── .env.example
├── .github/workflows/ci.yml
├── platform/                    # chỉ code kỹ thuật, không có nghiệp vụ
│   ├── common-web/              # lỗi chung, trace, cấu hình bảo mật
│   └── common-messaging/        # envelope, outbox publisher, inbox (giai đoạn 3)
├── services/
│   ├── wallet-service/          # hexagonal
│   ├── payment-service/         # hexagonal
│   ├── identity-service/        # chia theo tính năng
│   ├── notification-service/    # chia theo tính năng
│   └── api-gateway/             # gần như chỉ có cấu hình
├── tools/payment-simulator/
├── deploy/compose/compose.yml
├── tests/{e2e,load}/
└── docs/
```

Chỉ tạo module khi tới giai đoạn cần nó. Giai đoạn 1 chỉ có `common-web` và `wallet-service`.

## `wallet-service`

```text
services/wallet-service/
├── pom.xml
├── Dockerfile
└── src/
    ├── main/
    │   ├── java/com/digitalwallet/wallet/
    │   │   ├── WalletServiceApplication.java
    │   │   ├── domain/
    │   │   │   ├── Money.java  Wallet.java  WalletStatus.java
    │   │   │   ├── LedgerTransaction.java  LedgerEntry.java
    │   │   │   ├── AccountType.java  Direction.java  TransactionType.java
    │   │   │   ├── TransferStatus.java  Invariant.java
    │   │   │   └── BusinessException.java  ErrorCode.java
    │   │   ├── application/
    │   │   │   ├── port/in/     # việc service làm được
    │   │   │   │   ├── CreateWalletUseCase.java  TopUpWalletUseCase.java
    │   │   │   │   ├── TransferMoneyUseCase.java  CheckInvariantsUseCase.java
    │   │   │   │   ├── WalletQueries.java
    │   │   │   │   └── ...Command.java  ...View.java  TransferOutcome.java  EntryPage.java
    │   │   │   ├── port/out/    # thứ service cần từ bên ngoài
    │   │   │   │   ├── WalletRepository.java  LedgerRepository.java
    │   │   │   │   ├── TransferRepository.java  LedgerAudit.java
    │   │   │   │   └── IdempotencyStore.java  EventOutbox.java
    │   │   │   └── service/     # hiện thực port/in
    │   │   │       ├── TransferMoneyService.java  LedgerPostingService.java
    │   │   │       └── TransferLimits.java  BusinessCalendar.java  ...
    │   │   ├── adapter/
    │   │   │   ├── in/web/      # API công khai, nội bộ, vận hành
    │   │   │   ├── in/scheduling/   # job kiểm tra bất biến
    │   │   │   ├── in/messaging/    # Kafka consumer (giai đoạn 3)
    │   │   │   └── out/persistence/ # SQL, gồm cả ghi outbox
    │   │   └── config/          # Clock, bảo mật, lịch chạy, dịch lỗi SQL
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/V1__create_wallet_ledger.sql
    └── test/java/com/digitalwallet/wallet/
        ├── WalletIntegrationTest.java   # annotation chung: một service, một PostgreSQL thật
        ├── WalletFixture.java  TestIdentity.java  Concurrently.java
        ├── domain/              # unit, không Spring
        ├── application/         # integration với PostgreSQL thật
        ├── adapter/in/web/      # HTTP, phân quyền, mã lỗi
        └── ArchitectureTest.java
```

### Mỗi folder viết gì

| Folder | Viết | Không viết |
|---|---|---|
| `domain` | Quy tắc luôn đúng, bằng Java thuần | Annotation Spring/JPA, SQL, HTTP |
| `application/port/in` | Interface và `record` đầu vào, đầu ra của use case | Logic |
| `application/port/out` | Interface mô tả thứ cần, theo ngôn ngữ nghiệp vụ | Kiểu của JDBC, Kafka |
| `application/service` | Thứ tự các bước và ranh giới transaction | SQL, `HttpStatus`, gọi mạng trong transaction |
| `adapter/in` | Đổi HTTP hoặc message thành command | Quy tắc nghiệp vụ |
| `adapter/out` | Hiện thực `port/out` | Quyết định nghiệp vụ |
| `config` | Tạo bean, đọc cấu hình | Logic |

Khi phân vân, hỏi: *đổi PostgreSQL hoặc REST sang thứ khác thì đoạn này có đổi không?* Có thì thuộc `adapter`. Không, và nó là quy tắc thì thuộc `domain`; là trình tự xử lý thì thuộc `application`.

### Một request đi qua các file

```mermaid
flowchart LR
    C["TransferController"] --> U["TransferMoneyUseCase"]
    U -.-> S["TransferMoneyService"]
    S --> D["Wallet, LedgerTransaction"]
    S --> P["LedgerPostingService"]
    S --> R["port/out"]
    P --> R
    R -.-> J["JdbcWalletRepository"]
    J --> DB[("wallet_db")]
```

Nét đứt là quan hệ interface và lớp hiện thực.

## Cách viết từng loại file

### 1. Value object: `domain/Money.java`

Là `record`, tự từ chối giá trị sai ngay trong constructor. Đã có `Money` trong tay thì nó hợp lệ.

```java
public Money {
    Objects.requireNonNull(currency);
    if (amount < 0 || amount > MAX_AMOUNT) {
        throw new IllegalArgumentException("amount out of range: " + amount);
    }
}
```

Xem [Money.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/domain/Money.java).

### 2. Đối tượng có quy tắc: `domain/Wallet.java`

Không có setter. Số dư chỉ đổi qua `apply`, nơi quy tắc được kiểm tra.

```java
/** Returns the new balance of the account the entry belongs to. */
public Money apply(LedgerEntry entry) { ... }
```

Xem [Wallet.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/domain/Wallet.java).

### 3. Bất biến trong constructor: `domain/LedgerTransaction.java`

Không thể tạo ra giao dịch lệch hoặc trộn tiền tệ. Factory method như `transfer` đặt tên cho từng cách hạch toán.

```java
if (total(entries, DEBIT) != total(entries, CREDIT)) {
    throw new IllegalArgumentException("debits and credits differ");
}
```

Xem [LedgerTransaction.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/domain/LedgerTransaction.java).

### 4. Port: interface nhỏ, nói rõ cam kết

Comment chỉ ghi điều chữ ký hàm không thể hiện, như thứ tự khóa.

```java
/** Locks the wallets in ascending id order and returns the state read after locking. */
Map<UUID, Wallet> lockAll(Collection<UUID> walletIds);
```

Xem [WalletRepository.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/application/port/out/WalletRepository.java).

### 5. Use case: `application/service/TransferMoneyService.java`

Đọc từ trên xuống phải thấy đúng [luồng thiết kế](../02-architecture/flows.md#chuyển-tiền). `@Transactional` đặt tại đây.

```java
// Status, balances and the daily total are only trustworthy once both rows are locked.
Map<UUID, Wallet> locked = wallets.lockAll(List.of(from, to));
locked.values().forEach(Wallet::requireActive);
LocalDate today = calendar.today();
requireWithinLimits(money, transfers.totalSentOn(today, from));

TransferView transfer = completedTransfer(transferId, command);
transfers.insert(transfer, from, to, today);
posting.post(LedgerTransaction.transfer(transferId, from, to, money), locked);
outbox.transferCompleted(transfer);
```

Xem [TransferMoneyService.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/application/service/TransferMoneyService.java).

Kiểm tra KYC và step-up token được thêm ở giai đoạn 2, ngay sau bước idempotency.

### 6. Nơi duy nhất đổi số dư: `LedgerPostingService.java`

`Propagation.MANDATORY` khiến việc gọi hàm này ngoài transaction thất bại ngay.

```java
@Transactional(propagation = Propagation.MANDATORY)
public void post(LedgerTransaction transaction, Map<UUID, Wallet> lockedWallets) { ... }
```

Xem [LedgerPostingService.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/application/service/LedgerPostingService.java).

### 7. Controller: mỏng

Chỉ lấy dữ liệu, gọi use case, trả response. Không có `if` nghiệp vụ. `userId` lấy từ token.

- [TransferController.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/adapter/in/web/TransferController.java): request được đổi thành command bằng `request.toCommand(...)`.
- [TransferRequest.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/adapter/in/web/TransferRequest.java): request là `record` riêng, kèm kiểm tra định dạng.
- [TransferTelemetry.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/adapter/in/web/TransferTelemetry.java): metric và log của lệnh chuyển, đo ở ngoài transaction để tính cả lúc commit.

`ApiExceptionHandler` là nơi duy nhất đổi `ErrorCode` thành HTTP status, bằng một `switch` không có `default`. `domain` không biết HTTP tồn tại.

### 8. Repository: `adapter/out/persistence/JdbcWalletRepository.java`

Đường ghi tiền dùng `JdbcClient` với SQL tường minh, không dùng entity JPA. Nhờ vậy thấy rõ câu lệnh khóa và không gặp lỗi persistence context trả số dư cũ. JPA dùng được cho phần CRUD không khóa.

```sql
SELECT id, status, currency, available_balance, held_balance
FROM wallets
WHERE id IN (:ids)
ORDER BY id
FOR UPDATE
```

Dùng `.list()`, không dùng `.stream()` của `JdbcClient`: stream đó giữ `ResultSet` mở cho tới khi được đóng. Xem [JdbcWalletRepository.java](../../services/wallet-service/src/main/java/com/digitalwallet/wallet/adapter/out/persistence/JdbcWalletRepository.java).

### 9. Migration: `db/migration/V1__create_wallet_ledger.sql`

Bảng, ràng buộc, trigger và phân quyền theo [thiết kế schema](../02-architecture/data-model.md#schema). Đã merge thì không sửa, chỉ thêm `V2__...`.

### 10. Cấu hình: `application.yml`

Không chứa secret. Hạn mức nằm ở đây để đổi được mà không sửa code.

Xem [application.yml](../../services/wallet-service/src/main/resources/application.yml). Vài lựa chọn đáng chú ý:

- Ba timeout của PostgreSQL chặn ba kiểu treo khác nhau: chờ khóa, câu lệnh chạy lâu, và transaction mở rồi bỏ đó. Job kiểm tra bất biến cần lâu hơn thì tự đặt `SET LOCAL statement_timeout`.
- Hai dòng `jackson` khiến `1000.9` và `"1000"` bị từ chối thay vì bị tự đổi thành `1000`. Trường `amount` bị thiếu thành `0` và do `@Positive` chặn.

### 11. Test

Đặt cùng package với code được test. Tên test mô tả hành vi.

| File | Kiểm tra | Cần Spring? |
|---|---|---|
| `domain/*Test` | Quy tắc tiền: tràn số, trộn tiền tệ, thiếu số dư, giao dịch lệch | Không |
| `application/service/*Test` | Biên hạn mức, ranh giới ngày theo giờ Việt Nam | Không |
| `application/TransferMoneyIT` | Từng bước ghi, từ chối, T-05, T-07 | Có |
| `application/TransferConcurrencyIT` | T-01 đến T-04, T-06, T-17 | Có |
| `adapter/out/persistence/LedgerSchemaIT` | T-08: trigger và quyền DB | Có |
| `adapter/in/web/AuthenticationIT` | Token nào được chấp nhận | Có |
| `adapter/in/web/*ApiIT` | Mã lỗi, phân quyền, dữ liệu sai định dạng | Có |

Mọi integration test gắn `@WalletIntegrationTest` để dùng chung một ứng dụng và một PostgreSQL, nên thêm lớp test gần như không tốn thời gian. Đổi lại, mỗi test tự tạo người dùng của mình và không được giả định bảng đang trống.

## Thứ tự viết một tính năng

1. `domain` và unit test
2. `port/in`, `port/out`
3. `application/service`
4. Migration và `adapter/out`, kèm integration test
5. `adapter/in`, kèm test HTTP và phân quyền
6. Test đồng thời, metric, tài liệu

Viết từ trong ra ngoài giúp quy tắc tiền được chứng minh trước khi có API gọi vào.

## Các module còn lại

### `payment-service`: hexagonal

```text
com.digitalwallet.payment
├── domain/              # Topup, Withdrawal: máy trạng thái, từ chối chuyển trạng thái sai
├── application/
│   ├── port/out/        # PaymentGateway, WalletClient, WithdrawalRepository
│   └── service/         # CreateTopupService, AdvanceWithdrawalService
└── adapter/
    ├── in/web/          # API và webhook
    ├── in/scheduling/   # worker phục hồi, đối soát
    └── out/{gateway,wallet,persistence}/
```

Mỗi cổng thanh toán là một lớp hiện thực `PaymentGateway`. Worker chỉ chọn lệnh đến hạn rồi gọi service; lời gọi mạng nằm giữa hai transaction ngắn.

### `identity-service` và `notification-service`: chia theo tính năng

```text
com.digitalwallet.identity
├── auth/          # AuthController, AuthService, RefreshTokenRepository
├── pin/           # PinController, PinService, PinCredential
├── kyc/
├── user/
├── token/         # ký JWT, JWKS
└── config/
```

Mỗi folder có đủ controller, service, repository. Không cần port vì quy tắc ít và gắn chặt với DB. Notification tương tự, gồm `consumer/`, `template/`, `delivery/`.

### `api-gateway`

Gồm `application.yml` khai báo route và `config/` cho bảo mật, rate limit. Có `if` về nghiệp vụ ở đây là sai chỗ.

### `platform`

Chỉ đưa code vào khi có ít nhất hai service dùng và nó không nhắc tới ví, lệnh nạp hay người dùng.

## Lỗi hay gặp

| Đừng | Vì sao | Thay bằng |
|---|---|---|
| Đặt logic trong controller | Không dùng lại và khó test | `application/service` |
| Trả entity ra API | Đổi cột làm vỡ API, dễ lộ dữ liệu | `record` riêng |
| `wallet.setBalance(...)` | Bỏ qua sổ cái | `LedgerPostingService.post` |
| Gọi HTTP trong `@Transactional` | Giữ khóa trong lúc chờ mạng | Commit rồi mới gọi |
| Gọi hàm `@Transactional` trong cùng class | Lời gọi không qua proxy nên annotation không có tác dụng | Tách sang class khác |
| Folder `utils`, `common` trong service | Thành nơi chứa mọi thứ | Đặt cạnh nơi dùng |
| Interface cho mọi class | Thêm file mà không thêm giá trị | Chỉ dùng ở ranh giới `port` |
