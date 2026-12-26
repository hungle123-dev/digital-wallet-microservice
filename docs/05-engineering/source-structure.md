# Cấu trúc source code và cách viết từng file

Tài liệu này trả lời hai câu hỏi: **file này đặt ở đâu** và **bên trong viết gì**. Quy tắc chung nằm ở [quy chuẩn code](coding-standards.md).

Code mẫu lấy từ luồng chuyển tiền. Nó đã được biên dịch với Spring Framework 7.1 và chạy thử phần nghiệp vụ bằng dữ liệu giả trong bộ nhớ; phần SQL và HTTP sẽ được kiểm chứng ở WAL-02 đến WAL-06. Riêng `application.yml` là file thật đã chạy. Một số hàm được viết gọn trên một dòng và lược bỏ `import` để dễ đọc; Spotless sẽ định dạng lại khi đưa vào repo.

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
    │   │   │   ├── Money.java
    │   │   │   ├── Wallet.java  WalletStatus.java
    │   │   │   ├── LedgerTransaction.java  LedgerEntry.java
    │   │   │   ├── AccountType.java  Direction.java
    │   │   │   └── BusinessException.java  ErrorCode.java
    │   │   ├── application/
    │   │   │   ├── port/in/     # việc service làm được
    │   │   │   │   ├── TransferMoneyUseCase.java
    │   │   │   │   ├── TransferMoneyCommand.java
    │   │   │   │   └── TransferOutcome.java  TransferView.java
    │   │   │   ├── port/out/    # thứ service cần từ bên ngoài
    │   │   │   │   ├── WalletRepository.java
    │   │   │   │   ├── LedgerRepository.java
    │   │   │   │   ├── TransferRepository.java
    │   │   │   │   ├── IdempotencyStore.java
    │   │   │   │   └── EventOutbox.java
    │   │   │   └── service/
    │   │   │       ├── TransferMoneyService.java
    │   │   │       ├── LedgerPostingService.java
    │   │   │       └── TransferLimits.java
    │   │   ├── adapter/
    │   │   │   ├── in/web/      # API công khai, nội bộ, vận hành
    │   │   │   ├── in/scheduling/   # job kiểm tra bất biến
    │   │   │   ├── in/messaging/    # Kafka consumer (giai đoạn 3)
    │   │   │   └── out/persistence/ # SQL, gồm cả ghi outbox
    │   │   └── config/          # Clock, properties, security
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/V1__create_wallet_ledger.sql
    └── test/java/com/digitalwallet/wallet/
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
public record Money(long amount, Currency currency) {

    public Money {
        Objects.requireNonNull(currency);
        if (amount < 0) throw new IllegalArgumentException("amount must not be negative");
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(amount, other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(amount, other.amount), currency);
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return amount < other.amount;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) throw new IllegalArgumentException("currency mismatch");
    }
}
```

### 2. Đối tượng có quy tắc: `domain/Wallet.java`

Không có setter. Số dư chỉ đổi qua `apply`, nơi quy tắc được kiểm tra.

```java
public final class Wallet {

    private final UUID id;
    private final WalletStatus status;
    private Money available;
    private Money held;

    public Wallet(UUID id, WalletStatus status, Money available, Money held) {
        this.id = id;
        this.status = status;
        this.available = available;
        this.held = held;
    }

    public void requireActive() {
        if (status != WalletStatus.ACTIVE) throw new BusinessException(ErrorCode.WALLET_NOT_ACTIVE);
    }

    /** User accounts are liabilities: credit increases them, debit decreases them. */
    public Money apply(LedgerEntry entry) {
        return switch (entry.account()) {
            case USER_AVAILABLE -> available = next(available, entry);
            case USER_HELD -> held = next(held, entry);
            case GATEWAY_CLEARING -> throw new IllegalArgumentException("not a wallet account");
        };
    }

    private static Money next(Money balance, LedgerEntry entry) {
        if (entry.direction() == Direction.CREDIT) return balance.plus(entry.money());
        if (balance.isLessThan(entry.money())) throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        return balance.minus(entry.money());
    }

    public UUID id() { return id; }
    public Money available() { return available; }
    public Money held() { return held; }
}
```

### 3. Bất biến trong constructor: `domain/LedgerTransaction.java`

Không thể tạo ra giao dịch lệch hoặc trộn tiền tệ. Factory method như `transfer` đặt tên cho từng cách hạch toán.

```java
public record LedgerTransaction(UUID id, String type, UUID referenceId, List<LedgerEntry> entries) {

    public LedgerTransaction {
        entries = List.copyOf(entries);
        if (entries.size() < 2) throw new IllegalArgumentException("at least two entries required");
        if (entries.stream().map(e -> e.money().currency()).distinct().count() != 1)
            throw new IllegalArgumentException("mixed currencies");
        if (sum(entries, DEBIT) != sum(entries, CREDIT))
            throw new IllegalArgumentException("unbalanced transaction");
    }

