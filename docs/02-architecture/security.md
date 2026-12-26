# Bảo mật

## Xác thực

| Token | Thời hạn | Dùng để |
|---|---|---|
| Access token (JWT, RS256) | 15 phút | Gọi API công khai |
| Refresh token (chuỗi ngẫu nhiên) | 7 ngày | Lấy access token mới; xoay vòng sau mỗi lần dùng |
| Step-up token (JWT, RS256) | 2 phút | Ủy quyền đúng một giao dịch |
| Service token (client credentials) | 5 phút | Gọi API nội bộ |

- Gateway **và** từng service đều kiểm tra chữ ký, `iss`, `aud`, `exp`. Service không tin header danh tính do gateway chuyển vào.
- Thuật toán chấp nhận được cố định là RS256 ở phía server. Không chọn thuật toán hay tải khóa theo header của token (`alg`, `jku`, `jwk`).
- Mọi token có `aud` là `digital-wallet`.
- Đường dẫn không được khai báo quyền thì bị từ chối, nên quên khai báo sẽ không làm lộ API.
- Mỗi JWT có claim `token_use` là `access`, `step_up` hoặc `service`, và nơi nhận phải kiểm tra. Ba loại dùng chung bộ khóa, nên thiếu bước này thì step-up token có thể bị dùng như access token.
- Dùng lại refresh token đã xoay thì thu hồi cả chuỗi phiên. Client vì vậy phải gộp các lần làm mới đồng thời thành một, nếu không hai tab cùng làm mới sẽ tự đăng xuất người dùng.
- Access token chứa `sub`, `roles`, `kyc_level`; không chứa số điện thoại hay email.
- Mức KYC thay đổi có thể trễ tối đa 15 phút theo hạn token. Muốn chặn ngay thì đóng băng ví.
- Khóa ký có `kid` và được công bố qua JWKS. Khi xoay khóa, khóa cũ được giữ lại tới lúc mọi token cũ hết hạn.

### Chống dò mật khẩu, PIN và OTP

