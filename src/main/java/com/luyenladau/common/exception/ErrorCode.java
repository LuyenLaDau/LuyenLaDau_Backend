package com.luyenladau.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
    // General
    UNCATEGORIZED_EXCEPTION(9999, "Uncategorized error", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_REQUEST(1000, "Invalid request", HttpStatus.BAD_REQUEST),

    // Authentication
    UNAUTHORIZED(1001, "User unauthorized", HttpStatus.UNAUTHORIZED),
    USER_ALREADY_EXISTS(1002, "User already exists", HttpStatus.CONFLICT),
    USER_NOT_FOUND(1003, "User not found", HttpStatus.NOT_FOUND),
    INVALID_CREDENTIALS(1004, "Email, tên đăng nhập hoặc mật khẩu không đúng.", HttpStatus.UNAUTHORIZED),
    INVALID_TOKEN(1005, "Invalid or expired token", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_EXPIRED(1006, "Refresh token has expired", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_NOT_FOUND(1007, "Refresh token not found", HttpStatus.UNAUTHORIZED),
    GOOGLE_AUTH_FAILED(1008, "Google authentication failed", HttpStatus.UNAUTHORIZED),
    EMAIL_ALREADY_EXISTS(1009, "Email already registered", HttpStatus.CONFLICT),
    USERNAME_ALREADY_EXISTS(1010, "Username already taken", HttpStatus.CONFLICT),
    ACCOUNT_GOOGLE_ONLY(1011, "This account uses Google login. Please sign in with Google.", HttpStatus.CONFLICT),
    EMAIL_REGISTERED_WITH_GOOGLE(1012, "This email is already registered via Google. Please sign in with Google or use a different email.", HttpStatus.CONFLICT),
    GOOGLE_LINK_REQUIRED(1013, "Email này đã có tài khoản. Vui lòng xác nhận mật khẩu hiện tại để liên kết Google.", HttpStatus.CONFLICT),
    GOOGLE_ACCOUNT_CONFLICT(1014, "Tài khoản Google không khớp hoặc đã liên kết với một tài khoản khác.", HttpStatus.CONFLICT),
    INVALID_RECOVERY_TOKEN(1015, "Liên kết không hợp lệ, đã sử dụng hoặc đã hết hạn. Vui lòng yêu cầu liên kết mới.", HttpStatus.BAD_REQUEST),
    MAIL_UNAVAILABLE(1016, "Chức năng gửi email chưa sẵn sàng. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE),
    CURRENT_PASSWORD_INCORRECT(1017, "Mật khẩu hiện tại không đúng.", HttpStatus.BAD_REQUEST),
    PASSWORD_REQUIRED(1018, "Vui lòng thiết lập mật khẩu qua email trước khi thực hiện thao tác này.", HttpStatus.CONFLICT),
    PASSWORD_UNCHANGED(1019, "Mật khẩu mới phải khác mật khẩu hiện tại.", HttpStatus.BAD_REQUEST),
    AUTH_RATE_LIMITED(1020, "Bạn thao tác quá nhiều lần. Vui lòng chờ vài phút rồi thử lại.", HttpStatus.TOO_MANY_REQUESTS),
    ACCOUNT_IDENTITY_CONFLICT(1021, "Thông tin tài khoản đang trùng lặp. Vui lòng liên hệ quản trị viên để được hỗ trợ.", HttpStatus.CONFLICT),
    RATE_LIMIT_UNAVAILABLE(1022, "Chức năng bảo vệ tài khoản đang tạm gián đoạn. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE),
    INVALID_PASSWORD_RESET_OTP(1023, "Mã OTP không đúng, đã hết hạn hoặc đã dùng. Nếu nhập sai 5 lần, vui lòng chờ 10 phút rồi yêu cầu mã mới.", HttpStatus.BAD_REQUEST),
    EMAIL_VERIFICATION_REQUIRED(1024, "Vui lòng xác minh email bằng mã OTP trước khi đăng nhập.", HttpStatus.FORBIDDEN),
    INVALID_EMAIL_VERIFICATION_OTP(1025, "Mã OTP xác minh không đúng, đã hết hạn hoặc đã dùng. Nếu nhập sai 5 lần, vui lòng chờ 10 phút rồi yêu cầu mã mới.", HttpStatus.BAD_REQUEST),

    // Authorization
    ACCESS_DENIED(1100, "You do not have permission to access this resource", HttpStatus.FORBIDDEN),

    // Code Execution
    SUBMISSION_NOT_FOUND(2001, "Submission not found", HttpStatus.NOT_FOUND),
    UNSUPPORTED_LANGUAGE(2002, "Unsupported programming language", HttpStatus.BAD_REQUEST),
    CODE_TOO_LONG(2003, "Code exceeds maximum allowed length", HttpStatus.BAD_REQUEST),
    RATE_LIMIT_EXCEEDED(2004, "Rate limit exceeded. Please try again later", HttpStatus.TOO_MANY_REQUESTS),
    EXECUTION_FAILED(2005, "Code execution failed unexpectedly", HttpStatus.INTERNAL_SERVER_ERROR),
    PROBLEM_NOT_FOUND(2006, "Không tìm thấy bài tập.", HttpStatus.NOT_FOUND),
    NO_TEST_CASES(2007, "No test cases found for this problem", HttpStatus.BAD_REQUEST),
    INVALID_TIME_LIMIT(2008, "Giới hạn thực thi vượt quá phạm vi hệ thống cho phép.", HttpStatus.BAD_REQUEST),

    // Admin
    CANNOT_DELETE_SELF(1200, "Cannot delete your own account", HttpStatus.BAD_REQUEST),
    CANNOT_CHANGE_OWN_ROLE(1201, "Cannot change your own role", HttpStatus.BAD_REQUEST),

    PROBLEM_CODE_ALREADY_EXISTS(1202, "Mã bài tập đã tồn tại.", HttpStatus.CONFLICT),
    INVALID_DIFFICULTY(1203, "Độ khó không hợp lệ.", HttpStatus.BAD_REQUEST),
    ACCOUNT_DISABLED(1204, "Tài khoản đang bị khóa. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN),
    LAST_ADMIN_REQUIRED(1205, "Hệ thống phải còn ít nhất một quản trị viên đang hoạt động.", HttpStatus.CONFLICT),
    ADMIN_CONFIRMATION_REQUIRED(1206, "Xác nhận bằng mật khẩu hiện tại hoặc tài khoản Google đã liên kết để tiếp tục.", HttpStatus.PRECONDITION_REQUIRED),
    CONTENT_NOT_PUBLISHED(1207, "Nội dung chưa được xuất bản hoặc đã được lưu trữ.", HttpStatus.CONFLICT),
    CONTENT_DUPLICATE(1208, "Nội dung câu hỏi bị trùng. Hãy kiểm tra trước khi nhập.", HttpStatus.CONFLICT),
    STALE_CONTENT(1209, "Nội dung đã được người khác thay đổi. Hãy tải lại trước khi lưu.", HttpStatus.CONFLICT),
    ADMIN_AI_UNAVAILABLE(1210, "Chưa chạy thử AI được. Vui lòng kiểm tra dịch vụ AI và thử lại.", HttpStatus.SERVICE_UNAVAILABLE),
    ADMIN_AI_BUSY(1211, "Một lượt chạy thử AI đang được xử lý. Vui lòng chờ rồi thử lại.", HttpStatus.TOO_MANY_REQUESTS),
    KNOWLEDGE_UNAVAILABLE(1212, "Chưa xử lý được kho tri thức AI. Vui lòng kiểm tra dịch vụ AI, embedding và cơ sở dữ liệu rồi thử lại.", HttpStatus.SERVICE_UNAVAILABLE),
    KNOWLEDGE_DOCUMENT_NOT_FOUND(1213, "Tài liệu tri thức không còn tồn tại. Vui lòng tải lại danh sách.", HttpStatus.NOT_FOUND),
    ROLE_MANAGEMENT_DISABLED(1214, "Hệ thống chỉ có một quản trị viên. Không hỗ trợ gán hoặc thay đổi quyền tài khoản.", HttpStatus.FORBIDDEN),
    ADMIN_ACCOUNT_PROTECTED(1215, "Không thể khóa hoặc thay đổi trạng thái tài khoản quản trị hệ thống.", HttpStatus.FORBIDDEN),
    AI_SYSTEM_DISABLED(1216, "AI đang tạm dừng để bảo trì. Bạn vẫn có thể xem lịch sử, ôn câu hỏi và luyện code.", HttpStatus.SERVICE_UNAVAILABLE),
    USER_AI_DISABLED(1217, "Quyền sử dụng AI của tài khoản đang bị tắt. Vui lòng liên hệ quản trị viên.", HttpStatus.FORBIDDEN),
    AI_ACCESS_UNAVAILABLE(1218, "Chưa kiểm tra được quyền sử dụng AI. Vui lòng thử lại sau.", HttpStatus.SERVICE_UNAVAILABLE),

    // Interview
    INTERVIEW_FEEDBACK_NOT_FOUND(3001, "Interview feedback not found", HttpStatus.NOT_FOUND),
    INTERVIEW_NOT_FOUND(3002, "Interview session not found", HttpStatus.NOT_FOUND),
    INTERVIEW_CLOSED(3003, "Interview session is closed or expired", HttpStatus.CONFLICT),
    INTERVIEW_BUSY(3004, "A turn is still being saved. Please retry shortly", HttpStatus.CONFLICT),
    AI_UNAVAILABLE(3005, "AI service unavailable. No score has been generated. Please retry", HttpStatus.SERVICE_UNAVAILABLE),
    INSUFFICIENT_INTERVIEW_DATA(3006, "Answer at least one question before requesting a score", HttpStatus.UNPROCESSABLE_ENTITY),
    CV_EVALUATION_NOT_FOUND(3007, "CV evaluation not found", HttpStatus.NOT_FOUND),
    CV_INVALID_DOCUMENT(3008, "File CV không phải PDF/DOCX hợp lệ. Vui lòng kiểm tra file hoặc xuất lại từ bản gốc.", HttpStatus.UNPROCESSABLE_ENTITY),
    CV_TEXT_UNREADABLE(3009, "CV không có đủ văn bản đọc được. Vui lòng dùng PDF có thể chọn/sao chép chữ hoặc file DOCX.", HttpStatus.UNPROCESSABLE_ENTITY),
    TRIAL_ALREADY_USED(3010, "Bạn đã sử dụng lượt dùng thử này.", HttpStatus.CONFLICT),
    TRIAL_REQUEST_CONFLICT(3011, "Yêu cầu dùng thử không khớp với nội dung đã gửi trước đó.", HttpStatus.CONFLICT),
    TRIAL_EXPIRED(3012, "Phiên dùng thử đã hết hạn.", HttpStatus.GONE),
    TRIAL_LIMITED(3013, "Bạn thao tác quá nhanh. Vui lòng thử lại sau.", HttpStatus.TOO_MANY_REQUESTS),
    TRIAL_UNAVAILABLE(3014, "Chưa thể xử lý lượt dùng thử lúc này.", HttpStatus.SERVICE_UNAVAILABLE),

    // Question Bank
    QUESTION_NOT_FOUND(4001, "Question not found", HttpStatus.NOT_FOUND),
    ;

    ErrorCode(int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;
}