    public static LedgerTransaction transfer(UUID transferId, UUID from, UUID to, Money money) {
        return new LedgerTransaction(UUID.randomUUID(), "TRANSFER", transferId, List.of(
                new LedgerEntry(from, USER_AVAILABLE, DEBIT, money),
                new LedgerEntry(to, USER_AVAILABLE, CREDIT, money)));
    }

    private static long sum(List<LedgerEntry> entries, Direction direction) {
        return entries.stream()
                .filter(e -> e.direction() == direction)
                .mapToLong(e -> e.money().amount())
                .reduce(0, Math::addExact);
    }
}
```

### 4. Port: interface nhỏ, nói rõ cam kết

Comment chỉ ghi điều chữ ký hàm không thể hiện, như thứ tự khóa.

```java
public interface WalletRepository {
    Optional<UUID> findIdByUser(UUID userId, Currency currency);

    /** Locks rows in ascending id order and returns the state read after locking. */
    Map<UUID, Wallet> lockAll(Collection<UUID> walletIds);

    void saveBalances(Wallet wallet);
}
```

### 5. Use case: `application/service/TransferMoneyService.java`

Đọc từ trên xuống phải thấy đúng [luồng thiết kế](../02-architecture/flows.md#chuyển-tiền). `@Transactional` đặt tại đây.

```java
@Override
@Transactional
public TransferOutcome transfer(TransferMoneyCommand command) {
    UUID transferId = UUID.randomUUID();
    Optional<TransferView> previous = idempotency.claim(command, transferId);
    if (previous.isPresent()) return new TransferOutcome(previous.get(), true);

    if (command.fromUserId().equals(command.toUserId()))
        throw new BusinessException(ErrorCode.SELF_TRANSFER_NOT_ALLOWED);

    Money money = command.money();
    UUID from = walletIdOf(command.fromUserId(), money);
    UUID to = walletIdOf(command.toUserId(), money);

    // Balance and daily total are only trustworthy after both rows are locked.
    Map<UUID, Wallet> locked = wallets.lockAll(List.of(from, to));
    locked.values().forEach(Wallet::requireActive);
    LocalDate today = LocalDate.now(clock.withZone(BUSINESS_ZONE));
    requireWithinLimits(money.amount(), transfers.totalSentOn(from, today));

    TransferView transfer = new TransferView(transferId, "COMPLETED", command.toUserId(),
            money.amount(), money.currency().getCurrencyCode(), command.note(), clock.instant());
    transfers.insert(transfer, from, to, today);
    posting.post(LedgerTransaction.transfer(transferId, from, to, money), locked);
    outbox.transferCompleted(transfer, command.fromUserId());
    idempotency.complete(command, transfer);
    return new TransferOutcome(transfer, false);
}
```

Kiểm tra KYC và step-up token được thêm ở giai đoạn 2, ngay sau bước idempotency.

### 6. Nơi duy nhất đổi số dư: `LedgerPostingService.java`

`Propagation.MANDATORY` khiến việc gọi hàm này ngoài transaction thất bại ngay.

```java
@Transactional(propagation = Propagation.MANDATORY)
public void post(LedgerTransaction transaction, Map<UUID, Wallet> lockedWallets) {
    Map<LedgerEntry, Long> balanceAfter = new HashMap<>();
    for (LedgerEntry entry : transaction.entries()) {
        if (entry.walletId() == null) continue;
        balanceAfter.put(entry, lockedWallets.get(entry.walletId()).apply(entry).amount());
    }
    ledger.append(transaction, balanceAfter);
    lockedWallets.values().forEach(wallets::saveBalances);
}
```

### 7. Controller: mỏng

Chỉ lấy dữ liệu, gọi use case, trả response. Không có `if` nghiệp vụ. `userId` lấy từ token.

```java
@PostMapping
ResponseEntity<TransferView> create(
        @AuthenticationPrincipal Jwt jwt,
        @RequestHeader("Idempotency-Key") @Size(min = 16, max = 64) String idempotencyKey,
        @Valid @RequestBody TransferRequest request) {
    TransferOutcome outcome = transferMoney.transfer(new TransferMoneyCommand(
            UUID.fromString(jwt.getSubject()),
            request.toUserId(),
            new Money(request.amount(), Currency.getInstance(request.currency())),
            request.note(),
            idempotencyKey));
    var response = ResponseEntity.created(URI.create("/v1/transfers/" + outcome.transfer().id()));
    if (outcome.replayed()) response.header("Idempotency-Replayed", "true");
    return response.body(outcome.transfer());
}
```

Request là `record` riêng, kèm kiểm tra định dạng:

```java
public record TransferRequest(
        @NotNull UUID toUserId,
        @Positive long amount,
        @NotNull @Pattern(regexp = "VND") String currency,
        @Size(max = 140) String note) {}
