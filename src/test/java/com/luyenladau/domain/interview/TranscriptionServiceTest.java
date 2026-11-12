package com.luyenladau.domain.interview;

import com.luyenladau.domain.interview.service.TranscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TranscriptionServiceTest {
    MockRestServiceServer server;
    TranscriptionService service;
    @BeforeEach void setup() {
        var builder = RestClient.builder().baseUrl("http://ai").defaultHeader("X-Internal-API-Key", "test-internal-key");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new TranscriptionService(builder.build());
    }
    MockMultipartFile audio() { return new MockMultipartFile("file", "unsafe-name.webm", "audio/webm", new byte[]{1,2,3}); }

    @Test void forwardsMultipartAndInternalKey() {
        server.expect(requestTo("http://ai/stt/transcriptions"))
                .andExpect(method(HttpMethod.POST)).andExpect(header("X-Internal-API-Key", "test-internal-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andRespond(withSuccess("{\"text\":\"Hello\"}", MediaType.APPLICATION_JSON));
        assertThat(service.transcribe(audio(), "vi").path("text").asText()).isEqualTo("Hello");
        server.verify();
    }
    @Test void emptyAudioNeverReachesAi() {
        assertThatThrownBy(() -> service.transcribe(new MockMultipartFile("file", new byte[0]), "vi"))
                .isInstanceOf(ResponseStatusException.class);
        server.verify();
    }
    @Test void mapsBusyResponse() {
        server.expect(requestTo("http://ai/stt/transcriptions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> service.transcribe(audio(), "vi"))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(429));
    }
    @Test void rejectsMalformedAiResponse() {
        server.expect(requestTo("http://ai/stt/transcriptions")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.transcribe(audio(), "vi"))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(502));
    }
}
