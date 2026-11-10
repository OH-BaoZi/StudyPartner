package demo16.backend.service;

import demo16.backend.common.ContentSafetyService;
import demo16.backend.service.chat.ChatHistoryService;
import demo16.backend.service.impl.ChatServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ChatPartialPersistenceTest {
    @Test
    void cancelledHistoryUsesSameOutputCheckAsFinalResponse() {
        ChatServiceImpl chat = new ChatServiceImpl();
        ChatHistoryService history = mock(ChatHistoryService.class);
        ContentSafetyService safety = new ContentSafetyService();
        ReflectionTestUtils.setField(safety, "safetyEnabled", true);
        ReflectionTestUtils.setField(chat, "chatHistoryService", history);
        ReflectionTestUtils.setField(chat, "contentSafetyService", safety);
        String partial = "api_key=SIMULATED_KEY_123456789";
        chat.savePartialAssistant("s1", "session", partial);
        verify(history).save(eq("s1"), eq("session"), eq("assistant"),
                eq(safety.sanitizeOutput(partial).getReply()), eq("agent"));
        chat.savePartialAssistant("s1", "safe", "虚拟条件句用 were。");
        verify(history).save("s1", "safe", "assistant", "虚拟条件句用 were。", "agent");
    }
}
