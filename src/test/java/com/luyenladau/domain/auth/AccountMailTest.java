package com.luyenladau.domain.auth;

import com.luyenladau.domain.auth.service.AccountMailService;
import com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose;
import com.luyenladau.common.validation.PasswordValidator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class AccountMailTest {
    @Test void resetAndVerificationEmailsContainOtpWithoutTokenLinks() {
        JavaMailSender sender = mock(JavaMailSender.class);
        var mail = new AccountMailService(sender, "sender@gmail.com", "app-password-fixture", "", "https://app.example.test/");
        mail.send("owner@example.test", Purpose.RESET_PASSWORD, "012345");
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class); verify(sender).send(message.capture());
        assertEquals("sender@gmail.com", message.getValue().getFrom());
        assertTrue(message.getValue().getText().contains("012345"));
        assertFalse(message.getValue().getText().contains("/reset-password"));
        assertFalse(message.getValue().getText().contains("?token="));
        clearInvocations(sender); mail.send("owner@example.test", Purpose.VERIFY_EMAIL, "065432");
        verify(sender).send(message.capture());
        assertTrue(message.getValue().getText().contains("065432"));
        assertFalse(message.getValue().getText().contains("#token="));
        assertThrows(IllegalArgumentException.class, () -> new AccountMailService(sender, "x", "y", "z", "https://app.example.test/?return=evil"));
    }
    @Test void unconfiguredEmailIsReportedBeforeAnyRecipientIsContacted() {
        var sender = mock(JavaMailSender.class); var mail = new AccountMailService(sender, "", "", "", "http://localhost:5173");
        assertFalse(mail.ready()); assertThrows(com.luyenladau.common.exception.AppException.class, mail::requireReady); verifyNoInteractions(sender);
    }
    @Test void passwordValidationRespectsTheBcryptByteLimit() {
        var validator = new PasswordValidator();
        assertTrue(validator.isValid("Password123!", null)); assertFalse(validator.isValid("short1A", null));
        assertFalse(validator.isValid("A1" + "é".repeat(40), null)); assertFalse(validator.isValid("lowercase123", null));
    }
}
