# Đóng góp

## Quy trình

1. Chọn một mục trong [backlog](docs/07-planning/phase-1-backlog.md), kiểm tra các yêu cầu liên quan trong [SRS](docs/01-product/requirements.md).
2. Tạo nhánh từ `main`: `feat/WAL-12-transfer-api`, `fix/WAL-30-lock-order`.
3. Viết code theo [quy chuẩn](docs/05-engineering/coding-standards.md) và test theo [chiến lược kiểm thử](docs/05-engineering/testing-strategy.md).
4. Cập nhật tài liệu trong cùng PR nếu thay đổi API, event, schema hoặc hành vi.
5. Mở PR, đợi CI xanh, tự review theo checklist rồi squash merge.

`main` luôn ở trạng thái build được. Nhánh sống ngắn, tốt nhất dưới 3 ngày.

## Commit

Theo Conventional Commits: `<type>(<scope>): <mô tả>`.

- `type`: `feat`, `fix`, `refactor`, `test`, `docs`, `build`, `ci`, `chore`
- `scope`: `wallet`, `identity`, `payment`, `notification`, `gateway`, `platform`

Ví dụ: `feat(wallet): lock wallets in id order during transfer`

## Definition of Done

- [ ] Đạt mọi tiêu chí chấp nhận của mục backlog
- [ ] Có test cho luồng đúng, luồng lỗi, và gửi lặp nếu là thao tác ghi
- [ ] Thay đổi liên quan đến tiền có test chứng minh các [bất biến](docs/02-architecture/data-model.md#bất-biến) vẫn đúng
- [ ] Migration chạy được trên DB trống và trên DB ở phiên bản trước
- [ ] Log không chứa dữ liệu nhạy cảm; có metric cho luồng mới
- [ ] Tài liệu và ADR được cập nhật nếu cần
- [ ] CI xanh

## Khi nào cần ADR

Khi quyết định khó đảo ngược, ảnh hưởng hơn một service, hoặc người đọc sau này sẽ hỏi "vì sao lại làm thế". Dùng [mẫu ADR](docs/04-adr/template.md). ADR đã chấp nhận thì không sửa nội dung quyết định; muốn đổi thì viết ADR mới thay thế.
