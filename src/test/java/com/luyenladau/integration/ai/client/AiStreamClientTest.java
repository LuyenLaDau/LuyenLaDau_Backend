package com.luyenladau.integration.ai.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest;
import com.luyenladau.common.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AiStreamClientTest {
    private String read(String body) {
        var builder = RestClient.builder().baseUrl("http://ai.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://ai.test/mock-interview/turn-stream")).andRespond(withSuccess(body, MediaType.TEXT_EVENT_STREAM));
        String result = new AiStreamClient(builder.build(), new ObjectMapper()).stream(InterviewTurnAiRequest.builder().build(), event -> {});
        server.verify();
        return result;
    }
    @Test void tokensWithDoneAreAccepted() { assertEquals("New question?", read("data: {\"type\":\"token\",\"content\":\"New question?\"}\n\ndata: {\"type\":\"done\"}\n\n")); }
    @Test void disconnectedPartialReplyIsNotACompletedTurn() { assertThrows(AppException.class, () -> read("data: {\"type\":\"token\",\"content\":\"partial\"}\n\n")); }
    @Test void upstreamErrorNeverBecomesACompletedTurn() { assertThrows(AppException.class, () -> read("data: {\"type\":\"error\"}\n\n")); }
    @Test void emptyDoneDoesNotPersistAnEmptyReply() { assertThrows(AppException.class, () -> read("data: {\"type\":\"done\"}\n\n")); }
}
