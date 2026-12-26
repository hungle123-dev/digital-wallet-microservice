# Quan sát hệ thống

## Trace và log

- OpenTelemetry truyền `traceparent` qua HTTP và Kafka header.
- Mọi dòng log có `timestamp`, `level`, `service`, `traceId`, `spanId`; thêm `transferId` hoặc `paymentId` khi có.
- `traceId` có trong response lỗi để người dùng gửi cho vận hành.

## Metric nghiệp vụ

| Metric | Loại | Nhãn |
|---|---|---|
| `wallet.transfers` | Timer, gồm cả số lượng | `outcome` (`completed`, `replayed`, `rejected`, `failed`), `code` |
| `wallet.lock.timeouts` | Counter | |
| `wallet.invariant.violations` | Gauge | `invariant` |
| `wallet.holds.oldest.age` | Gauge | |
| `outbox.pending` | Gauge | `service` |
| `outbox.oldest.age` | Gauge | `service` |
| `payment.operations` | Counter | `type`, `status` |
| `payment.needs.review` | Gauge | `type` |
| `payment.gateway.duration` | Timer | `operation`, `outcome` |
| `reconciliation.mismatches` | Gauge | `type` |
| `payment.discrepancies.open` | Gauge | `type` |
| `payment.unallocated.amount` | Gauge | `currency` |
| `identity.lockouts` | Counter | `type` |

Không dùng `userId`, `walletId` hay `transferId` làm nhãn: số giá trị không giới hạn sẽ làm quá tải Prometheus. Các ID này nằm ở log và trace.

Timer xuất histogram có mốc đúng tại các ngưỡng cần so: 100, 200 và 500 ms. Thiếu mốc thì p95 chỉ là số nội suy. p95 của nhiều instance được tính từ tổng các bucket, không lấy trung bình p95 của từng instance.

`wallet.invariant.violations` là `NaN` khi chưa kiểm tra hoặc lần kiểm tra gần nhất bị lỗi, để "chưa biết" không bị hiểu nhầm là "không có vi phạm". Vì vậy cảnh báo cần thêm điều kiện: không có giá trị trong 2 giờ.

## Mục tiêu dịch vụ

| SLI | Tốt nghĩa là |
|---|---|
| Khả dụng của chuyển tiền | Không trả 5xx. Từ chối như thiếu số dư là câu trả lời **đúng**, nên tính là tốt |
| Độ trễ của chuyển tiền | Dưới 200 ms, chỉ tính request không lỗi 5xx |
| Độ tươi của event | Gửi tới Kafka trong 5 giây |

Mức phần trăm cho từng SLI được chốt ở giai đoạn 5, sau khi có số đo. Bất biến về tiền **không** phải SLO: một vi phạm đã là sự cố, không có "tỷ lệ cho phép".

## Cảnh báo

| Cảnh báo | Điều kiện | Mức | Runbook |
|---|---|---|---|
| Vi phạm bất biến | `wallet.invariant.violations > 0` | Khẩn cấp | [RB-01](runbook.md#rb-01-vi-phạm-bất-biến) |
| Tỷ lệ 5xx cao | > 1% trong 5 phút | Cao | [RB-02](runbook.md#rb-02-tỷ-lệ-5xx-hoặc-độ-trễ-tăng) |
| Chuyển tiền chậm | p95 > 500 ms trong 10 phút | Cao | [RB-02](runbook.md#rb-02-tỷ-lệ-5xx-hoặc-độ-trễ-tăng) |
| Outbox ứ đọng | Event cũ nhất > 60 giây | Trung bình | [RB-03](runbook.md#rb-03-outbox-ứ-đọng) |
| Có message vào DLT | > 0 | Trung bình | [RB-04](runbook.md#rb-04-message-vào-dlt) |
| Khoản giữ quá lâu | > 24 giờ | Cao | [RB-05](runbook.md#rb-05-lệnh-rút-hoặc-khoản-giữ-bị-treo) |
| Sai lệch đối soát | > 0 | Cao | [RB-06](runbook.md#rb-06-sai-lệch-đối-soát) |
| Cổng báo kết quả mâu thuẫn | `payment.discrepancies.open > 0` | Khẩn cấp | [RB-07](runbook.md#rb-07-cổng-báo-kết-quả-mâu-thuẫn) |

## Health check

- **Liveness** chỉ kiểm tra tiến trình. Không gồm DB hay Kafka, nếu không sự cố DB sẽ khiến mọi instance bị khởi động lại liên tục.
- **Readiness** gồm DB. Không gồm Kafka, vì service vẫn nhận giao dịch được khi Kafka ngừng.

## Dashboard

1. **Tổng quan:** lưu lượng, lỗi, độ trễ, tài nguyên của từng service.
2. **Dòng tiền:** số lệnh và tổng tiền theo loại và kết quả.
3. **Sức khỏe nền:** outbox, consumer lag, DLT, lệnh treo, đối soát.
