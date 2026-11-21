package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.*;
import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.codeexecution.config.ExecutionLimits;
import com.luyenladau.domain.codeexecution.entity.*;
import com.luyenladau.domain.codeexecution.repository.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminProblemServiceTest {
    private final ProblemRepository problems = mock(ProblemRepository.class);
    private final SubmissionRepository submissions = mock(SubmissionRepository.class);
    private final AdminProblemService service = new AdminProblemService(problems, new ProblemAcceptanceService(submissions),
            new ObjectMapper(), new ExecutionLimits("judge0", 60, 60), mock(com.luyenladau.domain.admin.service.AdminAuditService.class));

    private Problem existing() {
        var problem = Problem.builder().id(1L).code("#001").title("Title").difficulty(Difficulty.EASY)
                .category("Array").description("Description").acceptedRate("50%")
                .timeLimitDisplay("15 mins").build();
        when(problems.findById(1L)).thenReturn(Optional.of(problem));
        return problem;
    }

    private List<CreateProblemRequest.TestCaseItem> cases() {
        return List.of(CreateProblemRequest.TestCaseItem.builder().input("a").expectedOutput("").orderIndex(4).build(),
                CreateProblemRequest.TestCaseItem.builder().input("b").expectedOutput("b").orderIndex(4).isHidden(true).build());
    }

    @Test void createUsesListOrderAndPreservesEmptyOutputAndHiddenFlag() {
        when(problems.nextCodeNumber()).thenReturn(42L);
        when(problems.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var result = service.createProblem(CreateProblemRequest.builder().code("#999").title("Title")
                .difficulty("EASY").category("Array").description("Description").timeLimitSeconds(60)
                .testCases(cases()).build());
        assertThat(result.getTestCases()).extracting(tc -> tc.getOrderIndex()).containsExactly(1, 2);
        assertThat(result.getTestCases().getFirst().getExpectedOutput()).isEmpty();
        assertThat(result.getTestCases().getLast().getIsHidden()).isTrue();
        assertThat(result.getTimeLimitSeconds()).isEqualTo(60);
        assertThat(result.getCode()).isEqualTo("BT000042");
    }

    @Test void ignoresManualStatisticsAndReindexesReplacementTests() {
        var original = existing();
        original.getTestCases().add(TestCase.builder().input("old").expectedOutput("old").build());
        when(problems.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var result = service.updateProblem(1L, UpdateProblemRequest.builder().acceptedRate("")
                .timeLimitDisplay("").testCases(cases()).build());
        assertThat(result.getAcceptedRate()).isNull();
        assertThat(result.getTimeLimitDisplay()).isEqualTo("10 gi\u00e2y");
        assertThat(result.getTestCases()).extracting(tc -> tc.getOrderIndex()).containsExactly(1, 2);
        assertThat(result.getTestCases()).extracting(tc -> tc.getInput()).containsExactly("a", "b");
    }

    @Test void legacyDisplayStatisticsAreNotReturned() {
        existing();
        when(problems.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var result = service.updateProblem(1L, UpdateProblemRequest.builder().title("New title").build());
        assertThat(result.getAcceptedRate()).isNull();
        assertThat(result.getTimeLimitDisplay()).isEqualTo("10 gi\u00e2y");
    }

    @Test void rejectsLimitsAboveConfiguredEngineMaximumInsteadOfSilentlyClamping() {
        var limitedService = new AdminProblemService(problems, new ProblemAcceptanceService(submissions), new ObjectMapper(),
                new ExecutionLimits("docker", 60, 15), mock(com.luyenladau.domain.admin.service.AdminAuditService.class));
        assertThatThrownBy(() -> limitedService.createProblem(CreateProblemRequest.builder().timeLimitSeconds(16).build()))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_TIME_LIMIT));
        verifyNoInteractions(problems);
    }

    @Test void deleteRemovesFromCatalogWithoutDeletingHistoricalSubmissions() {
        var problem = existing();
        service.deleteProblem(1L);
        assertThat(problem.getStatus()).isEqualTo(com.luyenladau.common.enums.ContentStatus.ARCHIVED);
        assertThat(problem.getDeletedAt()).isNotNull();
        assertThatThrownBy(() -> service.getProblemById(1L)).isInstanceOf(AppException.class);
        verify(problems).save(problem);
        verify(problems, never()).delete(any());
        verifyNoInteractions(submissions);
    }
}
