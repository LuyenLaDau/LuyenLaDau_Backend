# Tài khoản, mật khẩu và Google

## Cấu hình Gmail gửi thư

1. Tạo/chọn tài khoản Gmail dùng làm địa chỉ gửi thư cho website.
2. Bật xác minh 2 bước cho tài khoản đó, rồi tạo **Mật khẩu ứng dụng**. Dùng mật khẩu ứng dụng cho SMTP. [Hướng dẫn chính thức của Google](https://support.google.com/mail/answer/185833).
3. Mở `.env` của backend và điền các biến sau. `SMTP_USERNAME` là địa chỉ Gmail; `SMTP_PASSWORD` là mật khẩu ứng dụng đã bỏ khoảng trắng; `SMTP_FROM` có thể để trống để dùng cùng địa chỉ Gmail.

```dotenv
APP_FRONTEND_URL=http://localhost:5173
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USERNAME=
SMTP_PASSWORD=
SMTP_FROM=
```

Ứng dụng dùng STARTTLS bắt buộc và kiểm tra chứng chỉ máy chủ. [Cấu hình SMTP Gmail của Google](https://support.google.com/mail/answer/7104828). Khi đưa lên server, đặt `APP_FRONTEND_URL` thành địa chỉ HTTPS thực của frontend để liên kết trong thư mở đúng website.

Khởi động lại backend bằng `mvn spring-boot:run` sau khi cập nhật cấu hình. Các giá trị thật đặt trong `.env`/biến môi trường. `.env.example` chỉ là mẫu.

## Kafka gửi email và Redis giới hạn tần suất

Mở Docker Desktop, rồi chạy trong thư mục `LuyenLaDau_Backend`:

```powershell
docker compose -f docker-compose.messaging.yml up -d
docker compose -f docker-compose.messaging.yml ps
mvn spring-boot:run
```

Compose tạo Kafka KRaft một node và Redis có lưu dữ liệu vào volume; chỉ mở cổng trên `127.0.0.1`. Mặc định backend kết nối `localhost:9092` và `localhost:6379`, nên chạy local không cần thêm biến để đổi địa chỉ. Giữ các biến SMTP trong `.env` như phần trên. Kafka vận chuyển yêu cầu; consumer của backend mới là bên gửi email qua Gmail SMTP.

Khi dùng địa chỉ khác, thêm vào `.env` backend:

```dotenv
KAFKA_BOOTSTRAP_SERVERS=localhost:9092
KAFKA_MAIL_TOPIC=luyenladau.account-mail.v1
KAFKA_MAIL_GROUP=luyenladau-account-mail
KAFKA_MAIL_PARTITIONS=3
KAFKA_MAIL_REPLICAS=1
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_DATABASE=0
REDIS_RATE_LIMIT_PREFIX=lld:rate:v1:
AUTH_RATE_LIMIT_WINDOW=5m
AUTH_RATE_LIMIT_REQUESTS=40
MAIL_RATE_LIMIT_REQUESTS=10
```

Các backend dùng cùng database phải dùng cùng topic, consumer group và Redis prefix/database để chia công việc và dùng chung giới hạn. Khi backend chạy trong cùng Docker network, Kafka dùng địa chỉ `kafka:29092`, Redis dùng `redis:6379`. File Compose này phục vụ chạy local; trên server dùng cấu hình xác thực/TLS phù hợp cho hạ tầng của bạn. [Docker chính thức của Kafka](https://kafka.apache.org/39/getting-started/docker/).

Nếu đổi cổng Kafka cho Compose, đặt `KAFKA_PORT` và `KAFKA_BOOTSTRAP_SERVERS` tương ứng. `REDIS_PORT` là cổng máy host cho Compose và backend. Khi dừng bằng `docker compose -f docker-compose.messaging.yml stop`, dữ liệu vẫn còn trong volume. Khi cần chạy tiếp dùng lại lệnh `up -d`.

## Cấu hình đăng nhập Google

Trong Google Cloud Console, tạo OAuth client loại Web application với JavaScript origin của frontend, ví dụ `http://localhost:5173`.

- Backend: `GOOGLE_CLIENT_ID=<client ID>`.
- Frontend: `VITE_GOOGLE_CLIENT_ID=<cùng client ID>`.
- Frontend: `VITE_API_URL=http://localhost:8080` (các route auth không có tiền tố `/api`).

Khởi động lại frontend/backend sau khi cập nhật `.env`. SMTP và OAuth dùng các cấu hình riêng ở trên.

## Hành vi người dùng

- `/forgot-password`: nhập email để nhận OTP, trả thông báo chung, không công khai email có tồn tại hay không. Nếu chưa cấu hình gửi thư, endpoint trả 503 cho mọi email. Sau khi tiếp nhận, chuyển đến form nhập OTP và mật khẩu mới.
- `/reset-password`: nhập email, OTP 6 chữ số và mật khẩu mới/xác nhận. OTP có hạn 10 phút từ lúc gửi và chỉ dùng một lần. Có nút gửi lại sau 60 giây; yêu cầu gửi lại được chấp nhận sẽ vô hiệu mã cũ. Cả tài khoản dùng Google cũng có thể thiết lập mật khẩu bằng OTP, giữ nguyên tài khoản và lịch sử. Liên kết reset dạng token cũ không còn được dùng.
- `/register`: tạo tài khoản chờ xác minh và xếp hàng email OTP trong cùng transaction. SMTP phải được cấu hình; nếu chưa sẵn sàng trả 503 và không tạo tài khoản. Response chỉ có `{email,verificationRequired:true}`, không có access/refresh token.
- `/verify-email`: nhập email và OTP 6 số, hạn 10 phút, dùng một lần. Tài khoản mới chỉ đăng nhập được sau khi xác minh; đăng nhập trước bước này trả 403/code `1024` và frontend mở form OTP. Sau xác minh, bấm Đăng nhập; email và trang/CV muốn quay lại được giữ, mật khẩu không được lưu trong history/storage. Gửi lại mã sau 60 giây, kể cả khi chưa đăng nhập. Người đã đăng nhập cũng có thể nhận OTP xác minh từ trang tài khoản.
- `/profile`: sửa tên đăng nhập, xem trạng thái email, đặt/đổi mật khẩu, liên kết/bỏ liên kết Google, đăng xuất toàn bộ phiên. Tài khoản đã đăng nhập chưa có mật khẩu nhập mật khẩu mới và xác nhận để đặt trực tiếp, không cần SMTP/OTP. Tài khoản đã có mật khẩu bắt buộc nhập đúng mật khẩu hiện tại trước khi đổi. Có lối vào từ menu và dashboard, kể cả trên điện thoại.
- Mật khẩu mới: 8–64 ký tự, có chữ hoa, chữ thường và số; giới hạn thêm theo số byte UTF-8 để không bị BCrypt cắt mật khẩu. Đăng nhập vẫn nhận mật khẩu cũ theo hợp đồng trước đây.
- Google trùng email với tài khoản có mật khẩu: yêu cầu đúng mật khẩu hiện tại trước khi liên kết. Không tạo tài khoản mới và không thay Google ID đã liên kết bằng Google ID khác.
- Tài khoản chỉ có Google phải tạo mật khẩu trước khi bỏ liên kết. Đổi mật khẩu/liên kết/bỏ liên kết cấp lại phiên hiện tại và thu hồi các phiên cũ. Đăng xuất toàn bộ phiên kết thúc cả phiên hiện tại.

## API

| Endpoint | Quyền | Chức năng |
|---|---|---|
| `POST /auth/register` | Công khai | `{username,email,password}` → `{email,verificationRequired:true}`; chưa cấp phiên |
| `POST /auth/forgot-password` | Công khai | `{email}` → tiếp nhận yêu cầu gửi thư |
| `POST /auth/reset-password` | Email + OTP một lần | `{email,otp,newPassword}`; `otp` là chuỗi 6 số, giữ số 0 ở đầu; code `1023` khi mã sai/hết hạn/đã dùng |
| `POST /auth/verify-email` | Email + OTP một lần | `{email,otp}`; code `1025` khi mã sai/hết hạn/đã dùng |
| `POST /auth/verification-code` | Công khai | `{email}` → yêu cầu gửi lại OTP xác minh; phản hồi chung |
| `POST /auth/google` | Google ID token | `{idToken,currentPassword?}`; code `1013` yêu cầu xác nhận mật khẩu |
| `GET /account` | Đăng nhập | Thông tin, phương thức đăng nhập, trạng thái email/gửi thư |
| `PATCH /account/profile` | Đăng nhập | `{username}`; owner lấy từ phiên |
| `POST /account/password` | Đăng nhập; thêm mật khẩu hiện tại nếu đã có mật khẩu | Chưa có mật khẩu: `{newPassword}`; đã có: `{currentPassword,newPassword}` → phiên mới. Backend quyết định theo dữ liệu user đang lock, không theo cờ client |
| `POST /account/password/setup` | Đăng nhập | Luồng gửi OTP qua email được giữ để tương thích; giao diện tài khoản hiện đặt mật khẩu trực tiếp qua `/account/password` |
| `POST /account/email/verification` | Đăng nhập | Gửi lại thư xác minh |
| `POST /account/google` | Đăng nhập + bằng chứng Google/mật khẩu | `{idToken,currentPassword}` → phiên mới |
| `DELETE /account/google` | Đăng nhập + mật khẩu | `{currentPassword}` → phiên mới |
| `POST /account/logout-all` | Đăng nhập | Thu hồi mọi phiên |

## Lưu trữ và gửi thư

- OTP khôi phục và xác minh đều có 6 chữ số, sinh bằng `SecureRandom`, hạn 10 phút. Database lưu HMAC-SHA256 với server secret (`JWT_SECRET`), mục đích, user ID và nonce riêng cho mỗi lần phát hành; không lưu OTP thô và không tra cứu tài khoản bằng OTP. Đổi `JWT_SECRET` cũng làm OTP chưa dùng mất hiệu lực. Liên kết xác minh dạng token cũ không còn được dùng; hãy yêu cầu OTP mới.
- Mỗi tài khoản có tối đa 5 lần nhập sai trong lượt khôi phục. Sau lần thứ 5, huỷ mã và chặn yêu cầu/reset trong 10 phút, kể cả đổi IP. Bộ đếm sai được commit trong transaction và lock user, không bị rollback theo response lỗi hoặc mất lượt khi có request đồng thời. Gửi lại khi mã chưa hết hạn không xoá số lần nhập sai. Yêu cầu mới sau khi mã hết hạn hoặc thời gian chặn đã kết thúc mở lượt mới. Mã sai, hết hạn, đã dùng, email không tồn tại hoặc mơ hồ trả cùng lỗi chung `1023`.
- OTP xác minh có bộ đếm và thời gian chặn riêng, cùng chính sách 5 lần sai/10 phút và chờ gửi lại 60 giây. HMAC được tách theo mục đích để mã reset không dùng để xác minh và ngược lại. Xác minh đúng không tự cấp phiên; endpoint đăng nhập/refresh cũng chặn tài khoản đăng ký đang chờ xác minh. Google có email đã được nhà cung cấp xác minh tiếp tục dùng bằng chứng Google; không bắt nhập thêm OTP của website.
- Yêu cầu gửi thư lưu bền trong `account_email_jobs` trong transaction của thao tác tài khoản. Dispatcher kiểm tra mỗi 5 giây, publish Kafka và đợi broker xác nhận, sau đó đặt lease 120 giây. Consumer xử lý từng record, commit offset sau khi transaction xử lý kết thúc. Không lưu token thô, email người nhận hay nội dung thư trong Kafka; message chỉ có job ID và revision ngẫu nhiên.
- Kafka tạm ngắt: yêu cầu còn trong database để publish lại. Consumer/broker lỗi sau publish: lease hết hạn cho phép phát lại. Lock database và revision chặn xử lý trùng hoặc message cũ tác động vào yêu cầu mới. Job đã gửi hoặc đã bị huỷ/xoá được bỏ qua khi nhận lại message.
- SMTP lỗi: lưu số lần thử và lịch retry trong database; chờ `30 × attempts²` giây rồi publish event mới. Thử tối đa 5 lần, sau đó đánh dấu failed. Người dùng có thể yêu cầu lại; mỗi tài khoản chờ 60 giây giữa các yêu cầu cùng loại. Thư có thể gửi trùng nếu SMTP đã nhận nhưng database chưa commit do tiến trình bị dừng; SMTP không cung cấp transaction chung với Kafka/database.
- `emailDeliveryAvailable` cho biết đã có cấu hình gửi thư, không phải xác nhận Gmail đã chấp nhận thư. Xem log `Account email job ... failed ...` nếu có lỗi SMTP. Thông báo tiếp nhận trên giao diện không tuyên bố thư đã được giao.
- Redis giới hạn dùng chung theo IP client của servlet: 40 yêu cầu đăng nhập/đăng ký/Google/reset/xác minh hoặc thao tác mật khẩu/liên kết/đăng xuất toàn bộ, và một bucket riêng 10 yêu cầu gửi thư/5 phút. `INCR` và TTL chạy nguyên tử trong Lua, nên request đồng thời từ nhiều backend vẫn dùng cùng bộ đếm. Bucket/IP được băm SHA-256 trong key. Vượt giới hạn trả HTTP 429, code `1020`, kèm `Retry-After` tính bằng giây. [Mẫu rate limiter của Redis](https://redis.io/docs/latest/commands/incr/).
- Redis gián đoạn: các endpoint trên trả HTTP 503, code `1022`, `Retry-After: 5`; không chuyển về bộ đếm riêng trong RAM. GET thông thường không bị bộ giới hạn này chặn. Không tin trực tiếp `X-Forwarded-For` do client gửi; nếu đặt sau proxy phải cấu hình proxy tin cậy để servlet nhận đúng IP gốc, nếu không các client sẽ chia cùng IP proxy.
- `sessionVersion` được kiểm tra cùng JWT trên mỗi yêu cầu; tăng version và xoá refresh token khi thu hồi phiên. Token cũ không có version được coi là version 0, chỉ còn hợp lệ khi tài khoản chưa thu hồi phiên lần nào.
- Lock theo user được dùng nhất quán cho refresh, reset, thay đổi phương thức đăng nhập và xử lý thư. Hai yêu cầu reset đồng thời chỉ một yêu cầu được dùng OTP để đổi mật khẩu. Reset thành công xoá OTP và thu hồi toàn bộ phiên cũ.
- Đặt mật khẩu đầu tiên cũng lock user: nếu một yêu cầu khác vừa tạo mật khẩu, yêu cầu tiếp theo phải chứng minh mật khẩu hiện tại, không thể ghi đè bằng cách bỏ trường này. Tài khoản Google được chuyển sang `BOTH`, giữ nguyên Google ID/lịch sử. Đặt/đổi mật khẩu huỷ mã/job reset đang chờ, thu hồi phiên cũ và cấp phiên mới cho người đang thao tác.

## Dữ liệu hiện có và kiểm tra

Schema thêm trường vào `users`: `registration_pending`, nonce/bộ đếm/thời gian chặn riêng cho OTP reset và xác minh, cùng bảng hàng đợi email với `revision`/`dispatched_until`. Chính sách bắt buộc xác minh trước khi cấp phiên áp dụng cho tài khoản đăng ký bằng email từ luồng mới; `registration_pending` mặc định false cho dữ liệu hiện có để không khoá hàng loạt tài khoản cũ. Người dùng cũ chưa xác minh vẫn có thể xác minh bằng OTP trong trang tài khoản. Job cũ chưa có revision được bổ sung khi publish lần đầu. Project đang dùng Hibernate `ddl-auto=update`; sao lưu database trước lần cập nhật schema trên dữ liệu cần giữ. Code không tự ghép/xoá tài khoản cũ. Nếu dữ liệu cũ trùng email khi bỏ qua hoa/thường hoặc trùng Google ID, đăng nhập/liên kết sẽ báo xung đột và cần quản trị viên xử lý mapping; yêu cầu quên mật khẩu không tự chọn một trong các tài khoản đó.

Các kiểm thử mặc định (`mvn test`) bao gồm Spring Security/validation, H2 với JPA/transaction thật, JWT/BCrypt thật, OTP 6 số/số 0 đầu, hết hạn/tái sử dụng, đếm sai đồng thời, chặn 10 phút, vô hiệu mã cũ khi gửi lại, liên kết Google, thu hồi phiên, outbox/revision/lease, retry email và lỗi Redis. Google token verifier, Kafka và SMTP được mô phỏng trong bộ mặc định.

Sau khi Compose healthy, chạy integration test riêng:

```powershell
mvn "-Dtest=MessagingInfrastructureIT" test
```

Test này dùng Kafka/Redis thật, H2 riêng và máy chủ SMTP thử nghiệm chạy trên loopback, không gửi Gmail thật hay dùng credentials của bạn. Bao gồm đăng ký chờ xác minh → Kafka → email OTP → xác minh → đăng nhập, outbox → Kafka → SMTP, nhận trùng, retry SMTP bằng revision mới, giới hạn dùng chung giữa hai Redis connection, TTL, 80 request đồng thời và mất kết nối Kafka/Redis. Topic/group/Redis prefix của test dùng UUID riêng, không xoá dữ liệu ứng dụng. Có thể đổi địa chỉ bằng `-Dit.kafka.bootstrap-servers=...`, `-Dit.redis.host=...`, `-Dit.redis.port=...`. Chưa gửi Gmail thật hay đăng nhập Google thật bằng credentials của người dùng.

Artifact trong `review/`: `account-backend-tests.log`, `account-browser-check.json`, `account-settings-*.png`, `account-final-lint.json`. Script `check_account_backend.py` chạy backend tests trong thư mục tạm để tránh ghi chung `target` với IDE/backend đang chạy.
