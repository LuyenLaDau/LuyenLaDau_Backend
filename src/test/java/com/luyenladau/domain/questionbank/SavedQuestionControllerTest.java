package com.luyenladau.domain.questionbank;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.questionbank.controller.SavedQuestionController;
import com.luyenladau.domain.questionbank.service.SavedQuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = SavedQuestionController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class SavedQuestionControllerTest {
    @Autowired MockMvc mvc;
    @MockBean SavedQuestionService service;
    @MockBean UserRepository users;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;
    @MockBean RedisRateLimiter rateLimiter;
    private static final UUID ID = UUID.fromString("3ecb353c-c75c-4ce2-b9ef-699ed2c50ca0");

    @Test void anonymousRequestsCannotReadOrMutatePersonalData() throws Exception {
        mvc.perform(get("/me/saved-questions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/me/saved-questions/summary")).andExpect(status().isUnauthorized());
        mvc.perform(put("/me/saved-questions/" + ID).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/me/saved-questions/" + ID)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test @WithMockUser(username = "owner@example.test", roles = "USER")
    void regularUserCanSaveUsingOnlyTheAuthenticatedIdentity() throws Exception {
        when(users.findByEmail("owner@example.test")).thenReturn(Optional.of(User.builder().id(10L).build()));
        mvc.perform(put("/me/saved-questions/" + ID).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":20,\"notes\":\"private\",\"studyStatus\":\"REVIEWING\"}"))
                .andExpect(status().isOk());
        verify(service).save(eq(10L), eq(ID), argThat(request -> request.notes().equals("private")));
        mvc.perform(delete("/me/saved-questions/" + ID)).andExpect(status().isOk());
        verify(service).delete(10L, ID);
    }

    @Test @WithMockUser(username = "missing@example.test")
    void deletedAccountCannotReadPrivateCollections() throws Exception {
        mvc.perform(get("/me/saved-questions")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test @WithMockUser(username = "owner@example.test")
    void invalidStatusAndExcessiveNotesAreRejected() throws Exception {
        mvc.perform(put("/me/saved-questions/" + ID).contentType(MediaType.APPLICATION_JSON)
                .content("{\"studyStatus\":\"UNKNOWN\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/me/saved-questions/" + ID).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notes\":\"" + "a".repeat(4001) + "\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
