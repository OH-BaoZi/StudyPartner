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

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DeepSeekAiModelClientRequestOptionsTest {
    @Test
    void structuredQuestionRequestCanDisableGlobalThinkingAndKeepJsonMode() {
        AtomicReference<JSONObject> sent = new AtomicReference<>();
        String response = JSON.toJSONString(Map.of("choices", List.of(Map.of(
                "finish_reason", "stop", "message", Map.of("content", "{}")))));
        WebClient web = WebClient.builder().baseUrl("https://api.deepseek.com")
                .exchangeFunction(request -> {
                    var written = new MockClientHttpRequest(request.method(), request.url());
                    return request.writeTo(written, ExchangeStrategies.withDefaults())
                            .then(reactor.core.publisher.Mono.defer(written::getBodyAsString)).map(body -> {
                                sent.set(JSON.parseObject(body));
                                return ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                                        .body(response).build();
                            });
                }).build();
        DeepSeekAiModelClient client = new DeepSeekAiModelClient(web);
        ReflectionTestUtils.setField(client, "model", "deepseek-flash");
        ReflectionTestUtils.setField(client, "timeoutSeconds", 5L);
        ReflectionTestUtils.setField(client, "thinkingEnabled", true);

        AiModelClient.AiModelResponse result = client.chat(
                List.of(Map.of("role", "user", "content", "生成题目")), null, "none",
                Duration.ofSeconds(3), 0.2, true, false);

        assertTrue(result.success());
        assertEquals("disabled", sent.get().getJSONObject("thinking").getString("type"));
        assertEquals("json_object", sent.get().getJSONObject("response_format").getString("type"));
    }
}
