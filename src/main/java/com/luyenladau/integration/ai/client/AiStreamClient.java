package com.luyenladau.integration.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

@Component
@RequiredArgsConstructor
public class AiStreamClient {
    private final RestClient aiRestClient;
    private final ObjectMapper mapper;

    public String stream(InterviewTurnAiRequest payload, Consumer<JsonNode> onEvent) {
        return aiRestClient.post().uri("/mock-interview/turn-stream").body(payload)
                .exchange((request, response) -> {
                    if (!response.getStatusCode().is2xxSuccessful()) throw new AppException(ErrorCode.AI_UNAVAILABLE);
                    StringBuilder text = new StringBuilder();
                    boolean done = false;
                    try (var reader = new BufferedReader(new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (!line.startsWith("data: ")) continue;
                            var event = mapper.readTree(line.substring(6));
                            String type = event.path("type").asText();
                            if ("error".equals(type)) throw new AppException(ErrorCode.AI_UNAVAILABLE);
                            if ("token".equals(type)) {
                                text.append(event.path("content").asText());
                                if (text.length() > 16000) throw new AppException(ErrorCode.AI_UNAVAILABLE);
                                onEvent.accept(event);
                            }
                            if ("done".equals(type)) { done = true; break; }
                        }
                    }
                    if (!done || text.toString().isBlank()) throw new AppException(ErrorCode.AI_UNAVAILABLE);
                    return text.toString().trim();
                });
    }
}
