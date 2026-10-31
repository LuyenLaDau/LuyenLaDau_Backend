package com.luyenladau.domain.auth.service;

import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import java.net.URI;

@Service
public class AccountMailService {
    private final JavaMailSender sender;
    private final String username, password, from, frontend;
    public AccountMailService(JavaMailSender sender, @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password, @Value("${app.mail.from:}") String from,
            @Value("${app.frontend-url:http://localhost:5173}") String frontend) {
        this.sender = sender; this.username = username; this.password = password; this.from = from.isBlank() ? username : from;
        URI uri = URI.create(frontend);
        if (!java.util.Set.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getUserInfo() != null)
            throw new IllegalArgumentException("APP_FRONTEND_URL must be an absolute HTTP(S) URL without credentials, query or fragment");
        this.frontend = frontend.replaceAll("/+$", "");
    }
    public boolean ready() { return !username.isBlank() && !password.isBlank() && !from.isBlank(); }
    public void requireReady() { if (!ready()) throw new AppException(ErrorCode.MAIL_UNAVAILABLE); }
    public void send(String recipient, Purpose purpose, String token) {
        requireReady();
        boolean reset = purpose == Purpose.RESET_PASSWORD;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(recipient);
        message.setSubject(reset ? "Luyện Là Đậu - Mã OTP đặt lại mật khẩu" : "Luyện Là Đậu - Mã OTP xác minh email");
        message.setText((reset ? "Mã OTP đặt lại mật khẩu của bạn là:\n\n" + token
                + "\n\nMã có hiệu lực trong 10 phút và chỉ được sử dụng một lần. Nhập mã trên trang đặt lại mật khẩu cùng mật khẩu mới. Không chia sẻ mã này với bất kỳ ai."
                : "Mã OTP xác minh email của bạn là:\n\n" + token
                + "\n\nMã có hiệu lực trong 10 phút và chỉ được sử dụng một lần. Nhập mã trên trang xác minh email để hoàn tất đăng ký. Không chia sẻ mã này với bất kỳ ai.")
                + "\n\nNếu bạn không yêu cầu, hãy bỏ qua email này.\nLuyện Là Đậu");
        sender.send(message);
    }
}
