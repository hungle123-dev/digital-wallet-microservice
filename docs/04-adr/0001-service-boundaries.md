# ADR-0001: Năm service, ví và sổ cái ở chung

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Nhiều thiết kế ví tách riêng account, ledger và transaction. Khi đó một lệnh chuyển tiền trải qua nhiều DB, cần saga và có khoảng thời gian số dư không khớp sổ cái.

## Quyết định

Chia thành gateway, identity, wallet, payment, notification. Số dư, sổ cái, lệnh chuyển và khoản giữ nằm chung trong `wallet-service` với một DB, nên mọi thay đổi tiền nội bộ là một transaction ACID.

## Phương án khác

- **Modular monolith:** đơn giản hơn và là lựa chọn hợp lý cho một sản phẩm mới có đội nhỏ. Không chọn vì mục tiêu dự án là thực hành microservice.
- **Tách ledger-service:** thêm lỗi phân tán vào đúng phần cần nhất quán nhất, chưa có lợi ích bù lại.

## Hệ quả

- Được: chuyển tiền đơn giản và dễ chứng minh là đúng.
- Mất: `wallet-service` là điểm tới hạn, giới hạn ghi phụ thuộc một PostgreSQL primary.
- Xem lại khi: có số đo cho thấy DB của ví là nút thắt, hoặc sổ cái phải phục vụ sản phẩm khác.
