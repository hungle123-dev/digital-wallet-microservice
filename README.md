# Digital Wallet

Hệ thống ví điện tử theo kiến trúc microservice, viết bằng Java và Spring Boot. Người dùng có thể nạp tiền, rút tiền, chuyển tiền cho nhau và xem lịch sử giao dịch.

> **Trạng thái:** đã xong giai đoạn 1. `wallet-service` tạo ví, nạp nội bộ, chuyển tiền chống trùng lặp, xem số dư và lịch sử. Chưa có đăng nhập nên API chỉ gọi được bằng token do test ký. Mọi con số hiệu năng trong tài liệu là mục tiêu, chưa phải kết quả đo.
>
> **Phạm vi:** dự án học tập/portfolio, dùng cổng thanh toán giả lập, không xử lý tiền thật.

## Các service

| Service | Trách nhiệm |
|---|---|
| `api-gateway` | Routing, xác thực JWT, rate limit |
| `identity-service` | Tài khoản, đăng nhập, PIN, KYC giả lập, cấp token |
| `wallet-service` | Ví, số dư, sổ cái kép, chuyển tiền, giữ tiền |
| `payment-service` | Nạp/rút qua cổng thanh toán, webhook, đối soát |
| `notification-service` | Gửi thông báo từ event |

## Bắt đầu từ đâu

- Toàn bộ tài liệu: [docs/README.md](docs/README.md)
- Hiểu nhanh kiến trúc: [Tổng quan kiến trúc](docs/02-architecture/overview.md)
- Chạy thử trên máy: [Môi trường phát triển](docs/05-engineering/development.md)
- Việc tiếp theo: [Backlog giai đoạn 1](docs/07-planning/phase-1-backlog.md)
- Quy trình đóng góp: [CONTRIBUTING.md](CONTRIBUTING.md)
