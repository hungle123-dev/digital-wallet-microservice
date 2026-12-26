# ADR-0008: Java 25, Spring Boot 4.2, Maven, PostgreSQL

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Dự án mới nên không bị ràng buộc phiên bản cũ. Tại ngày viết, Maven Central có Spring Boot 4.2.1 và Spring Cloud 2026.0.1; bản Spring Cloud này được build với Spring Boot 4.2.1.

## Quyết định

- Java 25 LTS, Spring Boot 4.2.x, Spring Cloud 2026.0.x.
- Maven Wrapper, multi-module trong một repo. Không cần cài Maven.
- PostgreSQL 18 cho mọi service cần lưu trữ, mỗi service một DB. Tối thiểu là bản 15 do schema dùng `UNIQUE NULLS NOT DISTINCT`.
- Toàn bộ đường ghi tiền, idempotency và outbox dùng SQL tường minh qua `JdbcClient`. JPA chỉ dùng cho phần CRUD không khóa.
- `api-gateway` dùng bản WebMVC của Spring Cloud Gateway để cả hệ thống theo một mô hình lập trình. Bộ lọc rate limit của bản này dựa trên Bucket4j, kho đếm đặt ở Redis.
- Bật virtual threads chỉ sau khi đo; connection pool vẫn là giới hạn thật.

## Phương án khác

- **Gradle:** build nhanh hơn ở repo lớn. Maven được chọn vì quen thuộc và cấu hình khai báo dễ đọc.
- **Gateway bản WebFlux:** có sẵn rate limiter dùng Redis, nhưng thêm mô hình reactive cho riêng một service.
- **WebFlux cho các service nghiệp vụ:** JPA và JDBC là blocking, còn nút thắt chính là khóa dòng trong DB.
- **MongoDB:** không có lợi thế cho dữ liệu cần ràng buộc và transaction chặt.
- **Mỗi service một repo:** thêm chi phí phối hợp mà một người hoặc đội nhỏ không cần.

## Hệ quả

- Được: có thời gian hỗ trợ dài và API mới nhất.
- Mất: một số thư viện hoặc bài hướng dẫn có thể chưa theo kịp Spring Boot 4. Phải kiểm tra tương thích của Resilience4j và springdoc khi dựng khung, và của Bucket4j với Redis khi dựng gateway.
