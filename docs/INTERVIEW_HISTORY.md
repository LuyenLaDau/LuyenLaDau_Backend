# Lịch sử và luyện lại phỏng vấn

- Frontend: `/interviews/history` có phân trang 12/24/48 phiên; `/interviews/review?id=...` đọc lại hội thoại, kể cả phiên đã dừng; `/interviews/retry?id=...` xác nhận luyện lại. Có lối vào từ trang thiết lập và báo cáo.
- `GET /interviews/attempts?page=0&size=12`: danh sách tóm tắt theo tài khoản đăng nhập, mới nhất trước, không tải toàn bộ hội thoại/CV. Điểm `null` là chưa có điểm; điểm 0 được giữ nguyên. Endpoint `/interviews/history` cũ vẫn tương thích.
- `POST /interviews/{sourceId}/retry`, body `{ "startRequestId": "UUID" }`: chỉ luyện lại phiên đã hoàn thành hoặc đã dừng của chính tài khoản. Tạo phiên và hội thoại mới; sao chép persona, vị trí, cấp độ, thời lượng, ngôn ngữ, chế độ giám sát, CV/JD và ngữ cảnh đã lưu. Không nhận các giá trị thay thế từ trình duyệt.
- `interview_sessions.retry_of_session_id` là UUID nullable, trỏ tới lần luyện trực tiếp trước đó. Phiên cũ, hội thoại và feedback không bị cập nhật/xoá khi luyện lại. Không có khoá ngoại tự tham chiếu để không thay đổi luồng xoá dữ liệu của tài khoản.
- Khoá phiên nguồn và kiểm tra `startRequestId` theo owner trước khi gọi AI, tránh tạo thêm phiên khi gửi lại cùng yêu cầu. Nếu AI lỗi, không lưu phiên/câu hỏi giả. Client giữ request ID trong navigation state trong lúc mở phòng.
- AI start nhận `previous_questions` (tối đa 8 lời người phỏng vấn, cắt mỗi lời 600 ký tự) để ưu tiên tình huống mở đầu khác, độ khó tương đương. Không dùng câu trả lời hay điểm lần cũ làm câu trả lời/điểm lần mới. Đây là chỉ dẫn sinh câu hỏi, không đảm bảo mọi câu đều khác tuyệt đối.
- Báo cáo phiên luyện lại tải feedback của lần trước qua API kiểm tra owner và so sánh 7 điểm (tổng và 6 tiêu chí), kèm mức tăng/giảm. Thiếu điểm hiển thị `—`; phiên trước chưa có điểm không làm hỏng báo cáo lần mới. Có liên kết xem lại hội thoại trước.
- Phiên có giám sát camera yêu cầu đồng ý chính sách và kiểm tra camera lại trước khi mở phòng.

## Khởi chạy

Khởi động lại backend và dịch vụ AI sau khi cập nhật. Backend đang dùng `spring.jpa.hibernate.ddl-auto=update` nên thêm cột nullable khi khởi động; dữ liệu phiên cũ vẫn dùng được. Với môi trường quản lý schema thủ công, thêm cột UUID nullable `retry_of_session_id` vào `interview_sessions` trước khi triển khai.

## Kiểm tra

- Frontend: 110 test qua; TypeScript, lint toàn repo, Vite build qua.
- Backend: 193 test qua, gồm retry/owner/idempotency/lỗi AI và kiểm tra truy vấn phân trang bằng H2 có feedback thật, điểm 0 và phiên tài khoản khác.
- AI: 56 test qua, 8 test tích hợp mô hình tuỳ chọn được bỏ qua; kiểm tra prompt luyện lại và hợp đồng API không gọi nhà cung cấp AI thật.
- Chrome với API fixture: thiết lập → lịch sử → kết quả/so sánh → luyện lại → phòng mới; lịch sử lỗi/chưa có dữ liệu, hội thoại cũ; 1440/390/320px không tràn ngang hoặc lỗi JS. Bằng chứng nằm trong `review/interview-history-*` và ảnh `review/interview-{history,comparison,retry,transcript}-*.png` ở workspace.
