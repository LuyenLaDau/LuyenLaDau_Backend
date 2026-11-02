package com.luyenladau.domain.admin;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.luyenladau.domain.admin.service.AdminConfirmationService;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.service.AuthService;
import com.luyenladau.common.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminConfirmationServiceTest {
    final AuthService auth = mock(AuthService.class);
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    final AdminConfirmationService confirmation = new AdminConfirmationService(encoder, auth);

    @Test void passwordMustMatchTheActingAdministrator() {
        var actor = User.builder().password(encoder.encode("CorrectAdminPassword123!")).build();
        assertThrows(AppException.class, () -> confirmation.verify(actor, "incorrect", null));
        assertDoesNotThrow(() -> confirmation.verify(actor, "CorrectAdminPassword123!", null));
        verifyNoInteractions(auth);
    }

    @Test void googleConfirmationMustBeFreshAndBelongToTheLinkedIdentity() {
        var actor = User.builder().googleId("linked-identity").build();
        long now = Instant.now().getEpochSecond();
        when(auth.verifiedGoogle("valid")).thenReturn(new GoogleIdToken.Payload().setSubject("linked-identity").setIssuedAtTimeSeconds(now));
        assertDoesNotThrow(() -> confirmation.verify(actor, null, "valid"));
        when(auth.verifiedGoogle("other")).thenReturn(new GoogleIdToken.Payload().setSubject("other-identity").setIssuedAtTimeSeconds(now));
        when(auth.verifiedGoogle("old")).thenReturn(new GoogleIdToken.Payload().setSubject("linked-identity").setIssuedAtTimeSeconds(now - 601));
        when(auth.verifiedGoogle("future")).thenReturn(new GoogleIdToken.Payload().setSubject("linked-identity").setIssuedAtTimeSeconds(now + 600));
        for (String rejected : new String[]{"other", "old", "future"}) assertThrows(AppException.class, () -> confirmation.verify(actor, null, rejected));
        assertThrows(AppException.class, () -> confirmation.verify(actor, null, null));
    }
}
