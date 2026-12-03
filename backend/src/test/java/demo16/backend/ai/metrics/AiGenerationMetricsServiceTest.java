package demo16.backend.ai.metrics;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AiGenerationMetricsServiceTest {
    @Test
    void aggregatesDeterministicLatencyFailureAndRetrySamples() {
        AiGenerationMetricsService metrics = new AiGenerationMetricsService();

        try (var request = metrics.start("practice.grammar_request")) {
            request.recordPhase("profile_cache_read", 20);
            request.recordModelCall("model_generate", 100);
            request.recordModelCall("model_review", 200);
            request.success();
        }

        try (var request = metrics.start("practice.grammar_request")) {
            request.recordPhase("profile_cache_read", 40);
            request.recordModelCall("model_generate", 300);
            request.recordModelCall("model_review", 100);
            request.markDegraded();
            request.success();
        }

        try (var request = metrics.start("practice.grammar_request")) {
            request.recordPhase("profile_cache_read", 30);
            request.recordModelCall("model_generate", 50);
            request.failure(new IllegalStateException("fixture failure"));
        }

        Map<String, Object> operation = operation(metrics.snapshot());
        assertEquals(3L, operation.get("requestCount"));
        assertEquals(2L, operation.get("successCount"));
        assertEquals(1L, operation.get("failureCount"));
        assertEquals(66.67, operation.get("successRate"));
        assertEquals(33.33, operation.get("failureRate"));
        assertEquals(1L, operation.get("degradedCount"));
        assertEquals(1.67, operation.get("averageModelCalls"));
        assertNotNull(operation.get("averageLatencyMs"));

        Map<String, Object> phases = map(operation, "phases");
        assertEquals(3L, map(phases, "profile_cache_read").get("count"));
        assertEquals(30.0, map(phases, "profile_cache_read").get("averageMs"));
        assertEquals(3L, map(phases, "model_generate").get("count"));
        assertEquals(150.0, map(phases, "model_generate").get("averageMs"));
        assertEquals(2L, map(phases, "model_review").get("count"));
        assertEquals(150.0, map(phases, "model_review").get("averageMs"));
        assertEquals(1L, map(operation, "failureTypes").get("IllegalStateException"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> operation(Map<String, Object> snapshot) {
        return (Map<String, Object>) ((Map<String, Object>) snapshot.get("operations"))
                .get("practice.grammar_request");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> parent, String key) {
        return (Map<String, Object>) parent.get(key);
    }
}
