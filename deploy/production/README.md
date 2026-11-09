# Triển khai Luyện Là Đậu

Stack dành cho một máy chủ Linux có Docker Compose, tên miền và HTTPS. Đây là cấu hình triển khai ban đầu, chưa phải hệ thống HA. Judge0 phải chạy trên máy riêng dành cho thực thi code; không đặt worker privileged trên máy chứa dữ liệu và secrets của ứng dụng.

## 1. Chuẩn bị

Đặt ba repository cùng một thư mục cha và checkout các revision tương thích:

```text
workspace/
  LuyenLaDau_FrontEnd/
  LuyenLaDau_Backend/
  LuyenLaDau_AI/
```

Trỏ DNS của tên miền về server, mở cổng 80/443. PostgreSQL, Redis, RabbitMQ, backend và AI không có port public trong Compose này. Kiểm tra hai subnet `172.30.10.0/24`, `172.30.20.0/24` không trùng mạng hiện hữu. Nếu đổi subnet/IP proxy, đổi cả cấu hình trusted proxy trong Nginx và `application-prod.yml`.

Từ thư mục chứa README này:

```sh
python3 generate-env.py --domain app.tenmiencuaban.vn --admin-email admin@tenmiencuaban.vn
sudo chgrp 10001 secrets/admin-password
sudo chmod 640 secrets/admin-password
chmod 600 .env.production
```

Script tạo `.env.production` thật từ template và secrets ngẫu nhiên; không ghi đè file đã có. `.env.production.example` chỉ để tham khảo. Mở `.env.production` bằng trình soạn thảo trên server, điền:

- SMTP_USERNAME, SMTP_PASSWORD, SMTP_FROM: hộp thư gửi và Gmail App Password mới. Thử nhận OTP ở một địa chỉ thật trên staging.
- GOOGLE_CLIENT_ID: client web; thêm origin HTTPS và cấu hình Google tương ứng. Giá trị được đưa vào frontend lúc build, cần build lại khi đổi.
- LLM_PROVIDER và model: `cloud` cần AI_API_KEY, AI_API_URL tương thích và AI_MODEL; `local` cần Ollama có model đã tải, đường mạng và tài nguyên phù hợp.
- JUDGE0_API_URL: địa chỉ riêng truy cập được từ container backend. JUDGE0_AUTH_TOKEN phải trùng máy Judge0. Không dùng `localhost` để chỉ máy khác/container khác.

Không đưa `.env.production`, `secrets/`, database dump hay app password lên Git. Đổi mọi credential từng được chia sẻ công khai. Không chạy script tạo secrets lại để thay mật khẩu database đã có volume; việc đó cần quy trình đổi mật khẩu riêng.

