package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.dto.SubmitTestDTO;
import demo16.backend.entity.OperationRequest;
import demo16.backend.function.SpeakingTool;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DiagnosisSpeakingSubmissionTest {
    private final DiagnosisServiceImpl service = new DiagnosisServiceImpl();
    private final DiagnosisSessionService sessions = mock(DiagnosisSessionService.class);
    private final OperationRequestService operations = mock(OperationRequestService.class);
    private final SpeakingTool speaking = mock(SpeakingTool.class);
    private final StudentProfileService profiles = mock(StudentProfileService.class);
    private final DiagnosisHistoryService histories = mock(DiagnosisHistoryService.class);
    private final KnowledgeMasteryService mastery = mock(KnowledgeMasteryService.class);
    private JSONObject snapshot;

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service, "sessions", sessions);
        ReflectionTestUtils.setField(service, "operations", operations);
        ReflectionTestUtils.setField(service, "speakingTool", speaking);
        ReflectionTestUtils.setField(service, "studentProfileService", profiles);
        ReflectionTestUtils.setField(service, "diagnosisHistoryService", histories);
        ReflectionTestUtils.setField(service, "knowledge", mock(QuestionKnowledgeService.class));
        ReflectionTestUtils.setField(service, "mastery", mastery);
        snapshot = JSON.parseObject("{\"examType\":\"CET4\",\"written\":[{\"id\":117,\"correctAnswer\":\"B\",\"knowledgePoint\":\"冠词\"}],"
                + "\"speaking\":{\"prompts\":[{\"promptId\":1,\"text\":\"Describe your campus.\"},{\"promptId\":2,\"text\":\"Describe your hobby.\"}]}}");
        when(sessions.read("s1", "test")).thenAnswer(call -> snapshot);
        when(operations.claim(eq("s1"), eq("DIAG_SUBMIT"), eq("test"), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(new OperationRequest(), false));
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenReturn(Map.of("overallScore", 78));
    }

    private SubmitTestDTO answer() {
        return JSON.parseObject("{\"studentId\":\"s1\",\"testId\":\"test\",\"examType\":\"CET4\","
                + "\"answers\":[{\"questionId\":117,\"studentAnswer\":\"B\"}],\"speakingAnswers\":["
                + "{\"promptId\":1,\"recognizedText\":\"My campus is beautiful.\"},"
                + "{\"promptId\":2,\"recognizedText\":\"I enjoy reading.\"}]}", SubmitTestDTO.class);
    }

    @Test void gradesAllSpeakingAnswersOnceOnFinalSubmitUsingServerPrompts() {
        var result = service.getExamResult(answer());
        assertEquals(78, result.getSpeakingScore());
        assertEquals(100, result.getGrammarScore());
        assertNull(result.getListeningScore());
        verify(speaking, times(1)).evaluateTranscript(
                argThat(text -> text.contains("My campus is beautiful.") && text.contains("I enjoy reading.")),
                argThat(text -> text.contains("Describe your campus.") && text.contains("Describe your hobby.") && text.contains("一次整体")), isNull());
        verify(sessions, never()).evaluation(anyString(), anyString());
        verify(profiles).save(result);
        verify(histories).save(any());
        verify(operations).complete(any(), anyString());
        assertEquals("RULES_AND_AI", JSON.parseObject(result.getProfileJson()).getJSONObject("lastAssessment").getString("mode"));
    }

    @Test void rejectsMissingDuplicateForeignBlankAndOversizedTranscriptsBeforeAiOrWrites() {
        var correct = answer().getSpeakingAnswers();
        var foreign = JSON.parseObject("{\"promptId\":99,\"recognizedText\":\"I enjoy reading.\"}", SubmitTestDTO.SpeakingAnswerItem.class);
        var blank = JSON.parseObject("{\"promptId\":2,\"recognizedText\":\"   \"}", SubmitTestDTO.SpeakingAnswerItem.class);
        var longAnswer = JSON.parseObject("{\"promptId\":2}", SubmitTestDTO.SpeakingAnswerItem.class);
        longAnswer.setRecognizedText("a".repeat(10001));
        List<List<SubmitTestDTO.SpeakingAnswerItem>> cases = List.of(
                List.of(), List.of(correct.get(0)), List.of(correct.get(0), correct.get(0)),
                List.of(correct.get(0), foreign), List.of(correct.get(0), blank), List.of(correct.get(0), longAnswer),
                Arrays.asList(correct.get(0), null));
        for (var entries : cases) {
            var dto = answer(); dto.setSpeakingAnswers(entries);
            assertThrows(IllegalArgumentException.class, () -> service.getExamResult(dto));
        }
        var missing = answer(); missing.setSpeakingAnswers(null);
        assertThrows(IllegalArgumentException.class, () -> service.getExamResult(missing));
        verifyNoInteractions(speaking, profiles, histories, mastery);
    }

    @Test void requiresIssuedPromptsAndRejectsMixingRawAnswersWithLegacyScores() {
        var mixed = answer(); mixed.setSpeakingResults(List.of(Map.of("promptId", 1, "score", 100)));
        assertThrows(IllegalArgumentException.class, () -> service.getExamResult(mixed));
        snapshot.remove("speaking");
        assertThrows(IllegalArgumentException.class, () -> service.getExamResult(answer()));
        verifyNoInteractions(speaking, profiles, histories, mastery);
    }

    @Test void modelFailuresAndInvalidScoresDoNotPersistPartialDiagnosis() {
        List<Map<String, Object>> cases = Arrays.asList(null, Map.of(), Map.of("degraded", true, "overallScore", 80),
                Map.of("overallScore", -1), Map.of("overallScore", 101), Map.of("overallScore", 55.5),
                Map.of("overallScore", Double.NaN), Map.of("overallScore", "80"));
        for (var response : cases) {
            when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenReturn(response);
            assertThrows(IllegalStateException.class, () -> service.getExamResult(answer()));
        }
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenThrow(new IllegalStateException("model offline"));
        assertThrows(IllegalStateException.class, () -> service.getExamResult(answer()));
        verifyNoInteractions(profiles, histories, mastery);
        verify(operations, never()).complete(any(), anyString());
    }

    @Test void preservesServerListeningGradingAndAcceptsARealZeroAiScore() {
        snapshot.put("listening", JSON.parseObject("{\"questions\":[{\"questionId\":11,\"answer\":\"B\"}]}"));
        var dto = answer(); dto.setListeningAnswers(List.of(Map.of("questionId", 11, "studentAnswer", "A")));
        when(speaking.evaluateTranscript(anyString(), anyString(), isNull())).thenReturn(Map.of("overallScore", 0));
        var result = service.getExamResult(dto);
        assertEquals(0, result.getListeningScore());
        assertEquals(0, result.getSpeakingScore());
    }

    @Test void completedSubmissionReplaysWithoutAnotherAiCallOrHistory() {
        OperationRequest previous = new OperationRequest(); previous.setResultJson("{\"speakingScore\":78}");
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(previous, true));
        assertEquals(78, service.getExamResult(answer()).getSpeakingScore());
        verifyNoInteractions(speaking, profiles, histories, mastery);
    }

    @Test void rejectsForeignOrExpiredSessionsBeforeAi() {
        when(sessions.read("s1", "test")).thenThrow(new IllegalArgumentException("测试不存在或已过期"));
        assertThrows(IllegalArgumentException.class, () -> service.getExamResult(answer()));
        verifyNoInteractions(operations, speaking, profiles, histories, mastery);
    }
}
