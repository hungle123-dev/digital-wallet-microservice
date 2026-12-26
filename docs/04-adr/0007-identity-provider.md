# ADR-0007: Tự xây identity-service

- **Trạng thái:** Đã chấp nhận
- **Ngày:** 2026-12-26

## Bối cảnh

Hệ thống cần đăng nhập, PIN giao dịch, token step-up gắn nội dung và xác thực giữa service.

## Quyết định

Tự xây `identity-service` trên Spring Security. Token người dùng và step-up được ký bằng `JwtEncoder`. Service token được cấp qua client credentials của Spring Authorization Server. Tất cả dùng chung bộ khóa JWKS. Không tự viết thuật toán mật mã hay bộ xử lý JWT.

## Phương án khác

- **Keycloak:** nên là lựa chọn mặc định cho sản phẩm thật vì đã được kiểm chứng, có MFA và quản trị sẵn. Không chọn vì PIN và step-up gắn nội dung vẫn phải tự làm, và dự án muốn thực hành phần này.

## Hệ quả

- Được: kiểm soát trọn luồng step-up, ít thành phần phải chạy.
- Mất: phải tự chịu trách nhiệm về xoay token, khóa tài khoản, khôi phục mật khẩu.
- Xem lại khi: dự án hướng tới người dùng thật.
