package com.luyenladau.domain.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.List;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class AdminAiService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String baseUrl;
    private final String apiKey;

    public AdminAiService(ObjectMapper json, @Value("${ai.service.base-url}") String baseUrl,
                          @Value("${ai.service.api-key}") String apiKey) {
        this.json = json;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
    }

    public record Status(boolean reachable, String provider, String model, String embeddingModel,
                         Boolean embeddingLoaded, Integer contextWindow, Boolean hybridMemoryEnabled, Integer recentTurns) {}
    public record TestResult(String provider, String model, String response, long durationMs) {}
    public record KnowledgeDocument(long id, String content, Map<String, Object> metadata, String version) {}
    public record KnowledgePage(List<KnowledgeDocument> content, long totalElements, int totalPages, int currentPage, int pageSize) {}

    public KnowledgePage knowledge(int page, int size, String keyword) {
        return knowledgeRequest("GET", "/admin/knowledge?page=" + page + "&size=" + size + "&keyword="
                + URLEncoder.encode(keyword, StandardCharsets.UTF_8), null, KnowledgePage.class);
    }
    public KnowledgeDocument createDocument(String content, Map<String, Object> metadata) {
        return knowledgeRequest("POST", "/admin/knowledge", Map.of("content", content, "metadata", metadata), KnowledgeDocument.class);
    }
    public KnowledgeDocument updateDocument(long id, String content, Map<String, Object> metadata, String version) {
        return knowledgeRequest("PUT", "/admin/knowledge/" + id,
                Map.of("content", content, "metadata", metadata, "version", version), KnowledgeDocument.class);
    }
    public void deleteDocument(long id, String version) {
        knowledgeRequest("DELETE", "/admin/knowledge/" + id + "?version=" + URLEncoder.encode(version, StandardCharsets.UTF_8), null, JsonNode.class);
    }

    private <T> T knowledgeRequest(String method, String path, Object body, Class<T> type) {
        try {
            var builder = request(path, Duration.ofSeconds(body == null ? 10 : 130));
            if (body != null) builder.header("Content-Type", "application/json");
            var response = client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) throw new AppException(ErrorCode.KNOWLEDGE_DOCUMENT_NOT_FOUND);
            if (response.statusCode() == 409) throw new AppException(ErrorCode.STALE_CONTENT);
            if (response.statusCode() == 400 || response.statusCode() == 422) throw new AppException(ErrorCode.INVALID_REQUEST);
            if (response.statusCode() >= 200 && response.statusCode() < 300) return json.readValue(response.body(), type);
        } catch (AppException failure) { throw failure; }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        catch (Exception unavailable) { /* Do not expose database, provider or service credentials. */ }
        throw new AppException(ErrorCode.KNOWLEDGE_UNAVAILABLE);
    }

    public Status status() {
        try {
            var response = client.send(request("/health/status", Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                var data = json.readTree(response.body());
                if (hasModel(data)) {
                    return new Status(true, data.path("provider").asText(), data.path("model").asText(),
                            text(data, "embedding_model"), bool(data, "embedding_loaded"), number(data, "context_window"),
                            bool(data, "hybrid_memory_enabled"), number(data, "recent_turns"));
                }
            }
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        catch (Exception unavailable) { /* Return status without leaking upstream errors or credentials. */ }
        return new Status(false, null, null, null, null, null, null, null);
    }

    public TestResult test(String prompt) {
        try {
            var body = json.writeValueAsString(Map.of("prompt", prompt.strip()));
            var request = request("/admin/test", Duration.ofSeconds(130)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429) throw new AppException(ErrorCode.ADMIN_AI_BUSY);
            if (response.statusCode() == 200) {
                var data = json.readTree(response.body());
                if (hasModel(data) && data.path("response").isTextual() && !data.path("response").asText().isBlank()
                        && data.path("duration_ms").canConvertToLong() && data.path("duration_ms").asLong() >= 0) {
                    return new TestResult(data.path("provider").asText(), data.path("model").asText(),
                            data.path("response").asText(), data.path("duration_ms").asLong());
                }
            }
        } catch (AppException failure) { throw failure; }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        catch (Exception unavailable) { /* Use a safe error message for the console. */ }
        throw new AppException(ErrorCode.ADMIN_AI_UNAVAILABLE);
    }

    private HttpRequest.Builder request(String path, Duration timeout) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout).header("X-Internal-API-Key", apiKey);
    }
    private boolean hasModel(JsonNode data) {
        return data != null && data.path("model").isTextual() && !data.path("model").asText().isBlank()
                && ("local".equals(data.path("provider").asText()) || "cloud".equals(data.path("provider").asText()));
    }
    private String text(JsonNode data, String field) { return data.path(field).isTextual() ? data.path(field).asText() : null; }
    private Boolean bool(JsonNode data, String field) { return data.path(field).isBoolean() ? data.path(field).asBoolean() : null; }
    private Integer number(JsonNode data, String field) { return data.path(field).canConvertToInt() ? data.path(field).asInt() : null; }
}
