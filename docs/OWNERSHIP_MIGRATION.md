# Dữ liệu cũ và cấu hình sau sửa lỗi

CV và phiên phỏng vấn mới dùng `owner_user_id BIGINT`, lấy từ tài khoản đang đăng nhập. Client không chọn owner. Cột UUID `user_id` cũ được giữ nguyên vì nhiều UUID trước đây được sinh ngẫu nhiên, không có cách suy ra tài khoản sở hữu một cách đáng tin cậy.

## Khi nâng cấp database có sẵn

1. Sao lưu database trước khi khởi động phiên bản mới. Cấu hình hiện tại vẫn dùng Hibernate `ddl-auto=update` để thêm các cột; `SchemaFixRunner` bỏ ràng buộc NOT NULL của `interview_sessions.user_id` cũ. Tài khoản database cần quyền ALTER. Lỗi ALTER sẽ dừng khởi động để tránh tiếp tục với schema không tương thích.
2. Bản ghi cũ có `owner_user_id IS NULL` không xuất hiện trong API người dùng. Chúng vẫn nằm trong database, không bị xoá hay tự gán sang một tài khoản khác.
3. Chỉ cập nhật owner cho dữ liệu cũ khi có bằng chứng đối chiếu độc lập. Không ép UUID thành Long, không gán hàng loạt cho người đang đăng nhập. Nếu không có bằng chứng, giữ riêng dữ liệu cũ và tạo bài đánh giá/phiên mới.
4. Bản CV gốc trước đây chưa được lưu sẽ không có `/document`. Giao diện hiển thị nội dung trích xuất nếu còn, hoặc hướng dẫn tải CV lên lại.
5. Deadline, ngôn ngữ, thời lượng và trạng thái câu cuối của phiên mới được lưu trên server. Hệ thống không phục hồi các thiết lập này từ dữ liệu mẫu trong browser.

Không có thay đổi nào trong đợt sửa này đã được chạy lên database thật của workspace. Các test backend dùng repository mock và lớp HTTP với Spring Security thật.

## Secrets và tài khoản demo

- `JWT_SECRET` không còn giá trị mặc định công khai. Đặt một khoá Base64 ngẫu nhiên chứa ít nhất 32 byte. Đổi khoá sẽ làm các access token cũ mất hiệu lực.
- `AI_SERVICE_API_KEY` phải trùng `INTERNAL_API_KEY` của FastAPI và dài ít nhất 32 ký tự ngẫu nhiên. Không đưa khoá này vào frontend.
- Seeder tài khoản chỉ hoạt động với profile `demo` hoặc `test`. Guard kiểm tra mật khẩu demo cũ chỉ hoạt động với profile `prod` hoặc `production`; chạy local/default/dev không bị chặn. Khi triển khai production, bật một trong hai profile này và đổi password hash của tài khoản demo hoặc xoá tài khoản demo bằng quy trình quản trị phù hợp. Guard không tự xoá hay đổi mật khẩu tài khoản.
- Dùng `SPRING_PROFILES_ACTIVE=demo` chỉ khi chủ động chạy môi trường demo riêng.

## Luồng và dữ liệu mới

`POST /interviews/start` nhận `startRequestId` để retry sau lỗi mạng không tạo thêm phiên đã lưu. Mỗi câu trả lời có `clientTurnId` ổn định. Backend lưu câu trả lời trước khi gọi AI, tự gọi AI và lưu lời giám khảo trước khi phát SSE `done`. Huỷ lượt không xoá câu trả lời đã lưu. Sau 330 giây, một pending turn bị bỏ dở có thể được phục hồi khi tải lại chi tiết phiên.

Chấm thất bại giữ phiên để retry; không lưu điểm dự phòng. Phiên phải có ít nhất một câu trả lời có nội dung. Báo cáo camera được chụp trước khi chấm và lưu cùng feedback; thiếu dữ liệu/gián đoạn được biểu diễn rõ, không suy ra 100% trung thực.

`GET /dashboard/overview` trả thống kê từ CV, feedback phỏng vấn và kết quả code của owner. Không có bản ghi thì trả số lượng 0, điểm trung bình null. CV history dùng projection không tải toàn bộ file nhị phân.

Upload CV tối đa 10 MB; backend cho request multipart tối đa 12 MB. CV gốc tải qua endpoint xác thực có kiểm tra owner và `Cache-Control: private, no-store`. Chấm CV dùng `request_id` để retry kết quả đã lưu; trong một instance backend, mỗi tài khoản chỉ chạy một lượt scan cùng lúc. Nhiều instance cần điều phối công việc phân tán nếu muốn tránh hoàn toàn việc gọi AI trùng trước khi kết quả được ghi.

## Kiểm tra

Chạy `mvn test`. Kiểm tra database PostgreSQL thật, migration trên bản sao dữ liệu, camera/microphone trong browser, Ollama/cloud LLM, VieNeu và training GPU vẫn cần môi trường triển khai tương ứng. Unit test không xác nhận chất lượng chấm điểm hay độ chính xác phát hiện gian lận.
