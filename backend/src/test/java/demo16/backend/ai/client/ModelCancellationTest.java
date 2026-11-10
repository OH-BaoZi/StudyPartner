package demo16.backend.ai.client;

import demo16.backend.common.StreamCancelledException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class ModelCancellationTest {
    @Test void cancelsInFlightDecisionSubscriptionWithoutAnotherGeneration() {
        AtomicBoolean subscribed = new AtomicBoolean(), cancelled = new AtomicBoolean();
        WebClient web = WebClient.builder().exchangeFunction(request -> Mono.<org.springframework.web.reactive.function.client.ClientResponse>never()
                .doOnSubscribe(s -> subscribed.set(true)).doOnCancel(() -> cancelled.set(true))).build();
        DeepSeekAiModelClient client = new DeepSeekAiModelClient(web);
        ReflectionTestUtils.setField(client, "timeoutSeconds", 30L);
        long start = System.nanoTime();
        try (var scope = AiCancellation.with(() -> { if (subscribed.get()) throw new StreamCancelledException(); })) {
            assertThrows(StreamCancelledException.class, () -> client.chat(List.of(), null, "none"));
        }
        assertTrue(cancelled.get(), "用户停止必须取消正在等待的模型订阅");
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2000, "不应等模型超时才取消");
        assertDoesNotThrow(AiCancellation::check, "线程复用前必须清理取消上下文");
    }
}
