package demo16.backend.ai;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.usage.AiUsageAudit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AiUsageAuditTest {
    private WebClient client(String body, HttpStatus status) {
        return WebClient.builder().filter(AiUsageAudit.filter("test", "model-a"))
                .exchangeFunction(request -> Mono.just(ClientResponse.create(status)
                        .header("Content-Type", "application/json").body(body).build())).build();
    }

    @Test void retainsRealUsageAndResponseWithoutSavingContentOrSecrets() {
        String body = "{\"model\":\"returned-model\",\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":5,"
                + "\"total_tokens\":17,\"prompt_cache_hit_tokens\":8,\"prompt_cache_miss_tokens\":4,"
                + "\"completion_tokens_details\":{\"reasoning_tokens\":2},\"unknown\":\"secret\"},\"content\":\"private-answer\"}";
        try (var audit = AiUsageAudit.open()) {
            assertEquals(body, client(body, HttpStatus.OK).post().uri("http://test/")
                    .header("Authorization", "Bearer private-key").bodyValue("private-input")
                    .retrieve().bodyToMono(String.class).block());
            var row = audit.snapshot().get(0);
            assertEquals("returned-model", row.get("responseModel"));
            assertEquals(17L, ((Map<?, ?>) row.get("usage")).get("total_tokens"));
            assertEquals(2L, ((Map<?, ?>) row.get("usage")).get("reasoning_tokens"));
            String stored = JSON.toJSONString(audit.snapshot());
            for (String secret : new String[]{"private-key", "private-input", "private-answer", "secret", "http://"}) {
                assertFalse(stored.contains(secret));
            }
        }
    }

    @Test void missingMalformedAndNegativeUsageNeverBecomeZero() {
        for (String body : new String[]{"{}", "not-json", "{\"usage\":{\"prompt_tokens\":-2,\"total_tokens\":1.5}}"}) {
            try (var audit = AiUsageAudit.open()) {
                assertEquals(body, client(body, HttpStatus.OK).get().uri("http://test/")
                        .retrieve().bodyToMono(String.class).block());
                assertNull(audit.snapshot().get(0).get("usage"));
                assertEquals("MISSING", audit.snapshot().get(0).get("usageState"));
            }
        }
    }

    @Test void retriesIncludeFailedAttemptAndPreserveErrorBody() {
        AtomicInteger count = new AtomicInteger();
        var client = WebClient.builder().filter(AiUsageAudit.filter("test", "model-a"))
                .exchangeFunction(request -> Mono.just(count.getAndIncrement() == 0
                        ? ClientResponse.create(HttpStatus.TOO_MANY_REQUESTS).body("capacity-full").build()
                        : ClientResponse.create(HttpStatus.OK).body("{\"usage\":{\"total_tokens\":9}}").build())).build();
        try (var audit = AiUsageAudit.open()) {
            assertNotNull(client.get().uri("http://test/").retrieve().bodyToMono(String.class).retry(1).block());
            assertEquals(2, audit.snapshot().size());
            assertEquals(429, audit.snapshot().get(0).get("httpStatus"));
            assertEquals("HTTP_ERROR", audit.snapshot().get(0).get("status"));
            assertNull(audit.snapshot().get(0).get("usage"));
            assertEquals("HTTP_OK", audit.snapshot().get(1).get("status"));
        }
    }

    @Test void ollamaReportsOnlyInputCountWithoutInventingOutput() {
        try (var audit = AiUsageAudit.open()) {
            client("{\"prompt_eval_count\":8,\"embeddings\":[[0.1]]}", HttpStatus.OK)
                    .get().uri("http://test/").retrieve().bodyToMono(String.class).block();
            assertEquals(Map.of("prompt_tokens", 8L), audit.snapshot().get(0).get("usage"));
            assertEquals("ollama_prompt_eval_count", audit.snapshot().get(0).get("usageSource"));
        }
    }

    @Test void scopeIsNestedAndIsolatedFromOtherThreads() {
        var client = client("{}", HttpStatus.OK);
        try (var outer = AiUsageAudit.open()) {
            try (var inner = AiUsageAudit.open()) {
                client.get().uri("http://test/").retrieve().bodyToMono(String.class).block();
                assertEquals(1, inner.snapshot().size());
            }
            CompletableFuture.runAsync(() -> client.get().uri("http://test/")
                    .retrieve().bodyToMono(String.class).block()).join();
            assertTrue(outer.snapshot().isEmpty());
            client.get().uri("http://test/").retrieve().bodyToMono(String.class).block();
            assertEquals(1, outer.snapshot().size());
        }
    }

    @Test void streamingPassesThroughAndCancellationIsCounted() {
        var stream = WebClient.builder().filter(AiUsageAudit.filter("test", "model-a"))
                .exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header("Content-Type", MediaType.TEXT_EVENT_STREAM_VALUE).body("data: hello\n\n").build())).build();
        try (var audit = AiUsageAudit.open()) {
            assertEquals("data: hello\n\n", stream.get().uri("http://test/")
                    .retrieve().bodyToMono(String.class).block());
            assertEquals("STREAM_UNMETERED", audit.snapshot().get(0).get("status"));
            assertNull(audit.snapshot().get(0).get("usage"));
        }
        var pending = WebClient.builder().filter(AiUsageAudit.filter("test", "model-a"))
                .exchangeFunction(request -> Mono.never()).build();
        try (var audit = AiUsageAudit.open()) {
            assertThrows(RuntimeException.class, () -> pending.get().uri("http://test/")
                    .retrieve().bodyToMono(String.class).block(Duration.ofMillis(40)));
            assertEquals(1, audit.snapshot().size());
            assertEquals("CANCELLED", audit.snapshot().get(0).get("status"));
        }
    }
}
