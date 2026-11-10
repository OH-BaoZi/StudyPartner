package demo16.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import demo16.backend.dto.SpeechSubmissionDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.function.SpeakingTool;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.LearningMemoryService;
import demo16.backend.service.LearningService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.impl.LearningServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SpeakingEvaluationTest {
    private final SpeakingTool speaking = mock(SpeakingTool.class);
    private final LearningService learning = mock(LearningService.class);
    private final CurrentUser user = mock(CurrentUser.class);
    private final LearningController controller = new LearningController();

    @BeforeEach void setup() {
        when(user.requiredStudentId()).thenReturn("trusted");
        ReflectionTestUtils.setField(controller, "speakingTool", speaking);
        ReflectionTestUtils.setField(controller, "learningService", learning);
        ReflectionTestUtils.setField(controller, "currentUser", user);
    }

    private Map<String, Object> evaluation() {
        return new HashMap<>(Map.of("overallScore", 76, "suggestion", "可以补充例子", "assessmentScope", "TRANSCRIPT_ONLY"));
    }

    @Test void persistsServerTextScoreAndAuthenticatedIdentity() {
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenReturn(evaluation());
        LearningRecord record = new LearningRecord(); record.setId(12L);
        when(learning.submitSpeech(any())).thenReturn(record);
        Map<?, ?> result = (Map<?, ?>) controller.evaluateSpeaking(Map.of("transcript", "I enjoy reading.",
                "studentId", "forged", "overallScore", 100, "pronunciationScore", 100, "wordCount", 999)).getData();
        ArgumentCaptor<SpeechSubmissionDTO> captured = ArgumentCaptor.forClass(SpeechSubmissionDTO.class);
        verify(learning).submitSpeech(captured.capture());
        assertEquals("trusted", captured.getValue().getStudentId());
        assertEquals(76, captured.getValue().getTranscriptScore());
        assertNull(captured.getValue().getPronunciationScore());
        assertEquals(true, result.get("recordSaved"));
        assertEquals(12L, result.get("learningRecordId"));
    }

    @Test void unavailableEvaluationDoesNotPersistOrPretendToComplete() {
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull()))
                .thenReturn(new HashMap<>(Map.of("degraded", true, "assessmentScope", "TRANSCRIPT_ONLY")));
        Map<?, ?> result = (Map<?, ?>) controller.evaluateSpeaking(Map.of("transcript", "I enjoy reading.")).getData();
        assertEquals(false, result.get("recordSaved"));
        verifyNoInteractions(learning);
    }

    @Test void persistenceFailureIsVisibleBesideValidEvaluation() {
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenReturn(evaluation());
        when(learning.submitSpeech(any())).thenThrow(new IllegalStateException("database unavailable"));
        Map<?, ?> result = (Map<?, ?>) controller.evaluateSpeaking(Map.of("transcript", "I enjoy reading.")).getData();
        assertEquals(false, result.get("recordSaved"));
        assertNotNull(result.get("saveMessage"));
        assertEquals(76, result.get("overallScore"));
    }

    @Test void legacyClientScoresAndWordCountCannotUpdateProfile() throws Exception {
        SpeechSubmissionDTO dto = new ObjectMapper().readValue("{\"transcript\":\"I read.\",\"wordCount\":999,"
                + "\"transcriptScore\":100,\"pronunciationScore\":100,\"fluencyScore\":100}", SpeechSubmissionDTO.class);
        dto.setStudentId("trusted");
        assertNull(dto.getTranscriptScore());
        var records = mock(LearningRecordMapper.class);
        var memory = mock(LearningMemoryService.class);
        var reflection = mock(PlanReflectionService.class);
        var service = new LearningServiceImpl(mock(LearningPlanMapper.class), mock(PlanTaskMapper.class));
        ReflectionTestUtils.setField(service, "learningRecordMapper", records);
        ReflectionTestUtils.setField(service, "learningMemoryService", memory);
        ReflectionTestUtils.setField(service, "planReflectionService", reflection);
        LearningRecord record = service.submitSpeech(dto);
        assertNull(record.getScore());
        assertNull(record.getCorrectCount());
        assertNull(record.getTotalCount());
        verifyNoInteractions(reflection);
    }
}
