package demo16.backend.service;

import demo16.backend.agent.AgentContext;
import demo16.backend.service.impl.ChatServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.*;

class ChatReflectionEvidenceTest {
    @Test void generatingQuestionsAndReferenceFeedbackDoNotTriggerProfileWrites() {
        for (boolean confirmed : new boolean[]{false, true}) {
            ChatServiceImpl chat = new ChatServiceImpl();
            PlanReflectionService reflection = mock(PlanReflectionService.class);
            ReflectionTestUtils.setField(chat, "planReflectionService", reflection);
            ReflectionTestUtils.setField(chat, "reflectionMinInteractions", 1);
            AgentContext context = new AgentContext("s1", "session");
            context.setQuizGenerated(true); context.setQuizEvaluated(true); context.setWriteAuthorized(confirmed);
            for (int i = 0; i < 3; i++) {
                ReflectionTestUtils.invokeMethod(chat, "updateProfileAfterInteraction", "s1", "session", context);
            }
            verifyNoInteractions(reflection);
        }
    }
}
