package com.luyenladau.domain.codeexecution.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.enums.*;
import com.luyenladau.domain.codeexecution.config.Judge0Config;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class Judge0ExecutionEngineTest {
    private final Judge0Config config = new Judge0Config();
    private final RestTemplate rest = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.createServer(rest);
    private final Judge0ExecutionEngine engine = new Judge0ExecutionEngine(config, rest, new ObjectMapper());

    @ParameterizedTest
    @ValueSource(ints = {1, 10, 60})
    void honorsTheProblemTimeLimitInsteadOfClampingToTheDefault(int seconds) {
        server.expect(anything())
                .andExpect(queryParam("fields", org.hamcrest.Matchers.containsString("exit_code")))
                .andExpect(jsonPath("$.cpu_time_limit").value(seconds))
                .andExpect(jsonPath("$.wall_time_limit").value(seconds * 2))
                .andExpect(jsonPath("$.max_file_size").value(1024))
                .andExpect(jsonPath("$.enable_network").value(false))
                .andRespond(withSuccess("{\"status\":{\"id\":3},\"exit_code\":0}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "pass", "", seconds);
        assertThat(result.isSystemError()).isFalse();
        assertThat(result.getExitCode()).isZero();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 13, 99})
    void unfinishedAndInternalResponsesAreSystemFailures(int status) {
        server.expect(requestTo("http://localhost:2358/submissions?base64_encoded=true&wait=false"))
                .andRespond(withSuccess("{\"status\":{\"id\":" + status + "}}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "print('ok')", "", 5);
        assertThat(result.isSystemError()).isTrue();
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
        server.verify();
    }

    @Test
    void httpFailuresAreSystemFailures() {
        server.expect(anything()).andRespond(withServerError());
        var result = engine.execute(SupportedLanguage.PYTHON, "pass", "", 5);
        assertThat(result.isSystemError()).isTrue();
        assertThat(result.getErrorMessage()).isEqualTo("Execution service unavailable. Please try again.");
    }

    @Test
    void queuesOnTheWorkerAndPollsQueuedAndProcessingJobsWithAuthentication() {
        config.setAuthToken("test-auth-token");
        String token = "a56e235d-d338-40d4-a450-e90bd3c60ba3";
        String poll = "http://localhost:2358/submissions/" + token + "?base64_encoded=true&fields=status,stdout,stderr,compile_output,time,memory,exit_code";
        server.expect(requestTo("http://localhost:2358/submissions?base64_encoded=true&wait=false"))
                .andExpect(method(HttpMethod.POST)).andExpect(header("X-Auth-Token", "test-auth-token"))
                .andRespond(withSuccess("{\"token\":\"" + token + "\"}", MediaType.APPLICATION_JSON));
        for (int status : new int[]{1, 2}) {
            server.expect(requestTo(poll)).andExpect(method(HttpMethod.GET))
                    .andExpect(header("X-Auth-Token", "test-auth-token"))
                    .andRespond(withSuccess("{\"status\":{\"id\":" + status + "}}", MediaType.APPLICATION_JSON));
        }
        server.expect(requestTo(poll)).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Auth-Token", "test-auth-token"))
                .andRespond(withSuccess("{\"status\":{\"id\":3},\"stdout\":\"b2sK\",\"exit_code\":0}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "print('ok')", "", 5);
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.SUCCESS);
        assertThat(result.getStdout()).isEqualTo("ok\n");
        assertThat(result.isSystemError()).isFalse();
        server.verify();
    }

    @Test
    void rejectsMalformedJobTokensWithoutFollowingAnUnexpectedUrl() {
        server.expect(anything()).andRespond(withSuccess("{\"token\":\"../../other\"}", MediaType.APPLICATION_JSON));
        assertThat(engine.execute(SupportedLanguage.PYTHON, "pass", "", 5).isSystemError()).isTrue();
        server.verify();
    }

    @Test
    void internalEngineDiagnosticsAreNotReturnedToTheBrowser() {
        server.expect(anything()).andRespond(withSuccess(
                "{\"status\":{\"id\":13},\"stdout\":\"cHJpdmF0ZQ==\",\"stderr\":\"cHJpdmF0ZQ==\"}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "pass", "", 5);
        assertThat(result.isSystemError()).isTrue();
        assertThat(result.getStdout()).isEmpty();
        assertThat(result.getStderr()).isEmpty();
        assertThat(result.getErrorMessage()).doesNotContain("private");
    }

    @Test
    void runtimeErrorsRemainProgramFailures() {
        server.expect(anything()).andRespond(withSuccess(
                "{\"status\":{\"id\":11},\"exit_code\":1,\"stderr\":\"VmFsdWVFcnJvcg==\"}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "raise ValueError()", "", 5);
        assertThat(result.isSystemError()).isFalse();
        assertThat(result.isRuntimeError()).isTrue();
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
        assertThat(result.getStderr()).isEqualTo("ValueError");
        assertThat(result.getExitCode()).isEqualTo(1);
    }
}
