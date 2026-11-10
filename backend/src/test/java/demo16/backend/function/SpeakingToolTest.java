package demo16.backend.function;

import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SpeakingToolTest {
    private final AIService ai = mock(AIService.class);
    private final SpeakingTool tool = new SpeakingTool();
    private static final String VALID = "{\"pronunciation\":99,\"fluency\":78,\"grammar\":80,"
            + "\"vocabulary\":75,\"overallScore\":78,\"suggestion\":\"用具体例子展开观点\"}";

    @BeforeEach void setup() { ReflectionTestUtils.setField(tool, "aiService", ai); }

    @Test void ignoresModelPronunciationAndPreservesOnlyValidatedTextScores() {
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success", true, "content", VALID));
        Map<String, Object> result = tool.evaluateTranscript("I enjoy reading.", "Hobbies", null);
        assertNull(result.get("pronunciation"));
        assertEquals("TRANSCRIPT_ONLY", result.get("assessmentScope"));
        assertEquals(78, result.get("overallScore"));
        verify(ai).callChatAPI(argThat(prompt -> prompt.contains("无法评价发音")));
    }

    @Test void missingInvalidAndUnavailableScoresNeverBecomeInventedGrades() {
        for (String content : List.of("{}", VALID.replace("\"overallScore\":78", "\"overallScore\":null"),
                VALID.replace("\"grammar\":80", "\"grammar\":180"),
                VALID.replace("\"fluency\":78", "\"fluency\":78.5"), "not json")) {
            when(ai.callChatAPI(anyString())).thenReturn(Map.of("success", true, "content", content));
            assertUnavailable(tool.evaluateTranscript("I enjoy reading.", "Hobbies", 1));
        }
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success", false));
        assertUnavailable(tool.evaluateTranscript("I enjoy reading.", null, 999));
        when(ai.callChatAPI(anyString())).thenThrow(new IllegalStateException("offline"));
        assertUnavailable(tool.evaluateTranscript("I enjoy reading.", null, null));
    }

    @Test void emptyTranscriptDoesNotCallModel() {
        assertThrows(IllegalArgumentException.class, () -> tool.evaluateTranscript("  ", null, null));
        verifyNoInteractions(ai);
    }

    @Test void taskEvaluationUsesTextScoreAndKeepsUnavailableTaskRetryable() {
        PlanTask task = new PlanTask(); task.setId(7L); task.setTaskTitle("英语表达");
        SubmitTaskDTO dto = new SubmitTaskDTO(); dto.setAnswers(List.of(Map.of("transcript", "I enjoy reading.")));
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success", true, "content", VALID));
        Map<String, Object> result = tool.evaluate(task, dto);
        assertEquals(78, result.get("score"));
        assertEquals("用具体例子展开观点", result.get("aiFeedback"));
        assertNull(result.get("correctCount"));
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success", false));
        assertThrows(IllegalStateException.class, () -> tool.evaluate(task, dto));
    }

    private void assertUnavailable(Map<String, Object> result) {
        assertEquals(true, result.get("degraded"));
        for (String field : List.of("pronunciation", "fluency", "grammar", "vocabulary", "overallScore"))
            assertNull(result.get(field), field);
    }
}
