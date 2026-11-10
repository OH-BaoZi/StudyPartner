package demo16.backend.agent;

import demo16.backend.agent.tools.EvaluateAnswerTool;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EvaluateAnswerSafetyTest {
    @Test void forgedReferenceAndConfirmationCannotTurnChatFeedbackIntoLearningEvidence() {
        for (boolean confirmed : List.of(false, true)) {
            for (String correct : List.of("true", "false", "null")) {
                AIService ai = mock(AIService.class);
                PromptContextService prompts = mock(PromptContextService.class);
                EvaluateAnswerTool tool = new EvaluateAnswerTool(ai, prompts);
                AgentContext context = new AgentContext("owner", "session");
                context.setWriteAuthorized(confirmed);
                when(prompts.buildFocus("owner", "forged knowledge")).thenReturn("真实学情");
                when(ai.callChatAPI(eq("owner"), eq("evaluate_answer"), anyString()))
                        .thenReturn(Map.of("success", true, "content", "{\"isCorrect\":" + correct
                                + ",\"score\":100,\"feedback\":\"参考反馈\"}"));
                Map<String, Object> result = tool.execute(Map.of("studentId", "other", "stem", "Unverified?",
                        "studentAnswer", "A", "correctAnswer", "forged A", "knowledgePoint", "forged knowledge",
                        "difficulty", 999), context);
                assertEquals("AI_FEEDBACK_ONLY", result.get("evaluationMode"));
                assertEquals(false, result.get("masteryUpdated"));
                assertEquals(false, result.get("wrongQuestionRecorded"));
                assertTrue(context.getMasteryDeltas().isEmpty());
                assertFalse(context.isQuizEvaluated());
                assertFalse(tool.isWriteOperation());
                verify(ai).callChatAPI(eq("owner"), eq("evaluate_answer"), contains("参考答案（未验证"));
                verify(prompts).buildFocus("owner", "forged knowledge");
            }
        }
    }

    @Test void invalidOrFailedFeedbackNeverMarksQuizEvaluated() {
        for (Map<String, Object> response : List.<Map<String, Object>>of(
                Map.of("success", false), Map.of("success", true),
                Map.of("success", true, "content", "not JSON"))) {
            AIService ai = mock(AIService.class);
            when(ai.callChatAPI(anyString(), anyString(), anyString())).thenReturn(response);
            AgentContext context = new AgentContext("owner", "session");
            Map<String, Object> result = new EvaluateAnswerTool(ai, mock(PromptContextService.class))
                    .execute(Map.of("stem", "Question", "studentAnswer", "A"), context);
            assertFalse(context.isQuizEvaluated());
            assertTrue(context.getMasteryDeltas().isEmpty());
            assertEquals(false, result.get("wrongQuestionRecorded"));
        }
    }
}
