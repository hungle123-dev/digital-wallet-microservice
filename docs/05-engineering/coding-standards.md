# Quy chuẩn code

## Cấu trúc service

`wallet-service` và `payment-service` theo kiến trúc hexagonal:

```text
com.digitalwallet.wallet
├── domain/          # Money, Wallet, LedgerTransaction; không phụ thuộc Spring hay JPA
├── application/     # use case, port, ranh giới transaction
└── adapter/
    ├── in/web/          # controller, DTO
    ├── in/scheduling/   # job định kỳ
    ├── in/messaging/    # Kafka consumer
    └── out/persistence/ # SQL, gồm cả ghi outbox
```

Cây thư mục đầy đủ và code mẫu cho từng loại file ở [source-structure.md](source-structure.md).

Phụ thuộc chỉ đi vào trong: `adapter → application → domain`. ArchUnit kiểm tra quy tắc này trong CI. Outbox publisher nằm ở `platform/common-messaging`, không viết lại trong từng service. `identity` và `notification` dùng cấu trúc đơn giản, chia theo tính năng, vì ít quy tắc nghiệp vụ.

## Quy tắc bắt buộc với tiền

1. Dùng `Money`, không truyền `long amount` trần qua ranh giới lớp.
2. Mọi thay đổi số dư đi qua một cổng ghi sổ duy nhất (`LedgerPostingService`). Không nơi nào khác được `UPDATE wallets` cột số dư.
3. `@Transactional` đặt ở tầng application. Không gọi HTTP, Kafka hay gửi email bên trong transaction.
4. Không bắt `DataIntegrityViolationException` rồi dùng tiếp transaction đó: PostgreSQL đã hủy transaction. Dùng `ON CONFLICT` hoặc rollback.
5. Lấy thời gian qua `Clock` được inject, để test được ranh giới ngày.
6. Chuyển trạng thái đi qua phương thức domain, không gọi setter.
7. Trong transaction có khóa ví, truy vấn khóa phải là lần đầu tiên nạp ví. Trước đó chỉ được tra `id` bằng projection. Persistence context của JPA có thể trả entity cũ dù SQL đã đọc dòng mới.
8. Kết quả cần được lưu dù thất bại (sai PIN, từ chối giữ tiền) là giá trị trả về, không phải exception gây rollback.
9. Khi đọc JSON, tắt tự đổi kiểu. Mặc định Jackson đổi `1000.9` thành `1000` mà không báo lỗi. Cấu hình ở [source-structure.md](source-structure.md#10-cấu-hình-applicationyml).
10. Lỗi ràng buộc DB mà code không lường trước (`CHECK`, trigger, hoặc unique không có nhánh xử lý riêng) nghĩa là một lớp kiểm tra phía trên đã sai. Trả 500 và log `ERROR`, không đổi thành lỗi nghiệp vụ.

## Java và Spring

- Constructor injection. DTO, command và event là `record`.
- Không trả entity ra API. Tắt `spring.jpa.open-in-view`.
- `ddl-auto=validate`; schema chỉ thay đổi bằng Flyway.
- Cấu hình dùng `@ConfigurationProperties` kèm validation, sai thì dừng ngay lúc khởi động.
- Mọi HTTP client có connect timeout và read timeout.
- Lỗi nghiệp vụ là exception có `code`, ánh xạ sang [Problem Details](../03-api/conventions.md#lỗi) ở một nơi.
- Không dùng `null` làm kết quả; dùng `Optional` cho giá trị trả về có thể thiếu.
- `@Transactional` chỉ rollback khi gặp unchecked exception, và không có tác dụng khi gọi từ trong cùng class. `BusinessException` là `RuntimeException`. Không bắt exception rồi bỏ qua bên trong transaction, vì phần đã ghi sẽ được commit.
- `switch` trên enum hoặc sealed type không có `default`, để thêm giá trị mới thì trình biên dịch chỉ ra chỗ thiếu.
- Định dạng bằng Spotless với google-java-format kiểu AOSP (thụt 4 khoảng trắng). Không tranh luận về format trong review.

## Nguyên lý thiết kế

Nguyên lý là công cụ để giảm chi phí thay đổi, không phải mục tiêu. Áp dụng khi chỉ ra được thay đổi cụ thể mà nó giúp.

| Nguyên lý | Áp dụng ở đây |
|---|---|
| Một lý do để thay đổi (SRP) | Tách theo *ai yêu cầu đổi*: hạn mức, cách hạch toán, định dạng API nằm ở ba class. Không tách những phần luôn đổi cùng nhau |
| Mở để mở rộng (OCP) | Thêm cổng thanh toán là thêm một lớp hiện thực `PaymentGateway`. Tập giá trị cố định như loại bút toán thì dùng enum và `switch` đủ nhánh |
| Thay thế được (LSP) | Mọi hiện thực `PaymentGateway` cùng qua một bộ contract test, gồm trường hợp timeout |
| Interface nhỏ (ISP) | `port/out` chỉ có hàm mà use case dùng |
| Đảo phụ thuộc (DIP) | `port/out` do `application` định nghĩa, `adapter` hiện thực |
| Không lặp (DRY) | Không lặp **quy tắc**. Hai service có DTO giống nhau không phải là lặp; gộp lại sẽ buộc chúng phát hành cùng nhau |
| Chưa cần thì chưa làm (YAGNI) | Không thêm interface, cấu hình hay lớp trừu tượng cho nhu cầu chưa có trong lộ trình |

## Viết hàm

- Kiểm tra điều kiện sai và thoát sớm ở đầu hàm; luồng chính không lồng trong `if`.
- Mỗi hàm giữ một mức trừu tượng. Mô tả hàm mà phải nối bằng "và" thì nên tách.
- Không dùng tham số `boolean` để chọn hành vi; tách hai hàm hoặc dùng enum.
- Hàm trả lời câu hỏi thì không đổi trạng thái. Không sửa danh sách do bên gọi truyền vào.
- Chỉ `catch` khi làm được việc có ích: đổi sang lỗi đúng tầng (giữ `cause`), thử lại, hoặc trả lời ở biên.
- Kiểu có sẵn đơn vị (`Duration`, `Money`) thay cho số trần.

## Đặt tên

| Loại | Quy ước | Ví dụ |
|---|---|---|
| Use case | Động từ + danh từ | `TransferMoneyUseCase` |
| Event | Quá khứ | `TransferCompleted` |
| Bảng, cột | `snake_case`, bảng số nhiều | `ledger_entries` |
| Migration | `V<số>__<mô_tả>.sql` | `V1__create_wallet_ledger.sql` |
| Test | Mô tả hành vi | `rejectsTransferWhenBalanceIsInsufficient` |

Code, tên và commit viết bằng tiếng Anh; tài liệu viết bằng tiếng Việt.

## Migration

- Mỗi migration chạy được khi bản code cũ vẫn đang chạy: thêm trước, chuyển dữ liệu, ngừng dùng, rồi mới xóa ở bản phát hành sau. Nhờ vậy quay lui code mà không cần quay lui schema.
- Migration đụng bảng đã có dữ liệu bắt đầu bằng `SET LOCAL lock_timeout = '3s'`. Thất bại rồi chạy lại tốt hơn là chặn mọi giao dịch.
- Trên bảng lớn, tạo index bằng `CREATE INDEX CONCURRENTLY` trong file riêng chạy ngoài transaction; thêm ràng buộc bằng `NOT VALID` rồi `VALIDATE CONSTRAINT` ở migration sau.
- Lỗi schema được sửa bằng migration mới. Không đưa dữ liệu mẫu vào migration.

## Log

- Log có cấu trúc JSON ở mọi môi trường trừ local.
- Log ID, không log nội dung nhạy cảm. Danh sách cấm ở [security.md](../02-architecture/security.md#dữ-liệu-nhạy-cảm).
- `ERROR` dành cho việc cần người xử lý. Từ chối nghiệp vụ như thiếu số dư là `INFO`.
- Một lỗi chỉ log một lần, tại nơi xử lý.
- Comment giải thích **vì sao**, không mô tả lại code.
