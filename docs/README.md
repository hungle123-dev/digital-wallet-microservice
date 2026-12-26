# Tài liệu Digital Wallet

## Đọc theo mục đích

| Bạn muốn | Đọc |
|---|---|
| Hiểu dự án làm gì | [Tầm nhìn](01-product/vision.md) → [Yêu cầu](01-product/requirements.md) |
| Hiểu hệ thống chạy thế nào | [Kiến trúc](02-architecture/overview.md) → [Luồng nghiệp vụ](02-architecture/flows.md) |
| Bắt đầu code | [Mô hình dữ liệu](02-architecture/data-model.md) → [Cấu trúc source](05-engineering/source-structure.md) → [Quy chuẩn code](05-engineering/coding-standards.md) → [Backlog](07-planning/phase-1-backlog.md) |
| Tích hợp API | [Quy ước API](03-api/conventions.md) → [Danh mục API](03-api/endpoints.md) |
| Biết vì sao chọn cách này | [Danh sách ADR](04-adr/README.md) |

## Mục lục

**01. Sản phẩm**
- [Tầm nhìn và phạm vi](01-product/vision.md)
- [Đặc tả yêu cầu (SRS)](01-product/requirements.md)
- [Thuật ngữ](01-product/glossary.md)

**02. Kiến trúc**
- [Tổng quan](02-architecture/overview.md)
- [Mô hình dữ liệu và sổ cái](02-architecture/data-model.md)
- [Luồng nghiệp vụ](02-architecture/flows.md)
- [Bảo mật](02-architecture/security.md)

**03. API và event**
- [Quy ước API](03-api/conventions.md)
- [Danh mục API](03-api/endpoints.md)
- [Danh mục event](03-api/events.md)

**04. Quyết định kiến trúc**
- [Danh sách ADR](04-adr/README.md)

**05. Kỹ thuật**
- [Cấu trúc source code và cách viết từng file](05-engineering/source-structure.md)
- [Quy chuẩn code](05-engineering/coding-standards.md)
- [Chiến lược kiểm thử](05-engineering/testing-strategy.md)
- [Môi trường phát triển và CI](05-engineering/development.md)

**06. Vận hành**
- [Quan sát hệ thống](06-operations/observability.md)
- [Runbook](06-operations/runbook.md)

**07. Kế hoạch**
- [Lộ trình](07-planning/roadmap.md)
- [Backlog giai đoạn 1](07-planning/phase-1-backlog.md)
- [Rủi ro và câu hỏi mở](07-planning/risks.md)
- [Báo cáo review thiết kế](_meta/analysis-report.md)

## Nguồn chuẩn

Mỗi thông tin có đúng một nơi là nguồn chuẩn; nơi khác chỉ dẫn link tới.

| Thông tin | Nguồn chuẩn |
|---|---|
| Yêu cầu, hạn mức nghiệp vụ | [requirements.md](01-product/requirements.md) |
| Schema, bất biến, cách hạch toán | [data-model.md](02-architecture/data-model.md) |
| Trạng thái và luồng xử lý | [flows.md](02-architecture/flows.md) |
| Mã lỗi | [conventions.md](03-api/conventions.md) |
| Lý do của quyết định | [ADR](04-adr/README.md) |

Khi có code, Flyway migration và OpenAPI sinh từ code là nguồn chuẩn cho chi tiết schema và API. Tài liệu ở đây giữ phần ý nghĩa và lý do.