Khi nâng cấp từ bản Kafka: dừng backend cũ, bổ sung `RABBITMQ_USERNAME=luyenladau`, `RABBITMQ_PASSWORD` ngẫu nhiên mới, `RABBITMQ_VHOST=/`, `RABBITMQ_MAIL_QUEUE=luyenladau.account-mail.v1` vào `.env.production` hiện có, rồi chạy Compose với `up -d --build --remove-orphans`. Giữ các volume và secrets khác. Outbox trong database tự phát lại job chưa hoàn tất khi lease hết hạn; không cần di chuyển message broker hoặc thay schema. Chi tiết: [chuyển broker](../../docs/ACCOUNT_SECURITY.md#chuyển-từ-kafka-sang-rabbitmq).

## 2. Máy Judge0

Dùng `docker-compose.judge0.yml` ở gốc backend với file môi trường riêng có JUDGE0_AUTH_TOKEN (ít nhất 32 ký tự), JUDGE0_POSTGRES_PASSWORD và JUDGE0_REDIS_PASSWORD (ít nhất 24 ký tự). Entrypoint ghi cấu hình auth đúng tên của Judge0, tắt mạng/callback và không cho request bật lại mạng.

Cổng mặc định chỉ bind `127.0.0.1:2358`. Khi backend ở máy khác, dùng VPN/tunnel hoặc proxy trên IP riêng, chỉ cho máy ứng dụng truy cập. Không mở 2358 ra Internet. Giữ sandbox theo yêu cầu Judge0; tách host là điều kiện vận hành vì worker cần privileged. Mặc định 2 worker, container worker giới hạn 2 CPU/2 GiB, API 1 CPU/1 GiB; đo tải và điều chỉnh Compose/JUDGE0_WORKERS theo host thực tế. Kiểm tra thiếu/sai token bị từ chối, token đúng trả được `/system_info` và chạy được bài mẫu. Một phản hồi `/system_info` thành công chưa xác nhận sandbox thực thi code hoạt động.

## 3. Database mới

```sh
docker compose --env-file .env.production -f compose.production.yml config --quiet
docker compose --env-file .env.production -f compose.production.yml up -d --build
docker compose --env-file .env.production -f compose.production.yml ps
```

Init tạo extension vector và hai role: `lld_migrator` quản lý schema, `lld_runtime` chỉ thao tác dữ liệu. Backend dùng Flyway V1–V3 rồi Hibernate validate; AI không tự tạo schema trong production. Init chỉ chạy khi volume PostgreSQL còn trống. Nội dung mẫu bị tắt trong production; Admin tạo nội dung ở trạng thái nháp rồi xuất bản.

Nếu chưa có admin hoạt động, bootstrap tạo tài khoản mới bằng email và file password. Script từ chối nâng quyền một email đã tồn tại. Sau lần đầu đăng nhập thành công, đặt ADMIN_BOOTSTRAP_ENABLED=false và recreate backend. Cất file password trong nơi quản lý secrets; Compose vẫn yêu cầu file secret tồn tại. Không bật profile demo/test để vượt guard production.

## 4. Database đang có dữ liệu

**Không bật baseline tự động, không chạy V1 lên database đang dùng, không xóa volume để chữa lỗi startup.** Sao lưu và restore sang database staging mới trước. So sánh schema cũ với V1, sửa chênh lệch bằng migration được review; baseline phiên bản 1 chỉ sau khi xác nhận V1 tương ứng schema cũ. Sau đó V2 thêm trường Admin, V3 thêm vector nếu chưa có. Với Flyway CLI, dùng `baseline -baselineVersion=1` và `migrate`, cấu hình URL/user/password bằng cơ chế secrets của công cụ, tránh ghi password trong lịch sử shell.

Chuyển ownership các bảng/sequence hiện hữu sang role migration, cấp quyền DML/sequence cho runtime và kiểm tra default privileges của đối tượng tạo mới. Không chỉ đổi username trong `.env` rồi trông chờ init chạy lại. Test cục bộ đã diễn tập schema cũ đại diện; từng database thực tế vẫn cần so sánh trước khi baseline.

V3 dùng `CREATE TABLE IF NOT EXISTS` để giữ nguyên document_embeddings hiện hữu. Đối chiếu dimension vector và index với embedding đang dùng trước khi nhận dữ liệu. Thay đổi Question Bank không tự cập nhật document embeddings, không tự train model. Import/index lại kho RAG là thao tác riêng, cần quản lý dữ liệu và backup trước khi thực hiện.

## 5. Sao lưu, khôi phục và rollback

```sh
sh backup.sh /duong-dan-an-toan/backups
sh restore-test.sh /duong-dan-an-toan/backups/ten-file.dump restore_staging_20261101
```

Backup chứa toàn bộ PostgreSQL, gồm CV và metadata; file chỉ cho owner đọc. Restore-test chỉ tạo database mới có tên `restore_*`, từ chối ghi đè database đã có. Kiểm tra số lượng người dùng/CV/submission và đăng nhập ứng dụng staging bằng database restore. Backup này không bao gồm cache model, file secrets và nội dung lưu ở dịch vụ bên ngoài; sao lưu/cất secrets riêng. Thiết lập lịch chạy và copy mã hóa ra nơi lưu khác server, theo dõi dung lượng và thời gian backup gần nhất.

Ghi lại Git SHA/image đã chạy trước khi nâng cấp. Database migration chỉ tiến lên; không tự xóa cột hay sửa checksum migration đã chạy. Nếu ứng dụng mới lỗi, quay image trước chỉ khi tương thích schema mới; nếu không, khôi phục backup đã diễn tập sang database mới rồi chuyển kết nối trong cửa sổ bảo trì. Không ghi đè database đang phục vụ để thử rollback.

## 6. Nghiệm thu staging trước khi mở cho người dùng

1. HTTPS, refresh đường dẫn SPA, Google login, đăng ký OTP, quên mật khẩu, đổi mật khẩu và nhận mail thật.
2. Admin: đổi quyền/khóa phải xác nhận lại danh tính; tự khóa/tự hạ quyền bị chặn; tài khoản bị khóa mất quyền ngay cả với JWT cũ. Mở khóa không hồi sinh JWT cũ.
3. Tạo nháp → xuất bản → lưu trữ → khôi phục. Nội dung nháp không xuất hiện ở danh sách public; bài lưu trữ vẫn đọc được lịch sử, không chạy/nộp mới. Kiểm tra conflict khi hai Admin sửa cùng phiên bản.
4. Xem `/admin`: số liệu thật, nhật ký trước/sau và lỗi mail. Retry mail vẫn giữ cooldown/giới hạn OTP; không log mã OTP/password/token.
5. Tải CV, một phiên chat, một phiên voice có transcript/SSE và proctor WebSocket; thử model thật, RAG và chấm điểm. Trang trạng thái chỉ kiểm tra kết nối, không chứng minh inference thành công. Thử trên HTTPS với loa/tai nghe và trình duyệt được hỗ trợ.
6. Live coding: chạy và nộp bài mẫu qua Judge0; thử timeout, sai token, chặn network và lỗi worker. Kiểm tra từ ngoài server chỉ truy cập được 80/443.
7. `/api/actuator/health/liveness`, `/api/actuator/health/readiness` qua proxy: readiness kiểm tra DB/Redis; RabbitMQ/SMTP/AI/Judge0 cần theo dõi thêm bằng hàng đợi, trang Admin và smoke test. Thiết lập cảnh báo dung lượng DB, mail thất bại, lỗi ứng dụng và backup.

Chạy CI ở cả ba repo trước release. Unit test không thay thế việc thử model thật, mail thật, Judge0 sandbox và restore dữ liệu thực tế. Cấu hình hiện tại không tự tạo monitoring/offsite backup/HA trên hạ tầng chưa được cung cấp.
