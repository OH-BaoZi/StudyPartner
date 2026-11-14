package demo16.backend.ai.client;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.service.AI.BusinessAiService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReadingModelTimeoutTest {
    @Test void readingCanWaitBeyondTheOrdinaryTimeoutAndCancelAtItsOwnLimit() {
        AtomicBoolean cancelled = new AtomicBoolean();
        WebClient web = WebClient.builder().baseUrl("http://model.invalid")
                .exchangeFunction(request -> Mono.<ClientResponse>never().doOnCancel(() -> cancelled.set(true))).build();
        DeepSeekAiModelClient client = new DeepSeekAiModelClient(web);
        ReflectionTestUtils.setField(client, "timeoutSeconds", 60L);
        assertFalse(client.chat(List.of(), null, null, Duration.ofMillis(30)).success());
        assertTrue(cancelled.get(), "等待到期应取消上游请求");
    }

    @Test void aScopedLongerWaitDoesNotChangeTheDefaultForOtherCalls() {
        WebClient web = WebClient.builder().baseUrl("http://model.invalid")
                .exchangeFunction(request -> Mono.delay(Duration.ofMillis(1100)).map(ignored ->
                        ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                                .body(JSON.toJSONString(Map.of("choices", List.of(Map.of("finish_reason", "stop",
                                        "message", Map.of("role", "assistant", "content", "{}")))))).build())).build();
        DeepSeekAiModelClient client = new DeepSeekAiModelClient(web);
        ReflectionTestUtils.setField(client, "timeoutSeconds", 1L);
        assertTrue(client.chat(List.of(), null, null, Duration.ofSeconds(3)).success());
        assertFalse(client.chat(List.of(), null, null).success());
        assertEquals(1L, ReflectionTestUtils.getField(client, "timeoutSeconds"));
    }

    @Test void businessFacadeRetainsStudentContextAndForwardsTheReadingTimeout() {
        AiModelClient client = mock(AiModelClient.class);
        PromptContextService context = mock(PromptContextService.class);
        when(context.buildSummary("s1")).thenReturn("阅读能力待加强");
        when(client.chat(anyList(), isNull(), isNull(), eq(Duration.ofSeconds(120))))
                .thenReturn(new AiModelClient.AiModelResponse(true, "stop", "{}", Map.of(), List.of(), false, null));
        var result = new BusinessAiService(client, context).chat("s1", "reading_generation", "出题教师", "生成全文", Duration.ofSeconds(120));
        assertEquals(true, result.get("success"));
        verify(client).chat(argThat(messages -> messages.get(0).get("content").toString().contains("阅读能力待加强")),
                isNull(), isNull(), eq(Duration.ofSeconds(120)));
        verify(client, never()).chatText(anyString(), anyString());
    }
}
