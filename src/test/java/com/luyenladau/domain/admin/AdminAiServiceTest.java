package com.luyenladau.domain.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.admin.service.AdminAiService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AdminAiServiceTest {
    private HttpServer server;
    private AdminAiService service;
    private int upstreamStatus;
    private String upstreamBody;
    private final AtomicReference<String> path = new AtomicReference<>(), body = new AtomicReference<>(), key = new AtomicReference<>();

    @BeforeEach void start() throws Exception {
        upstreamStatus = 200;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().toString());
            key.set(exchange.getRequestHeaders().getFirst("X-Internal-API-Key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = upstreamBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(upstreamStatus, response.length);
            exchange.getResponseBody().write(response); exchange.close();
        });
        server.start();
        service = new AdminAiService(new ObjectMapper(), "http://127.0.0.1:" + server.getAddress().getPort(), "test-internal-key");
    }
    @AfterEach void stop() { server.stop(0); }

    @Test void readsWhitelistedStatusAndAuthenticatesWithInternalKey() {
        upstreamBody = """
                {"provider":"cloud","model":"fixture","embedding_loaded":true,"embedding_model":"multilingual",
                "context_window":32768,"hybrid_memory_enabled":true,"recent_turns":4,"secret":"must-not-leak"}
                """;
        var status = service.status();
        assertTrue(status.reachable()); assertEquals(32768, status.contextWindow());
        assertEquals("multilingual", status.embeddingModel()); assertEquals(4, status.recentTurns());
        assertEquals("/health/status", path.get()); assertEquals("test-internal-key", key.get());
        assertFalse(status.toString().contains("must-not-leak"));
    }
    @ParameterizedTest @ValueSource(strings={"{}", "not json", "{\"provider\":\"invalid\",\"model\":\"x\"}"})
    void malformedStatusIsUnavailable(String response) {
        upstreamBody = response; assertFalse(service.status().reachable());
    }
    @Test void testReturnsRealResponseAndSendsTrimmedPrompt() throws Exception {
        upstreamBody = "{\"provider\":\"local\",\"model\":\"fixture\",\"response\":\"Real answer\",\"duration_ms\":42}";
        var result = service.test(" Explain indexes ");
        assertEquals("Real answer", result.response()); assertEquals(42, result.durationMs());
        assertEquals("Explain indexes", new ObjectMapper().readTree(body.get()).path("prompt").asText());
        assertEquals("/admin/test", path.get());
    }
    @Test void failedInferenceNeverLeaksUpstreamErrors() {
        upstreamStatus = 503; upstreamBody = "provider password=secret";
        assertEquals(ErrorCode.ADMIN_AI_UNAVAILABLE, assertThrows(AppException.class, () -> service.test("test")).getErrorCode());
    }
    @Test void knowledgeUsesAiDatabaseAndForwardsVersions() throws Exception {
        upstreamBody = "{\"id\":9,\"content\":\"Changed\",\"metadata\":{\"custom\":true},\"version\":\"" + "b".repeat(64) + "\"}";
        var result = service.updateDocument(9, "Changed", Map.of("custom", true), "a".repeat(64));
        assertEquals(9, result.id()); assertEquals(true, result.metadata().get("custom"));
        assertEquals("/admin/knowledge/9", path.get());
        assertEquals("a".repeat(64), new ObjectMapper().readTree(body.get()).path("version").asText());
    }
    @Test void keywordIsEncodedAsAParameterRatherThanAPath() {
        upstreamBody = "{\"content\":[],\"totalElements\":0,\"totalPages\":0,\"currentPage\":0,\"pageSize\":12}";
        service.knowledge(0, 12, "a &x=admin");
        assertEquals("/admin/knowledge?page=0&size=12&keyword=a+%26x%3Dadmin", path.get());
    }
    @Test void conflictIsPreservedForConcurrentEditing() {
        upstreamStatus = 409; upstreamBody = "internal detail";
        assertEquals(ErrorCode.STALE_CONTENT, assertThrows(AppException.class,
                () -> service.deleteDocument(9, "a".repeat(64))).getErrorCode());
    }
    @Test void missingKnowledgeIsNotReportedAsSuccessfulDeletion() {
        upstreamStatus = 404; upstreamBody = "internal detail";
        assertEquals(ErrorCode.KNOWLEDGE_DOCUMENT_NOT_FOUND, assertThrows(AppException.class,
                () -> service.deleteDocument(9, "a".repeat(64))).getErrorCode());
    }
}
