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
                .andExpect(jsonPath("$.cpu_time_limit").value(seconds))
                .andExpect(jsonPath("$.wall_time_limit").value(seconds * 2))
                .andRespond(withSuccess("{\"status\":{\"id\":3},\"exit_code\":0}", MediaType.APPLICATION_JSON));
        assertThat(engine.execute(SupportedLanguage.PYTHON, "pass", "", seconds).isSystemError()).isFalse();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 13, 99})
    void unfinishedAndInternalResponsesAreSystemFailures(int status) {
        server.expect(requestTo("http://localhost:2358/submissions?base64_encoded=true&wait=true"))
                .andRespond(withSuccess("{\"status\":{\"id\":" + status + "}}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "print('ok')", "", 5);
        assertThat(result.isSystemError()).isTrue();
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
        server.verify();
    }

    @Test
    void httpFailuresAreSystemFailures() {
        server.expect(anything()).andRespond(withServerError());
        assertThat(engine.execute(SupportedLanguage.PYTHON, "pass", "", 5).isSystemError()).isTrue();
    }

    @Test
    void runtimeErrorsRemainProgramFailures() {
        server.expect(anything()).andRespond(withSuccess(
                "{\"status\":{\"id\":11},\"exit_code\":1,\"stderr\":\"VmFsdWVFcnJvcg==\"}", MediaType.APPLICATION_JSON));
        var result = engine.execute(SupportedLanguage.PYTHON, "raise ValueError()", "", 5);
        assertThat(result.isSystemError()).isFalse();
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.ERROR);
        assertThat(result.getStderr()).isEqualTo("ValueError");
    }
}