- Bộ đếm lần sai nằm trong PostgreSQL, nên vẫn hoạt động khi Redis hỏng. Rate limit ở gateway chỉ là lớp bổ sung.
- Mỗi lần thử PIN: khóa dòng `pin_credentials` bằng `FOR UPDATE`, kiểm tra đang bị khóa hay không, so PIN, cập nhật bộ đếm, rồi commit. Nhờ khóa dòng, các lần thử song song phải xếp hàng và không vượt được giới hạn.
- Sai PIN là **kết quả trả về**, không phải exception làm rollback, nếu không bộ đếm sẽ bị mất. Mật khẩu và OTP dùng cùng cách.
- Tài khoản bị khóa đăng nhập nhận cùng phản hồi như sai mật khẩu.
- Tài khoản không tồn tại vẫn phải chạy Argon2id với một bản băm giả. Nếu trả lời ngay, thời gian phản hồi sẽ lộ tài khoản nào có thật.
- Bộ đếm theo tài khoản không chặn được việc thử một mật khẩu trên nhiều tài khoản, và mỗi lần băm đều tốn CPU. Vì vậy `/v1/auth/**` còn bị giới hạn theo IP; khi Redis hỏng, gateway dùng bộ đếm trong RAM cho nhóm này thay vì cho qua hết.
- Đăng ký trả 409 khi số điện thoại đã có, tức là vẫn lộ sự tồn tại. Chấp nhận vì tính năng tìm người nhận vốn đã cho biết điều đó; cả hai đều có rate limit.
- Quy tắc mật khẩu ở [BR-13](../01-product/requirements.md#quy-tắc-nghiệp-vụ).
- Đánh đổi: người khác có thể cố tình nhập sai để khóa tạm tài khoản của nạn nhân. Chấp nhận trong v1 vì thời gian khóa ngắn.

### Xác minh số điện thoại

Tài khoản chỉ đăng nhập, nhận tiền và xuất hiện trong tìm kiếm người nhận sau khi xác minh OTP. Nếu không, ai cũng có thể đăng ký số của người khác để nhận tiền gửi nhầm. `UserRegistered` cũng chỉ phát sau bước này. v1 gửi OTP tới hộp thư giả lập, không ghi OTP vào log.

### Step-up

Client gửi PIN và nội dung giao dịch tới identity. Token trả về gắn với `sub`, loại thao tác, số tiền, tiền tệ và đích đến (người nhận hoặc tài khoản ngân hàng). Service thực hiện so từng trường với request và lưu `jti` với unique constraint để token chỉ dùng được một lần.

Đặt PIN lần đầu cũng phải nhập mật khẩu. Nếu không, kẻ có access token của người chưa đặt PIN có thể tự tạo PIN rồi chuyển tiền.

## Phân quyền

| Thao tác | USER | OPS | ADMIN | Service |
|---|:-:|:-:|:-:|:-:|
| Xem ví, giao dịch của mình | ✓ | | | |
| Chuyển, nạp, rút | ✓ | | | |
| Tra cứu mọi giao dịch | | ✓ | ✓ | |
| Duyệt KYC, đóng băng ví, xử lý `NEEDS_REVIEW`, xác nhận hoàn tiền, đóng hồ sơ sai lệch | | ✓ | ✓ | |
| Đảo giao dịch | | | ✓ | |
| API `/internal/**` | | | | ✓ theo scope |

- `userId` của người thao tác luôn lấy từ token, không lấy từ request body.
- Truy cập tài nguyên của người khác trả 404 để không lộ sự tồn tại.
- `/internal/**` không có route ở gateway và yêu cầu service token có scope phù hợp, ví dụ `wallet.holds.write`.

## Dữ liệu nhạy cảm

| Dữ liệu | Cách lưu | Trong log |
|---|---|---|
| Mật khẩu | Argon2id | Cấm |
| PIN | Argon2id kèm pepper ngoài DB; khóa sau 5 lần sai | Cấm |
| OTP | Bản băm HMAC, hết hạn sau 5 phút | Cấm |
| Token, khóa ký | Refresh token lưu bản băm; khóa ký nằm ngoài repo | Cấm |
| Số điện thoại, email | Lưu thường, giới hạn quyền truy cập | Che bớt |
| Số tài khoản ngân hàng | Mã hóa AES-GCM ở tầng ứng dụng, hiển thị 4 số cuối | Cấm |
| Ghi chú chuyển tiền | Lưu thường | Cấm |

PIN 6 số chỉ có một triệu khả năng, nên bản thân thuật toán băm không đủ nếu lộ DB. Vì vậy cần pepper để ngoài DB.

## Mối đe dọa chính

| Mối đe dọa | Biện pháp |
|---|---|
| Gửi lặp lệnh chuyển | Idempotency key, `jti` dùng một lần |
| Access token bị lộ | Hạn ngắn, giao dịch tiền cần PIN |
| Đổi người nhận hoặc số tiền sau khi nhập PIN | Step-up token gắn với nội dung giao dịch |
| Đọc ví người khác (IDOR) | Lọc theo `sub` trong truy vấn, test phân quyền |
| Webhook giả hoặc phát lại | HMAC-SHA256 trên raw body, timestamp lệch tối đa 5 phút, unique event ID, so sánh thời gian hằng định |
| Dò PIN, mật khẩu, OTP | Khóa tạm thời bằng bộ đếm trong DB, thêm rate limit |
| Mạo danh số điện thoại | Bắt buộc xác minh OTP |
| Lộ thông tin qua `/actuator` | Cổng quản trị riêng, chỉ mở hai endpoint |
| Dò số điện thoại người dùng | Rate limit tra cứu, che tên |
| Nhân viên lạm quyền | Phân quyền, bắt buộc lý do, audit chỉ thêm |
| Client tự gán trường không được phép | Request là `record` riêng, chỉ có trường được nhận |
| Request quá lớn làm cạn tài nguyên | Gateway giới hạn body 64 KB; mọi chuỗi và mảng có độ dài tối đa |
| Trang web lạ gọi API | CORS chỉ cho phép danh sách origin cụ thể, không phản chiếu `Origin` |
| Rò dữ liệu qua event | Event chỉ chứa ID, không chứa thông tin liên hệ |

Webhook tới chậm hơn 5 phút do cổng gửi lại phải có timestamp và chữ ký mới. Nếu cổng không làm vậy, worker hỏi trạng thái sẽ bù phần thiếu.

## Endpoint quản trị

- Actuator chạy ở cổng riêng (`management.server.port`), không có route ở gateway và không mở ra ngoài mạng nội bộ.
- Chỉ bật `health` và `prometheus`. Không bật `env`, `heapdump`, `configprops`, `loggers`.
- `health` không trả chi tiết thành phần.

## Secret

- Không commit secret. Repo chỉ có `.env.example` với giá trị mẫu.
- Local dùng biến môi trường; khóa ký của môi trường dev được sinh khi khởi tạo.
- CI quét secret và dependency ở mỗi PR. Quy tắc cho pipeline ở [development.md](../05-engineering/development.md#ci).