```

`ApiExceptionHandler` là nơi duy nhất đổi `ErrorCode` thành HTTP status, bằng một `switch` không có `default`. `domain` không biết HTTP tồn tại.

### 8. Repository: `adapter/out/persistence/JdbcWalletRepository.java`

Đường ghi tiền dùng `JdbcClient` với SQL tường minh, không dùng entity JPA. Nhờ vậy thấy rõ câu lệnh khóa và không gặp lỗi persistence context trả số dư cũ. JPA dùng được cho phần CRUD không khóa.

```java
@Override
public Map<UUID, Wallet> lockAll(Collection<UUID> walletIds) {
    Map<UUID, Wallet> result = new LinkedHashMap<>();
    jdbc.sql("""
                    SELECT id, status, currency, available_balance, held_balance
                    FROM wallets WHERE id IN (:ids) ORDER BY id FOR UPDATE
                    """)
            .param("ids", walletIds)
            .query((rs, rowNum) -> toWallet(rs))
            .list()
            .forEach(wallet -> result.put(wallet.id(), wallet));
    return result;
}
```

### 9. Migration: `db/migration/V1__create_wallet_ledger.sql`

Nội dung theo [DDL tham chiếu](../02-architecture/data-model.md#ddl-tham-chiếu), thêm trigger và phân quyền. Đã merge thì không sửa, chỉ thêm `V2__...`.

### 10. Cấu hình: `application.yml`

Không chứa secret. Hạn mức nằm ở đây để đổi được mà không sửa code.

```yaml
spring:
  application:
    name: wallet-service
  # Lets `spring-boot:run` pick up the same .env that Compose uses. Real environment variables win.
  config:
    import: "optional:file:.env[.properties],optional:file:../../.env[.properties]"
  datasource:
    url: ${WALLET_DB_URL}
    username: ${WALLET_DB_USER}
    password: ${WALLET_DB_PASSWORD}
    hikari:
      maximum-pool-size: 10
      # The default of 30 s would keep callers hanging while the database is down.
      connection-timeout: 3000
      connection-init-sql: >-
        SET lock_timeout = '3s';
        SET statement_timeout = '5s';
        SET idle_in_transaction_session_timeout = '10s'
  # Migrations run as the schema owner; the runtime account must not be able to change the schema.
  flyway:
    user: ${WALLET_DB_OWNER}
    password: ${WALLET_DB_OWNER_PASSWORD}
  jackson:
    # Jackson's defaults silently turn 1000.9 and "1000" into 1000.
    deserialization:
      accept-float-as-int: false
    mapper:
      allow-coercion-of-scalars: false
  lifecycle:
    timeout-per-shutdown-phase: 20s

server:
  port: 8082

management:
  server:
    port: 9082
  endpoints:
    web:
      exposure:
        include: health,prometheus
  endpoint:
    health:
      show-details: never
      show-components: never
      probes:
        enabled: true
      group:
        readiness:
          include: readinessState,db
wallet:                       # thêm ở WAL-05
  transfer-limits:
    min-per-transfer: 1000
    max-per-transfer: 20000000
    max-per-day: 50000000
```

- Ba timeout của PostgreSQL chặn ba kiểu treo khác nhau: chờ khóa, câu lệnh chạy lâu, và transaction mở rồi bỏ đó. Job kiểm tra bất biến cần lâu hơn thì tự đặt `SET LOCAL statement_timeout`.
- Hai dòng `jackson` khiến `1000.9` và `"1000"` bị từ chối thay vì bị tự đổi thành `1000`. Trường `amount` bị thiếu thành `0` và do `@Positive` chặn.

### 11. Test

Đặt cùng package với code được test. Tên test mô tả hành vi.

| File | Kiểm tra | Cần Spring? |
|---|---|---|
| `domain/WalletTest` | Không cho trừ quá số dư | Không |
| `domain/LedgerTransactionTest` | Từ chối giao dịch lệch | Không |
| `application/TransferMoneyIT` | Lưu đủ transfer, bút toán, outbox; T-07 | Có, PostgreSQL thật |
| `adapter/out/persistence/LedgerSchemaIT` | T-08: trigger và quyền DB | Có, PostgreSQL thật |
| `application/TransferConcurrencyIT` | T-01 đến T-06, T-17 | Có, PostgreSQL thật |
| `adapter/in/web/TransferControllerIT` | 401, 404, 422, header bắt buộc; `amount` là số lẻ, chuỗi, thiếu hoặc âm đều nhận 400 | Có |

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
