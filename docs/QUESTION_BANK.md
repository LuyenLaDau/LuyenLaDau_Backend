# Question Bank và góc ôn tập cá nhân

Bộ mặc định gồm 40 câu hỏi và gợi ý trả lời tiếng Việt, chia thành 8 chủ đề:
backend, frontend, cơ sở dữ liệu, DevOps, bảo mật, dữ liệu/AI, kiểm thử và làm việc nhóm.
Nguồn dùng chung cho khởi tạo database mới và công cụ thay nội dung là
`src/main/resources/data/question-bank.vi.json`.

Seeder chỉ khởi tạo một lần. Khởi động lại không xoá câu hỏi do quản trị viên sửa,
không khôi phục câu đã xoá và không thay dữ liệu ở database đã khởi tạo.

## Dữ liệu cá nhân

Người dùng có thể lưu câu hỏi, đọc lại, sửa ghi chú và mức độ ghi nhớ, hoặc bỏ lưu.
Ba trạng thái là `TO_REVIEW`, `REVIEWING`, `MASTERED`. Ghi chú tối đa 4000 ký tự.
Trong giao diện, bấm **Lưu câu hỏi** để mở **Ôn tập & ghi chú**. Ba trạng thái
**Muốn ôn tập**, **Đang ôn tập**, **Đã nắm vững** hiển thị thành các lựa chọn
radio; chỉ chọn một trạng thái rồi bấm **Lưu thay đổi**. Với câu đã lưu, bấm
**Ôn tập & ghi chú** để mở lại. Các mục tiến độ ở sidebar dùng để lọc câu đã lưu.
Lưu cùng câu nhiều lần không tạo bản trùng. Giao diện gửi version khi sửa để phát
hiện xung đột giữa các tab; lỗi mạng giữ nguyên nội dung đang soạn.

Tất cả endpoint dưới đây yêu cầu đăng nhập và lấy chủ sở hữu từ tài khoản đã xác
thực, không nhận user ID từ client:

| Endpoint | Chức năng |
|---|---|
| `GET /me/saved-questions` | Phân trang, lọc chủ đề/cấp độ/trạng thái, tìm trong câu hỏi/đáp án/ghi chú |
| `GET /me/saved-questions/summary` | Tổng số đã lưu và số câu ở từng trạng thái |
| `GET /me/saved-questions/ids?ids=uuid,uuid` | Trạng thái lưu cho tối đa 100 câu trên trang |
| `GET /me/saved-questions/{questionId}` | Chi tiết bản lưu và ghi chú của người hiện tại |
| `PUT /me/saved-questions/{questionId}` | Lưu mới hoặc cập nhật `notes`, `studyStatus`, `version` |
| `DELETE /me/saved-questions/{questionId}` | Bỏ lưu và xoá ghi chú cá nhân; không xoá câu hỏi chung |

Nội dung câu hỏi chung tiếp tục do ADMIN quản lý. Câu đã lưu trước khi bị archive
vẫn đọc được trong bộ sưu tập; câu chuyển sang draft được ẩn. Tài khoản khác không
đọc, sửa hoặc xoá bản lưu của chủ sở hữu. Khoá ngoại và ràng buộc duy nhất được
thêm trong `V4__saved_questions.sql`; migration production được Flyway quản lý.

## Thay bộ câu hỏi trên database hiện có

`scripts/replace-question-bank.py` mặc định chỉ kiểm tra. Công cụ đọc kết nối từ
`.env` backend, yêu cầu `psycopg2` và `python-dotenv`:

```powershell
python scripts/replace-question-bank.py
python scripts/replace-question-bank.py --apply
```

`--apply` sao lưu các hàng bị ảnh hưởng trước khi thay nội dung trong một transaction.
Nó xoá câu hỏi cũ và các bản lưu cá nhân gắn với chúng rồi thêm bộ tiếng Việt, nên
chỉ dùng khi chủ động muốn thay toàn bộ Question Bank. Bản sao mặc định ở
`../review/question-bank-backups/`; giữ file riêng vì có thể chứa ghi chú cá nhân.
Không dùng `TRUNCATE CASCADE`; công cụ dừng nếu có bảng tham chiếu ngoài danh sách
đã hỗ trợ. Tài khoản, phỏng vấn, CV và live coding không nằm trong phạm vi thay dữ liệu.
Không chạy công cụ này như một bước tự động trong mỗi lần triển khai.

## Kiểm thử

```powershell
mvn test "-Dtest=com.luyenladau.domain.questionbank.**"
python scripts/check-postgres.py
```

Kiểm thử bao gồm phân quyền, validation, hai chủ sở hữu riêng biệt, lưu đồng thời,
ghi chú, lọc/tìm kiếm, version xung đột và chính sách draft/archive. Ở frontend,
chạy `npm test`, `npm run lint`, `npm run build`.
