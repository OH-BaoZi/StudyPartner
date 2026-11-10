package demo16.backend.ai.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class VisionModelClientTest {
    private final AtomicReference<JSONObject> sent = new AtomicReference<>();
    private final AtomicInteger calls = new AtomicInteger();

    private VisionModelClient client(String content, String finishReason, HttpStatus status) {
        String response = JSON.toJSONString(Map.of("model", "deepseek-flash", "choices", List.of(
                Map.of("finish_reason", finishReason, "message", Map.of("content", content,
                        "reasoning_content", "private-reasoning")))));
        WebClient web = WebClient.builder().baseUrl("https://api.deepseek.com")
                .exchangeFunction(request -> {
                    calls.incrementAndGet();
                    assertEquals("/chat/completions", request.url().getPath());
                    var written = new MockClientHttpRequest(request.method(), request.url());
                    return request.writeTo(written, ExchangeStrategies.withDefaults())
                            .then(reactor.core.publisher.Mono.defer(written::getBodyAsString)).map(body -> {
                                sent.set(JSON.parseObject(body));
                                return ClientResponse.create(status).header("Content-Type", "application/json")
                                        .body(response).build();
                            });
                }).build();
        VisionModelClient client = new VisionModelClient(web);
        ReflectionTestUtils.setField(client, "provider", "deepseek");
        ReflectionTestUtils.setField(client, "model", "deepseek-flash");
        ReflectionTestUtils.setField(client, "timeoutSeconds", 5L);
        return client;
    }

    @Test void sendsRealImageContentBlocksAndJsonModeWithoutInventingUnknownFields() {
        var client = client("{\"stem\":\"If I ___ you\",\"options\":[\"A. am\",\"B. were\"],"
                + "\"correctAnswer\":null,\"knowledgePoint\":null,\"difficulty\":null}", "stop", HttpStatus.OK);
        JSONObject result = client.recognizeQuestion("cGljdHVyZQ==", "image/png");
        JSONObject request = sent.get();
        assertEquals("deepseek-flash", request.getString("model"));
        assertEquals("disabled", request.getJSONObject("thinking").getString("type"));
        assertEquals("json_object", request.getJSONObject("response_format").getString("type"));
        JSONObject user = request.getJSONArray("messages").getJSONObject(0);
        assertEquals("user", user.getString("role"));
        JSONObject image = user.getJSONArray("content").getJSONObject(0);
        assertEquals("image_url", image.getString("type"));
        assertEquals("data:image/png;base64,cGljdHVyZQ==", image.getJSONObject("image_url").getString("url"));
        assertEquals("If I ___ you", result.getString("stem"));
        for (String field : List.of("correctAnswer", "knowledgePoint", "difficulty", "analysis")) {
            assertNull(result.get(field));
        }
        assertEquals("UNVERIFIED_DRAFT", result.getString("answerAuthority"));
        assertFalse(result.toJSONString().contains("private-reasoning"));
    }

    @Test void plainOcrUsesSameClientButReturnsOnlyVisibleText() {
        var client = client("English text [无法辨认]", "stop", HttpStatus.OK);
        assertEquals("English text [无法辨认]", client.extractText("cGljdHVyZQ==", "image/jpeg"));
        assertFalse(sent.get().containsKey("response_format"));
        assertEquals("disabled", sent.get().getJSONObject("thinking").getString("type"));
    }

    @Test void onlyExplicitNoQuestionResponseCountsAsRecognitionRejection() {
        for (String content : List.of("not JSON", "{}", "{\"stem\":5}", " ")) {
            var client = client(content, "stop", HttpStatus.OK);
            var error = assertThrows(IllegalStateException.class,
                    () -> client.recognizeQuestion("cGljdHVyZQ==", "image/png"));
            assertNotEquals("未能从图片中识别出题目，请拍得更清晰一些", error.getMessage());
        }
        var client = client("{\"stem\":null}", "stop", HttpStatus.OK);
        assertEquals("未能从图片中识别出题目，请拍得更清晰一些",
                assertThrows(IllegalStateException.class,
                        () -> client.recognizeQuestion("cGljdHVyZQ==", "image/png")).getMessage());
    }

    @Test void truncatedResultsAreNotAcceptedAsCompleteDrafts() {
        var client = client("{\"stem\":\"partial question\"}", "length", HttpStatus.OK);
        assertThrows(IllegalStateException.class, () -> client.recognizeQuestion("cGljdHVyZQ==", "image/png"));
    }

    @Test void rateLimitsPropagateWithoutSilentProviderFallbackOrExtraRequests() {
        var client = client("limited", "stop", HttpStatus.TOO_MANY_REQUESTS);
        var error = assertThrows(WebClientResponseException.class,
                () -> client.recognizeQuestion("cGljdHVyZQ==", "image/png"));
        assertEquals(429, error.getStatusCode().value());
        assertEquals(1, calls.get());
    }

    @Test void explicitZhipuConfigurationRetainsCompatibleRequestAndThinkingSwitch() {
        var client = client("{\"stem\":\"question\"}", "stop", HttpStatus.OK);
        ReflectionTestUtils.setField(client, "provider", "zhipu");
        ReflectionTestUtils.setField(client, "model", "glm-4.6v-flash");
        ReflectionTestUtils.setField(client, "thinkingEnabled", true);
        assertEquals("question", client.recognizeQuestion("cGljdHVyZQ==", "image/png").getString("stem"));
        assertEquals("glm-4.6v-flash", sent.get().getString("model"));
        assertFalse(sent.get().containsKey("response_format"));
        assertEquals("enabled", sent.get().getJSONObject("thinking").getString("type"));
    }

    @Test void stalledUpstreamTimesOutAndCancelsSubscription() {
        var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        WebClient web = WebClient.builder().baseUrl("https://api.deepseek.com")
                .exchangeFunction(request -> reactor.core.publisher.Mono.<ClientResponse>never()
                        .doOnCancel(() -> cancelled.set(true))).build();
        var client = new VisionModelClient(web);
        ReflectionTestUtils.setField(client, "timeoutSeconds", 1L);
        assertThrows(RuntimeException.class, () -> client.extractText("cGljdHVyZQ==", "image/png"));
        assertTrue(cancelled.get(), "超时应取消上游，避免继续等待或自动重试");
    }
}
