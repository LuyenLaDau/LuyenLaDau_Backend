package com.luyenladau.domain.admin;

import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.entity.AiPolicySettings;
import com.luyenladau.domain.admin.repository.AiPolicyRepository;
import com.luyenladau.domain.admin.service.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.service.CurrentUserService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiPolicyServiceTest {
    @Mock AiPolicyRepository settings;
    @Mock UserRepository users;
    @Mock CurrentUserService currentUser;
    @Mock AdminConfirmationService confirmation;
    @Mock AdminAuditService audit;
    @InjectMocks AiPolicyService policy;
    User administrator, target;
    AiPolicySettings control;
    @BeforeEach void prepare() {
        administrator = User.builder().id(10L).email("admin@example.test").role(Role.ADMIN).build();
        target = User.builder().id(20L).email("user@example.test").build();
        control = new AiPolicySettings();
    }
    private void actor() {
        when(currentUser.requireId()).thenReturn(10L);
        when(users.lockActiveAdministrators()).thenReturn(List.of(administrator));
    }
    private void access() {
        when(settings.findById(1)).thenReturn(Optional.of(control));
        when(users.findById(20L)).thenReturn(Optional.of(target));
    }
    @Test void permissionChangesTakeEffectWithoutChangingLoginOrRestoringIndividualRestrictions() {
        access(); assertTrue(policy.access(20L).allowed());
        target.setAiEnabled(false); assertFalse(policy.access(20L).allowed());
        control.setEnabled(false); assertFalse(policy.access(20L).allowed());
        control.setEnabled(true); assertFalse(policy.access(20L).allowed());
        assertTrue(target.isEnabled()); assertEquals(0L, target.getSessionVersion());
    }
    @Test void globalDisableAndEnableRequireConfirmationAndRecordBothStates() {
        actor(); when(settings.lockSettings()).thenReturn(Optional.of(control));
        assertFalse(policy.setSystemEnabled(false, "confirmed", null).enabled());
        verify(confirmation).verify(administrator, "confirmed", null);
        verify(audit).record("AI_DISABLED", "AI_SYSTEM", 1, Map.of("enabled", true), Map.of("enabled", false));
        assertTrue(policy.setSystemEnabled(true, "confirmed", null).enabled());
        verify(audit).record("AI_ENABLED", "AI_SYSTEM", 1, Map.of("enabled", false), Map.of("enabled", true));
    }
    @Test void disablingOneUserDoesNotSuspendTheirAccountAndRepeatedRequestsDoNotDuplicateAudit() {
        actor(); when(users.findLockedById(20L)).thenReturn(Optional.of(target));
        policy.setUserEnabled(20L, false, "confirmed", null);
        policy.setUserEnabled(20L, false, "confirmed", null);
        assertFalse(target.isAiEnabled()); assertTrue(target.isEnabled()); assertEquals(0L, target.getSessionVersion());
        verify(audit).record("USER_AI_DISABLED", "USER", 20L, Map.of("aiEnabled", true), Map.of("aiEnabled", false));
        verify(users, times(1)).save(target);
    }
    @Test void invalidAdminConfirmationCannotChangeEitherSetting() {
        actor(); doThrow(new AppException(ErrorCode.ADMIN_CONFIRMATION_REQUIRED)).when(confirmation).verify(any(), any(), any());
        assertThrows(AppException.class, () -> policy.setUserEnabled(20L, false, null, null));
        assertThrows(AppException.class, () -> policy.setSystemEnabled(false, null, null));
        assertTrue(target.isAiEnabled()); assertTrue(control.isEnabled());
        verifyNoInteractions(settings, audit); verify(users, never()).findLockedById(any());
    }
    @Test void administratorCannotBeRestrictedAsAnOrdinaryUser() {
        actor(); when(users.findLockedById(10L)).thenReturn(Optional.of(administrator));
        assertEquals(ErrorCode.ADMIN_ACCOUNT_PROTECTED, assertThrows(AppException.class, () -> policy.setUserEnabled(10L, false, "confirmed", null)).getErrorCode());
        verifyNoInteractions(audit);
    }
    @Test void gateDistinguishesGlobalAndIndividualDisablingWithoutCallingAi() {
        when(currentUser.requireId()).thenReturn(20L); access();
        policy.requireCurrentAccess();
        target.setAiEnabled(false);
        assertEquals(ErrorCode.USER_AI_DISABLED, assertThrows(AppException.class, policy::requireCurrentAccess).getErrorCode());
        control.setEnabled(false);
        assertEquals(ErrorCode.AI_SYSTEM_DISABLED, assertThrows(AppException.class, policy::requireCurrentAccess).getErrorCode());
    }
    @Test void missingConfigurationFailsClosed() {
        when(currentUser.requireId()).thenReturn(20L);
        when(settings.findById(1)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.AI_ACCESS_UNAVAILABLE, assertThrows(AppException.class, policy::requireCurrentAccess).getErrorCode());
    }
}
