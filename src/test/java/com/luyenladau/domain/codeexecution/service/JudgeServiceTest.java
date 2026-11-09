package com.luyenladau.domain.codeexecution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.SubmitCodeRequest;
import com.luyenladau.common.dto.request.codeexecution.RunCodeRequest;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
        when(problems.getProblemEntity(1L)).thenReturn(Problem.builder().id(1L).timeLimitSeconds(5)
                .boilerplateCode("{\"python\":{}}").build());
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
        var result = judge.submitCode(request(), 10L, "127.0.0.1");
        assertThat(result.getVerdict())
                .isEqualTo(status == SubmissionStatus.TIMEOUT ? "TIME_LIMIT_EXCEEDED" : "COMPILE_ERROR");
        assertThat(result.getTestCaseResults().getFirst().getVerdict()).isEqualTo(result.getVerdict());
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

    @Test
    void authoritativeGoRuntimeStatusIsNotOverriddenByAFileNameInTheStackTrace() {
        prepare(List.of(testCase(false)));
        when(problems.getProblemEntity(1L)).thenReturn(Problem.builder().id(1L).timeLimitSeconds(5)
                .boilerplateCode("{\"go\":{}}").build());
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenReturn(ExecutionResult.builder()
                .status(SubmissionStatus.ERROR).runtimeError(true).exitCode(2)
                .stderr("panic: fixture runtime\nmain.main()\n/box/main.go:2 +0x39").build());
        var request = SubmitCodeRequest.builder().problemId(1L).language("go").code("package main\nfunc main(){panic(1)}").build();
        assertThat(judge.submitCode(request, 10L, "127.0.0.1").getVerdict()).isEqualTo("RUNTIME_ERROR");
    }

    @Test
    void rejectsALanguageNotEnabledForTheProblemInBothRunAndSubmit() {
        when(problems.getProblemEntity(1L)).thenReturn(Problem.builder().id(1L)
                .boilerplateCode("{\"java\":{}}").build());
        assertThatThrownBy(() -> judge.submitCode(request(), 10L, "127.0.0.1"))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.UNSUPPORTED_LANGUAGE));
        assertThatThrownBy(() -> judge.runCode(RunCodeRequest.builder().problemId(1L).language("python").code("pass").build(), 10L, "127.0.0.1"))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.UNSUPPORTED_LANGUAGE));
        verifyNoInteractions(engine, submissions, tests);
    }

    @Test
    void anonymousExecutionNeverCreatesAJob() {
        assertThatThrownBy(() -> judge.submitCode(request(), null, "127.0.0.1"))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        assertThatThrownBy(() -> judge.runCode(new RunCodeRequest(), null, "127.0.0.1"))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        verifyNoInteractions(engine, submissions, tests, problems);
    }

    @Test
    void runDoesNotExposeInfrastructureExceptions() {
        when(problems.getProblemEntity(1L)).thenReturn(Problem.builder().id(1L).timeLimitSeconds(5)
                .boilerplateCode("{\"python\":{}}").build());
        when(submissions.save(any())).thenAnswer(call -> call.getArgument(0));
        when(engine.execute(any(), anyString(), anyString(), anyInt())).thenThrow(new IllegalStateException("http://private-engine:2358 secret"));
        var result = judge.runCode(RunCodeRequest.builder().problemId(1L).language("python").code("pass").build(), 10L, "127.0.0.1");
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
        assertThat(result.getErrorMessage()).isEqualTo("Execution service unavailable. Please try again.");
    }
}
