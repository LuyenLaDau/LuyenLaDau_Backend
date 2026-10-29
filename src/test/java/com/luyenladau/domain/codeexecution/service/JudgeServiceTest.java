package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.SubmitCodeRequest;
import com.luyenladau.common.enums.*;
import com.luyenladau.domain.codeexecution.engine.ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.*;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import com.luyenladau.domain.codeexecution.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JudgeServiceTest {
    @Mock ExecutionEngine engine;
    @Mock SubmissionRepository submissions;
    @Mock TestCaseRepository tests;
    @Mock ProblemService problems;
    JudgeService judge;

    @BeforeEach
    void setUp() {
        judge = new JudgeService(engine, submissions, tests, problems, new ObjectMapper());
    }

    private void prepare(List<TestCase> cases) {
        when(problems.getProblemEntity(1L)).thenReturn(Problem.builder().id(1L).timeLimitSeconds(5).build());
        when(tests.findByProblemIdOrderByOrderIndexAsc(1L)).thenReturn(cases);
        when(submissions.save(any())).thenAnswer(invocation -> {
            Submission s = invocation.getArgument(0);
            s.setId("submission-id");
            return s;
        });
    }

    private TestCase testCase(boolean hidden) {
        return TestCase.builder().id(1L).input("private input").expectedOutput("ok")
                .orderIndex(1).isHidden(hidden).build();
    }

    private SubmitCodeRequest request() {
        return SubmitCodeRequest.builder().problemId(1L).language("python").code("print('ok')").build();
    }

    @Test
    void acceptsMatchingOutputAndNormalizesNewlines() {
        TestCase tc = testCase(false);
        tc.setExpectedOutput("line 1\nline 2");
        prepare(List.of(tc));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(SubmissionStatus.SUCCESS).exitCode(0)
                        .stdout("line 1\r\nline 2\r\n").build());
        var result = judge.submitCode(request(), 10L, "127.0.0.1");
        assertThat(result.getVerdict()).isEqualTo("ACCEPTED");
        assertThat(result.getTestsPassed()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = SubmissionStatus.class, names = {"PENDING", "RUNNING"})
    void neverAcceptsAnUnfinishedExecution(SubmissionStatus status) {
        prepare(List.of(testCase(false)));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(status).stdout("ok").build());
        var result = judge.submitCode(request(), 10L, "127.0.0.1");
        assertThat(result.getVerdict()).isEqualTo("SYSTEM_ERROR");
        assertThat(result.getTestsPassed()).isZero();
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
    }

    @Test
    void distinguishesInfrastructureFailureFromProgramFailure() {
        prepare(List.of(testCase(false)));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(SubmissionStatus.ERROR).exitCode(-1)
                        .systemError(true).errorMessage("Judge0 API connection refused").build());
        var result = judge.submitCode(request(), 10L, "127.0.0.1");
        assertThat(result.getVerdict()).isEqualTo("SYSTEM_ERROR");
        assertThat(result.getTestCaseResults().getFirst().getErrorMessage()).doesNotContain("connection refused");
    }

    @Test
    void preservesRuntimeErrorVerdictAndHidesPrivateDiagnostics() {
        prepare(List.of(testCase(true)));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(SubmissionStatus.ERROR).exitCode(1)
                        .stdout("private input").stderr("ValueError: private input")
                        .errorMessage("ValueError: private input").build());
        var result = judge.submitCode(request(), 10L, "127.0.0.1");
        assertThat(result.getVerdict()).isEqualTo("RUNTIME_ERROR");
        var detail = result.getTestCaseResults().getFirst();
        assertThat(detail.getInput()).isEqualTo("[Hidden]");
        assertThat(detail.getExpectedOutput()).isEqualTo("[Hidden]");
        assertThat(detail.getActualOutput()).isEqualTo("[Hidden]");
        assertThat(detail.getErrorMessage()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = SubmissionStatus.class, names = {"TIMEOUT", "COMPILE_ERROR"})
    void preservesTimeoutAndCompileVerdicts(SubmissionStatus status) {
        prepare(List.of(testCase(false)));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(status).stdout("").build());
        assertThat(judge.submitCode(request(), 10L, "127.0.0.1").getVerdict())
                .isEqualTo(status == SubmissionStatus.TIMEOUT ? "TIME_LIMIT_EXCEEDED" : "COMPILE_ERROR");
    }

    @Test
    void systemFailureTakesPrecedenceOverWrongAnswer() {
        prepare(List.of(testCase(false), testCase(false)));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(
                ExecutionResult.builder().status(SubmissionStatus.SUCCESS).exitCode(0).stdout("wrong").build(),
                ExecutionResult.builder().status(SubmissionStatus.ERROR).systemError(true).build());
        assertThat(judge.submitCode(request(), 10L, "127.0.0.1").getVerdict()).isEqualTo("SYSTEM_ERROR");
    }

    @Test
    void historyOnlyQueriesJudgedSubmissions() {
        when(submissions.findByProblemIdAndUserIdAndVerdictIsNotNullOrderByCreatedAtDesc(1L, 10L))
                .thenReturn(List.of());
        assertThat(judge.getSubmissionHistory(1L, 10L)).isEmpty();
        verify(submissions, never()).findByProblemIdAndUserIdOrderByCreatedAtDesc(anyLong(), anyLong());
    }
}
