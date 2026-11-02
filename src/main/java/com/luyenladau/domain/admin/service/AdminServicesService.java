package com.luyenladau.domain.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;

@Service
public class AdminServicesService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final String aiUrl, aiKey, judgeUrl, judgeToken;
    private final ObjectMapper json;
    public AdminServicesService(ObjectMapper json, @Value("${ai.service.base-url}") String aiUrl, @Value("${ai.service.api-key}") String aiKey,
            @Value("${code-execution.judge0.api-url}") String judgeUrl, @Value("${code-execution.judge0.auth-token:}") String judgeToken) {
        this.json = json; this.aiUrl = aiUrl; this.aiKey = aiKey; this.judgeUrl = judgeUrl; this.judgeToken = judgeToken;
    }
    public record AI(boolean reachable, String provider, String model, boolean embeddingLoaded, boolean inferenceTested) {}
    public record Services(AI ai, boolean judgeReachable) {}
    public Services status() {
        AI ai = new AI(false, null, null, false, false);
        try {
            var result = client.send(request(aiUrl, "/health/status", "X-Internal-API-Key", aiKey), HttpResponse.BodyHandlers.ofString());
            if (result.statusCode() == 200) {
                var data = json.readTree(result.body());
                ai = new AI(true, data.path("provider").asText(), data.path("model").asText(), data.path("embedding_loaded").asBoolean(), false);
            }
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        catch (Exception unavailable) { /* Return availability only, never upstream credentials/errors. */ }
        boolean judge = false;
        try { judge = client.send(request(judgeUrl, "/system_info", "X-Auth-Token", judgeToken), HttpResponse.BodyHandlers.discarding()).statusCode() == 200; }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        catch (Exception unavailable) { /* Service remains down until a subsequent probe succeeds. */ }
        return new Services(ai, judge);
    }
    private HttpRequest request(String base, String path, String header, String value) {
        var builder = HttpRequest.newBuilder(URI.create(base.replaceAll("/+$", "") + path)).timeout(Duration.ofSeconds(3)).GET();
        if (value != null && !value.isBlank()) builder.header(header, value);
        return builder.build();
    }
}
