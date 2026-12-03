package demo16.backend;

import demo16.backend.service.AI.AIService;
import demo16.backend.service.AI.BusinessAiService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class QuestionGenerationModelOptionsTest {
    @Test
    void allQuestionGenerationAndReviewRoutesUseJsonWithoutThinking() {
        AIService ai = new AIService();
        BusinessAiService businessAi = mock(BusinessAiService.class);
        ReflectionTestUtils.setField(ai, "businessAiService", businessAi);

        String studentId = "student-1";
        String prompt = "Generate and review questions";
        List<String> taskTypes = List.of(
                "grammar_generation",
                "reading_generation",
                "similar_question",
                "similar_question_review",
                "objective_question_generation",
                "generate_questions");

        for (String taskType : taskTypes) {
            ai.callChatAPI(studentId, taskType, prompt);
        }

        ArgumentCaptor<String> routedTaskTypes = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> systemPrompts = ArgumentCaptor.forClass(String.class);
        verify(businessAi, times(taskTypes.size())).chat(eq(studentId), routedTaskTypes.capture(),
                systemPrompts.capture(), eq(prompt), isNull(), eq(true), eq(false));
        assertEquals(taskTypes, routedTaskTypes.getAllValues());
        for (String systemPrompt : systemPrompts.getAllValues()) {
            org.junit.jupiter.api.Assertions.assertTrue(systemPrompt.contains("JSON"));
            org.junit.jupiter.api.Assertions.assertFalse(systemPrompt.contains("分步分析"));
        }
        verifyNoMoreInteractions(businessAi);
    }
}
