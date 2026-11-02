package com.luyenladau.domain.questionbank;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.questionbank.controller.QuestionBankController;
import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import com.luyenladau.domain.questionbank.service.QuestionBankService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = QuestionBankController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, QuestionBankService.class})
class QuestionBankControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.domain.admin.service.AdminAuditService audit;
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;

    @Autowired MockMvc mvc;
    @MockBean QuestionBankRepository repository;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;
    private static final UUID ID = UUID.fromString("3ecb353c-c75c-4ce2-b9ef-699ed2c50ca0");
    private static final String CREATE_BODY = """
        {"category":"Technical","level":"Junior","question":"Question?","answer":"Answer"}
        """;

    private String mutationPath(String method, String prefix) {
        return "POST".equals(method) ? prefix : prefix + "/" + ID;
    }

    private String mutationBody(String method) {
        return "POST".equals(method) ? CREATE_BODY : "{\"answer\":\"Updated answer\"}";
    }

    @ParameterizedTest
    @CsvSource({"POST,/question-bank", "PUT,/question-bank", "DELETE,/question-bank",
            "POST,/api/question-bank", "PUT,/api/question-bank", "DELETE,/api/question-bank"})
    void anonymousCannotMutateEitherAlias(String method, String prefix) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), mutationPath(method, prefix))
                        .contentType(MediaType.APPLICATION_JSON).content(mutationBody(method)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({"POST,/question-bank", "PUT,/question-bank", "DELETE,/question-bank",
            "POST,/api/question-bank", "PUT,/api/question-bank", "DELETE,/api/question-bank"})
    @WithMockUser(roles = "USER")
    void regularUserCannotMutateEitherAlias(String method, String prefix) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), mutationPath(method, prefix))
                        .contentType(MediaType.APPLICATION_JSON).content(mutationBody(method)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({"POST,/question-bank", "PUT,/question-bank", "DELETE,/question-bank",
            "POST,/api/question-bank", "PUT,/api/question-bank", "DELETE,/api/question-bank"})
    @WithMockUser(roles = "ADMIN")
    void adminCanMutateEitherAlias(String method, String prefix) throws Exception {
        when(repository.existsById(ID)).thenReturn(true);
        when(repository.findById(ID)).thenReturn(Optional.of(QuestionBank.builder().id(ID).category("Technical")
                .level("Junior").question("Original question").answer("Original answer").build()));
        when(repository.save(any())).thenAnswer(invocation -> {
            QuestionBank item = invocation.getArgument(0); item.setId(ID); return item;
        });
        mvc.perform(request(HttpMethod.valueOf(method), mutationPath(method, prefix))
                        .contentType(MediaType.APPLICATION_JSON).content(mutationBody(method)))
                .andExpect(status().isOk());
        verify(repository).save(any(QuestionBank.class));
        verify(repository, never()).deleteById(any());
    }

    @ParameterizedTest @ValueSource(strings = {"/question-bank", "/api/question-bank"})
    void anonymousCanReadQuestionsAndFilterOptions(String prefix) throws Exception {
        when(repository.findPublishedWithFilters(any(), any(), any(), any(), any())).thenAnswer(
                invocation -> Page.empty(invocation.getArgument(4)));
        when(repository.findPublishedDistinctCategories()).thenReturn(List.of("Technical"));
        when(repository.findPublishedDistinctLevels()).thenReturn(List.of("Junior"));
        when(repository.findPublishedDistinctDomains()).thenReturn(List.of("General Tech"));
        mvc.perform(get(prefix)).andExpect(status().isOk()).andExpect(jsonPath("$.result.content").isArray());
        mvc.perform(get(prefix + "/filters")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.categories[0]").value("Technical"));
    }

    @ParameterizedTest @ValueSource(strings = {"page=-1&size=12", "page=0&size=0", "size=100000", "page=abc"})
    void invalidPaginationReturnsBadRequest(String query) throws Exception {
        mvc.perform(get("/question-bank?" + query)).andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test void maximumPageSizeIsBoundedAndSortHasATieBreaker() throws Exception {
        when(repository.findPublishedWithFilters(any(), any(), any(), any(), any())).thenAnswer(
                invocation -> Page.empty(invocation.getArgument(4)));
        mvc.perform(get("/question-bank?size=100")).andExpect(status().isOk());
        var pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findPublishedWithFilters(any(), any(), any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getSort().getOrderFor("created_at")).isNotNull();
        assertThat(pageable.getValue().getSort().getOrderFor("id")).isNotNull();
    }

    @ParameterizedTest @ValueSource(strings = {"category", "level", "question", "answer"})
    @WithMockUser(roles = "ADMIN")
    void blankRequiredUpdateFieldsAreRejected(String field) throws Exception {
        mvc.perform(put("/question-bank/" + ID).contentType(MediaType.APPLICATION_JSON)
                .content("{\"" + field + "\":\" \"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test void invalidQuestionIdReturnsBadRequest() throws Exception {
        mvc.perform(get("/question-bank/not-a-uuid")).andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }
}
