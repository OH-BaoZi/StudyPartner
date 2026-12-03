package demo16.backend.controller;

import demo16.backend.ai.context.PromptContextService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.entity.StudentProfile;
import demo16.backend.function.GrammarTool;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.FreePracticeService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class GrammarGenerationIdentityTest {
    @Test
    void generationUsesAuthenticatedStudentInsteadOfRequestBodyIdentity() {
        LearningController controller = new LearningController();
        CurrentUser currentUser = mock(CurrentUser.class);
        StudentProfileService profiles = mock(StudentProfileService.class);
        PromptContextService promptContext = mock(PromptContextService.class);
        AiGenerationMetricsService metrics = new AiGenerationMetricsService();
        GrammarTool grammarTool = mock(GrammarTool.class);
        FreePracticeService freePractices = mock(FreePracticeService.class);
        StudentProfile profile = new StudentProfile();
        List<Map<String, Object>> questions = List.of(Map.of("stem", "Choose the correct form"));
        Map<String, Object> issued = Map.of("practiceId", "issued-by-server");

        ReflectionTestUtils.setField(controller, "currentUser", currentUser);
        ReflectionTestUtils.setField(controller, "studentProfileService", profiles);
        ReflectionTestUtils.setField(controller, "promptContextService", promptContext);
        ReflectionTestUtils.setField(controller, "generationMetrics", metrics);
        ReflectionTestUtils.setField(controller, "grammarTool", grammarTool);
        ReflectionTestUtils.setField(controller, "freePractices", freePractices);

        when(currentUser.requiredStudentId()).thenReturn("trusted-student");
        when(profiles.getForGeneration("trusted-student")).thenReturn(profile);
        when(promptContext.buildGrammarSummary("trusted-student", profile)).thenReturn("trusted context");
        when(grammarTool.generateQuestions("时态", profile, "时态专项", "trusted-student", "trusted context"))
                .thenReturn(questions);
        when(freePractices.issue("trusted-student", "GRAMMAR", questions, Map.of())).thenReturn(issued);

        var result = controller.generateGrammarQuestions(Map.of(
                "studentId", "forged-student", "topic", "时态", "taskName", "时态专项"));

        assertEquals(issued, result.getData());
        verify(profiles).getForGeneration("trusted-student");
        verify(promptContext).buildGrammarSummary("trusted-student", profile);
        verify(grammarTool).generateQuestions("时态", profile, "时态专项", "trusted-student", "trusted context");
        verify(freePractices).issue("trusted-student", "GRAMMAR", questions, Map.of());
        verify(profiles, never()).getForGeneration("forged-student");

        Map<String, Object> operations = (Map<String, Object>) metrics.snapshot().get("operations");
        Map<String, Object> grammarRequest = (Map<String, Object>) operations.get("practice.grammar_request");
        Map<String, Object> phases = (Map<String, Object>) grammarRequest.get("phases");
        assertEquals(1L, grammarRequest.get("requestCount"));
        assertEquals(1L, grammarRequest.get("successCount"));
        assertEquals(0L, grammarRequest.get("failureCount"));
        assertEquals(1L, ((Map<String, Object>) phases.get("profile_cache_read")).get("count"));
        assertEquals(1L, ((Map<String, Object>) phases.get("grammar_context_build")).get("count"));
        assertEquals(1L, ((Map<String, Object>) phases.get("generate_and_review")).get("count"));
        assertEquals(1L, ((Map<String, Object>) phases.get("practice_issue")).get("count"));
    }

    @Test
    void failedGenerationIsCountedOnTheOuterRequestAndStopsBeforeIssuingPractice() {
        LearningController controller = new LearningController();
        CurrentUser currentUser = mock(CurrentUser.class);
        StudentProfileService profiles = mock(StudentProfileService.class);
        PromptContextService promptContext = mock(PromptContextService.class);
        AiGenerationMetricsService metrics = new AiGenerationMetricsService();
        GrammarTool grammarTool = mock(GrammarTool.class);
        FreePracticeService freePractices = mock(FreePracticeService.class);
        StudentProfile profile = new StudentProfile();

        ReflectionTestUtils.setField(controller, "currentUser", currentUser);
        ReflectionTestUtils.setField(controller, "studentProfileService", profiles);
        ReflectionTestUtils.setField(controller, "promptContextService", promptContext);
        ReflectionTestUtils.setField(controller, "generationMetrics", metrics);
        ReflectionTestUtils.setField(controller, "grammarTool", grammarTool);
        ReflectionTestUtils.setField(controller, "freePractices", freePractices);

        when(currentUser.requiredStudentId()).thenReturn("trusted-student");
        when(profiles.getForGeneration("trusted-student")).thenReturn(profile);
        when(promptContext.buildGrammarSummary("trusted-student", profile)).thenReturn("trusted context");
        when(grammarTool.generateQuestions("时态", profile, "时态专项", "trusted-student", "trusted context"))
                .thenThrow(new IllegalStateException("fixture failure"));

        assertThrows(IllegalStateException.class, () -> controller.generateGrammarQuestions(Map.of(
                "topic", "时态", "taskName", "时态专项")));

        Map<String, Object> operations = (Map<String, Object>) metrics.snapshot().get("operations");
        Map<String, Object> grammarRequest = (Map<String, Object>) operations.get("practice.grammar_request");
        Map<String, Object> phases = (Map<String, Object>) grammarRequest.get("phases");
        assertEquals(1L, grammarRequest.get("requestCount"));
        assertEquals(0L, grammarRequest.get("successCount"));
        assertEquals(1L, grammarRequest.get("failureCount"));
        assertEquals(100.0, grammarRequest.get("failureRate"));
        assertEquals(1L, ((Map<String, Object>) grammarRequest.get("failureTypes")).get("IllegalStateException"));
        assertEquals(1L, ((Map<String, Object>) phases.get("profile_cache_read")).get("count"));
        assertEquals(1L, ((Map<String, Object>) phases.get("grammar_context_build")).get("count"));
        assertEquals(1L, ((Map<String, Object>) phases.get("generate_and_review")).get("count"));
        assertEquals(false, phases.containsKey("practice_issue"));
        verify(freePractices, never()).issue(anyString(), anyString(), anyList(), anyMap());
    }
}
