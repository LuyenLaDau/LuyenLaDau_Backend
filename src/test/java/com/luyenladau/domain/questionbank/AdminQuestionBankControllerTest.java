package com.luyenladau.domain.questionbank;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.questionbank.controller.AdminQuestionBankController;
import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import com.luyenladau.domain.questionbank.service.QuestionBankService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = AdminQuestionBankController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, QuestionBankService.class})
class AdminQuestionBankControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.domain.admin.service.AdminAuditService audit;
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;

    @Autowired MockMvc mvc;
    @MockBean QuestionBankRepository repository;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;
    private static final String VALID = "{\"category\":\"Technical\",\"level\":\"Mid\",\"question\":\"Question\",\"answer\":\"Answer\"}";

    @ParameterizedTest @ValueSource(strings = {
            "[]", "[null]", "[{}]", "[{\"question\":\" \",\"answer\":\" \"}]",
            "[{\"category\":\"Tech\",\"level\":\"Junior\",\"question\":\"q\",\"answer\":\"a\",\"skills\":[\" \"]}]",
            "[{\"category\":\"Tech\",\"level\":\"Junior\",\"question\":\"q\",\"answer\":\"a\",\"target_roles\":[null]}]"
    })
    @WithMockUser(roles = "ADMIN")
    void rejectsInvalidImportsBeforePersistence(String body) throws Exception {
        for (String prefix : List.of("/admin/question-bank", "/admin/questions")) {
            mvc.perform(post(prefix + "/batch").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        }
        verifyNoInteractions(repository);
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/question-bank", "/admin/questions"})
    @WithMockUser(roles = "ADMIN")
    void rejectsOversizedAndMixedInvalidBatchesAtomically(String prefix) throws Exception {
        String oversized = "[" + String.join(",", Collections.nCopies(101, VALID)) + "]";
        for (String body : List.of(oversized, "[" + VALID + ",{}]", "[" + VALID + ",null]")) {
            mvc.perform(post(prefix + "/batch").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(repository);
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/question-bank", "/admin/questions"})
    @WithMockUser(roles = "ADMIN")
    void importsValidQuestionsAndPreservesTagNames(String prefix) throws Exception {
        when(repository.saveAll(any())).thenAnswer(invocation -> {
            List<QuestionBank> items = invocation.getArgument(0);
            items.forEach(item -> item.setId(UUID.randomUUID()));
            return items;
        });
        String item = VALID.substring(0, VALID.length() - 1) + ",\"target_roles\":[\"Engineer, Backend\"]}";
        mvc.perform(post(prefix + "/batch").contentType(MediaType.APPLICATION_JSON).content("[" + item + "]"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.result[0].targetRoles[0]").value("Engineer, Backend"));
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/question-bank", "/admin/questions"})
    @WithMockUser(roles = "ADMIN")
    void canClearDomainAndKeepTagArrays(String prefix) throws Exception {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(QuestionBank.builder().id(id).domain("Old")
                .question("q").answer("a").category("Tech").level("Mid").build()));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        mvc.perform(put(prefix + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"domain\":\"\",\"targetRoles\":[\"Engineer, Backend\"],\"skills\":[\"React, TypeScript\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.domain").value(""))
                .andExpect(jsonPath("$.result.skills[0]").value("React, TypeScript"));
        var saved = ArgumentCaptor.forClass(QuestionBank.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getDomain()).isEmpty();
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/question-bank", "/admin/questions"})
    void anonymousCannotImport(String prefix) throws Exception {
        mvc.perform(post(prefix + "/batch").contentType(MediaType.APPLICATION_JSON).content("[" + VALID + "]"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/question-bank", "/admin/questions"})
    @WithMockUser(roles = "USER")
    void regularUserCannotImport(String prefix) throws Exception {
        mvc.perform(post(prefix + "/batch").contentType(MediaType.APPLICATION_JSON).content("[" + VALID + "]"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }
}
