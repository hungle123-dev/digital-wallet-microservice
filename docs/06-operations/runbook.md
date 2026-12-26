# Runbook

Nguyên tắc chung: **không sửa trực tiếp số dư hay bút toán trong DB**. Mọi điều chỉnh là một giao dịch mới, có lý do và người chịu trách nhiệm. Ghi lại thời gian, `traceId` và các bước đã làm.

> Các bước dưới đây là thiết kế ban đầu. Cần diễn tập và bổ sung lệnh cụ thể ở giai đoạn 5.

## RB-01: Vi phạm bất biến

1. Chạy ba [truy vấn kiểm tra](../02-architecture/data-model.md#truy-vấn-kiểm-tra) để lấy danh sách ví hoặc giao dịch bị ảnh hưởng.
2. Đóng băng các ví đó. Nếu số lượng tăng tiếp, dừng nhận lệnh ghi ở `wallet-service`.
3. So `balance_after` của các bút toán liên tiếp để tìm điểm lệch đầu tiên.
4. Tìm trace và bản phát hành tại thời điểm đó. Quay lui nếu do bản mới.
5. Viết test tái hiện, sửa lỗi, rồi mới điều chỉnh bằng giao dịch bù đã được duyệt.

v1 chưa có API giao dịch bù. Nếu cần, phải viết ADR và bổ sung loại giao dịch trước khi dùng.

## RB-02: Tỷ lệ 5xx hoặc độ trễ tăng

1. Xem lỗi tập trung ở service và endpoint nào, có trùng lần triển khai không.
2. Kiểm tra connection pool, CPU của DB và `wallet.lock.timeouts`.
3. Tìm truy vấn đang chặn bằng `pg_stat_activity` và `pg_blocking_pids(pid)`.
4. Lỗi do bản mới thì quay lui. Do một ví nóng thì giảm tải bằng rate limit.

## RB-03: Outbox ứ đọng

1. Kiểm tra Kafka và log của publisher.
2. Kiểm tra có instance nào đang giữ advisory lock mà không xử lý không; khởi động lại instance đó.
3. Nếu một event lỗi làm nghẽn hàng, sửa nguyên nhân. Không xóa dòng khỏi outbox.
4. Theo dõi `outbox.oldest.age` về dưới 5 giây.

Tiền không bị ảnh hưởng trong lúc này.

## RB-04: Message vào DLT

1. Đọc header lỗi và `eventId`.
2. Lỗi dữ liệu hoặc code thì sửa consumer trước.
3. Phát lại từ DLT về consumer. An toàn vì consumer khử trùng theo `eventId`.

## RB-05: Lệnh rút hoặc khoản giữ bị treo

1. Lấy trạng thái lệnh và lịch sử gọi cổng theo `paymentId`.
2. Tra kết quả tại cổng bằng `merchantRef`.
3. Hành động theo kết quả:

| Trạng thái lệnh | Kết quả tại cổng | Hành động |
|---|---|---|
| `NEEDS_REVIEW` | Đã chi | Kết luận thành công, hệ thống chốt khoản giữ |
| `NEEDS_REVIEW` | Chắc chắn không chi | Kết luận thất bại, hệ thống trả tiền |
| `NEEDS_REVIEW` | Chưa rõ | Liên hệ cổng, **không** trả tiền |
| `CAPTURING`, `RELEASING` | Không cần tra | Kiểm tra `wallet-service` và worker |
| `REJECTED`, `FAILED`, `COMPLETED` mà khoản giữ còn `ACTIVE` | Tra để biết đã chi chưa | Lỗi phần mềm: không tự chốt hay trả, xử lý như RB-01 |

## RB-06: Sai lệch đối soát

| Sai lệch | Khả năng | Hành động |
|---|---|---|
| Cổng có, nội bộ **chưa kết thúc** | Mất webhook | Hỏi lại trạng thái, để worker xử lý |
| Cổng có, nội bộ **đã kết thúc** với kết quả khác | Kết quả đến muộn | Worker không xử lý lệnh đã kết thúc; làm theo RB-07 |
| Lệnh nạp ở `NEEDS_REVIEW` hoặc `REFUNDING` | Tiền chưa phân bổ | Kết luận cộng hoặc hoàn; theo dõi tới khi về 0 |
| Nội bộ có, cổng không có | Báo cáo trễ hoặc lỗi nghiêm trọng | Chờ kỳ báo cáo kế tiếp; vẫn lệch thì điều tra như sự cố |
| Khác số tiền | Lỗi tích hợp | Đóng băng ví liên quan nếu đã cộng dư, điều tra |
| Payment có, sổ cái không có | Lỗi nghiêm trọng | Xử lý như RB-01 |

## RB-07: Cổng báo kết quả mâu thuẫn

1. Xác nhận kết quả cuối cùng với cổng bằng `merchantRef`, lấy bằng chứng bằng văn bản.
2. Xử lý theo trường hợp:

| Nội bộ | Cổng xác nhận | Hành động |
|---|---|---|
| `FAILED` | Đã chi | Người dùng nhận tiền hai lần. Đóng băng ví để tiền không bị chuyển tiếp, rồi thu hồi bằng giao dịch bù đã duyệt |
| `COMPLETED` | Không chi | Người dùng mất tiền. Hoàn vào ví bằng giao dịch bù đã duyệt |

3. Đóng hồ sơ kèm lý do. Đóng hồ sơ không làm thay đổi số dư.
4. Tìm nguyên nhân: cổng đổi kết quả hay kết luận nhầm ở `NEEDS_REVIEW`.

Như ở RB-01, v1 chưa có API giao dịch bù. Phải chốt cách làm (Q-07) trước khi hoàn thành giai đoạn 4.

## Kết thúc sự cố

Chỉ tuyên bố đã khắc phục khi đủ ba điều: cảnh báo đã tắt, một giao dịch thử đi qua thành công, và ba [truy vấn kiểm tra](../02-architecture/data-model.md#truy-vấn-kiểm-tra) trả 0 dòng.

Sau đó viết postmortem trong 3 ngày, tìm nguyên nhân ở hệ thống chứ không ở con người:

1. Ảnh hưởng: bao nhiêu người dùng, bao nhiêu tiền, bao lâu
2. Dòng thời gian, gồm lúc bắt đầu, lúc phát hiện, lúc khắc phục
3. Vì sao xảy ra, và vì sao không bị chặn hoặc phát hiện sớm hơn
4. Việc cần làm, mỗi việc có người chịu trách nhiệm và hạn

## Sao lưu và phục hồi

Mục tiêu nếu triển khai thật: RPO 5 phút, RTO 1 giờ, dùng base backup và lưu trữ WAL. Khi phục hồi một DB về quá khứ, các DB khác vẫn ở hiện tại, nên **bắt buộc** chạy đối soát giữa service và với cổng trước khi nhận giao dịch trở lại. Bản sao lưu chưa từng được phục hồi thử thì chưa được coi là có.
