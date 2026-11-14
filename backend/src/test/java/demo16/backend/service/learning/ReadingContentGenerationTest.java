package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import demo16.backend.common.StreamCancelledException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReadingContentGenerationTest {
    private static final String SOURCE = "The campus library opens at nine every morning.\nStudents can borrow books for two weeks.";
    private final AIService ai = mock(AIService.class);
    private final ObjectiveContentService service = new ObjectiveContentService(ai);

    private JSONObject candidate() {
        return JSON.parseObject(JSON.toJSONString(Map.of(
                "mode", "COMPREHENSION", "passage", SOURCE,
                "questions", List.of(Map.of("stem", "When does the library open?",
                        "options", List.of("A. At nine.", "B. At ten.", "C. At eleven.", "D. At noon."),
                        "answer", "A", "explanation", "原文说明图书馆每天九点开门。",
                        "knowledgePoint", "细节理解", "difficulty", 2,
                        "evidenceQuote", "The campus library opens at nine every morning.")))));
    }

    private Map<String, Object> response(JSONObject content) {
        return Map.of("success", true, "content", content.toJSONString());
    }

    private Map<String, Object> review(boolean approved) {
        return Map.of("success", true, "content", JSON.toJSONString(Map.of(
                "approved", approved, "questionCount", 1, "reason", approved ? "符合原文" : "答案缺少支持")));
    }

    @Test
    void suppliedPassageIsRetainedExactlyAndTheReviewerSeesTheServerOriginal() {
        JSONObject generated = candidate();
        generated.put("passage", "An unnecessary model rewrite of the article.");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(generated), review(true));

        JSONObject result = service.generate("READING", "阅读理解", null, SOURCE);

        assertEquals(SOURCE, result.getString("passage"));
        assertTrue(result.getBooleanValue("reviewed"));
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(ai, times(2)).callChatAPI(prompts.capture(), any(Duration.class));
        assertTrue(prompts.getAllValues().get(1).contains("原文：" + SOURCE));
        assertTrue(prompts.getAllValues().get(1).contains(JSON.toJSONString(SOURCE)));
        assertFalse(prompts.getAllValues().get(1).contains("unnecessary model rewrite"));
    }

    @Test
    void suppliedPassageDoesNotNeedToBeRepeatedByTheModel() {
        JSONObject generated = candidate();
        generated.remove("passage");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(generated), review(true));

        assertEquals(SOURCE, service.generate("READING", "阅读理解", null, SOURCE).getString("passage"));
        verify(ai, times(2)).callChatAPI(anyString(), any(Duration.class));
    }

    @Test
    void evidenceFromTheModelRewriteCannotPassAsEvidenceFromTheOriginal() {
        JSONObject generated = candidate();
        generated.put("passage", "The campus library opens at ten every morning.");
        generated.getJSONArray("questions").getJSONObject(0)
                .put("evidenceQuote", "The campus library opens at ten every morning.");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(generated));

        assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, SOURCE));
        verify(ai, times(2)).callChatAPI(anyString(), any(Duration.class));
    }

    @Test
    void compatibleQuestionAndAnalysisFieldsStillRequireIndependentReview() {
        JSONObject generated = candidate();
        JSONObject question = generated.getJSONArray("questions").getJSONObject(0);
        question.put("question", question.remove("stem"));
        question.put("analysis", question.remove("explanation"));
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(generated), review(true));

        JSONObject result = service.generate("READING", "阅读理解", null, SOURCE);

        assertEquals("When does the library open?", result.getJSONArray("questions").getJSONObject(0).getString("stem"));
        assertEquals("原文说明图书馆每天九点开门。", result.getJSONArray("questions").getJSONObject(0).getString("explanation"));
        verify(ai, times(2)).callChatAPI(anyString(), any(Duration.class));
    }

    @Test
    void missingExplanationTriggersASpecificRetryWithoutInventingAnExplanation() {
        JSONObject malformed = candidate();
        malformed.getJSONArray("questions").getJSONObject(0).remove("explanation");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(malformed), response(candidate()), review(true));

        assertTrue(service.generate("READING", "阅读理解", null, SOURCE).getBooleanValue("reviewed"));
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(ai, times(3)).callChatAPI(prompts.capture(), any(Duration.class));
        assertTrue(prompts.getAllValues().get(1).contains("第1题：explanation解析不能为空"));
    }

    @Test
    void independentRejectionNeverReturnsAnUnverifiedExercise() {
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(candidate()), review(false), response(candidate()), review(false));

        assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, SOURCE));
        verify(ai, times(4)).callChatAPI(anyString(), any(Duration.class));
    }

    @Test
    void generatedPassageRemainsRequiredWhenNoSourceIsProvided() {
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(candidate()), review(true));
        assertEquals(SOURCE, service.generate("READING", "阅读理解", null, null).getString("passage"));

        reset(ai);
        JSONObject missing = candidate();
        missing.remove("passage");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(missing));
        assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, null));
    }

    @Test
    void duplicateOptionsAndAnswersOutsideTheOptionsRemainInvalid() {
        JSONObject duplicate = candidate();
        duplicate.getJSONArray("questions").getJSONObject(0).put("options",
                List.of("A. At nine.", "B. At nine.", "C. At eleven.", "D. At noon."));
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(duplicate));
        assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, SOURCE));

        reset(ai);
        JSONObject invalid = candidate();
        invalid.getJSONArray("questions").getJSONObject(0).put("answer", "E");
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(invalid));
        assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, SOURCE));
    }

    @Test
    void newReadingGetsAUniqueCreationRequestAndA120SecondModelWait() {
        when(ai.callChatAPI(anyString(), any(Duration.class)))
                .thenReturn(response(candidate()), review(true), response(candidate()), review(true));
        service.generate("READING", "科技阅读", null, null);
        service.generate("READING", "科技阅读", null, null);
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> timeouts = ArgumentCaptor.forClass(Duration.class);
        verify(ai, times(4)).callChatAPI(prompts.capture(), timeouts.capture());
        assertNotEquals(prompts.getAllValues().get(0), prompts.getAllValues().get(2));
        assertTrue(prompts.getAllValues().get(0).contains("请重新创作与任务主题一致"));
        for (Duration timeout : timeouts.getAllValues()) assertEquals(Duration.ofSeconds(120), timeout);
        verify(ai, never()).callChatAPI(anyString());
    }

    @Test
    void generationAndReviewShareTheRemainingBudget() {
        ReflectionTestUtils.setField(service, "readingGenerationBudgetSeconds", 1L);
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenReturn(response(candidate()), review(true));
        service.generate("READING", "阅读理解", null, null);
        ArgumentCaptor<Duration> timeouts = ArgumentCaptor.forClass(Duration.class);
        verify(ai, times(2)).callChatAPI(anyString(), timeouts.capture());
        assertTrue(timeouts.getAllValues().get(0).compareTo(Duration.ofSeconds(1)) <= 0);
        assertTrue(timeouts.getAllValues().get(1).compareTo(timeouts.getAllValues().get(0)) < 0);
    }

    @Test
    void anExhaustedBudgetDoesNotStartAnotherModelRequestOrReturnOldMaterial() {
        ReflectionTestUtils.setField(service, "readingGenerationBudgetSeconds", 0L);
        assertTrue(assertThrows(PracticeGenerationException.class,
                () -> service.generate("READING", "阅读理解", null, null)).getMessage().contains("超时"));
        verifyNoInteractions(ai);
    }

    @Test
    void cancellationDoesNotRetryGenerationOrIssueAnUnreviewedPassage() {
        when(ai.callChatAPI(anyString(), any(Duration.class))).thenThrow(new StreamCancelledException());
        assertThrows(StreamCancelledException.class, () -> service.generate("READING", "阅读理解", null, null));
        verify(ai).callChatAPI(anyString(), any(Duration.class));
    }
}
