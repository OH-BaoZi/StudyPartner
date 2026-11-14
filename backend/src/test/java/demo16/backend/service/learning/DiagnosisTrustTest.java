package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.dto.*;
import demo16.backend.entity.*;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class DiagnosisTrustTest {
    DiagnosisServiceImpl service = new DiagnosisServiceImpl();
    DiagnosisSessionService sessions = mock(DiagnosisSessionService.class);
    OperationRequestService operations = mock(OperationRequestService.class);
    StudentProfileService profiles = mock(StudentProfileService.class);
    DiagnosisHistoryService histories = mock(DiagnosisHistoryService.class);
    JSONObject snapshot;

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service,"sessions",sessions); ReflectionTestUtils.setField(service,"operations",operations);
        ReflectionTestUtils.setField(service,"studentProfileService",profiles); ReflectionTestUtils.setField(service,"diagnosisHistoryService",histories);
        ReflectionTestUtils.setField(service,"knowledge",mock(QuestionKnowledgeService.class));
        snapshot = JSON.parseObject("{\"examType\":\"CET4\",\"written\":[{\"id\":117,\"correctAnswer\":\"B\",\"knowledgePoint\":\"冠词\"}],\"listening\":{\"questions\":[{\"questionId\":1,\"answer\":\"C\"}]}}");
        when(sessions.read("s1","test")).thenAnswer(call -> snapshot);
        when(operations.claim(eq("s1"),eq("DIAG_SUBMIT"),eq("test"),anyString(),eq(false)))
                .thenReturn(new OperationRequestService.Claim(new OperationRequest(),false));
    }
    SubmitTestDTO answer() { return JSON.parseObject("{\"studentId\":\"s1\",\"testId\":\"test\",\"examType\":\"CET4\",\"answers\":[{\"questionId\":117,\"studentAnswer\":\"B\"}]}", SubmitTestDTO.class); }

    @Test void unmeasuredAbilitiesArePreservedAndFirstUnmeasuredStayNull() {
        StudentProfile old = new StudentProfile(); old.setListeningScore(33); old.setWritingScore(61); old.setSpeakingScore(52);
        when(profiles.getLatestByStudentId("s1")).thenReturn(old);
        StudentProfile result = service.getExamResult(answer());
        assertEquals(100,result.getGrammarScore()); assertEquals(33,result.getListeningScore());
        assertEquals(61,result.getWritingScore()); assertEquals(52,result.getSpeakingScore()); assertNull(result.getReadingScore());
        assertEquals("RULES",JSON.parseObject(result.getProfileJson()).getJSONObject("lastAssessment").getString("mode"));
        verify(histories).save(any());
    }
    @Test void clientAnswersAndScoresAreRejected() {
        SubmitTestDTO dto=answer(); dto.setListeningAnswers(List.of(Map.of("questionId",1,"studentAnswer","A","answer","A")));
        assertThrows(IllegalArgumentException.class,()->service.getExamResult(dto)); verify(profiles,never()).save(any());
        dto.setListeningAnswers(null); dto.setSpeakingResults(List.of(Map.of("promptId",1,"score",100)));
        assertThrows(IllegalArgumentException.class,()->service.getExamResult(dto)); verify(histories,never()).save(any());
    }
    @Test void listeningUsesIssuedKey() {
        SubmitTestDTO dto=answer(); dto.setListeningAnswers(List.of(Map.of("questionId",1,"studentAnswer","A")));
        assertEquals(0,service.getExamResult(dto).getListeningScore());
    }
    @Test void measuredScoresInAllSixDimensionsReplaceThePreviousProfileEvenWhenZero() {
        snapshot = JSON.parseObject("{\"examType\":\"CET4\",\"written\":["
                + "{\"id\":1,\"correctAnswer\":\"B\",\"knowledgePoint\":\"词汇\"},"
                + "{\"id\":2,\"correctAnswer\":\"B\",\"knowledgePoint\":\"语法\"},"
                + "{\"id\":3,\"correctAnswer\":\"B\",\"knowledgePoint\":\"阅读\"},"
                + "{\"id\":4,\"correctAnswer\":\"B\",\"knowledgePoint\":\"写作\"}],"
                + "\"listening\":{\"questions\":[{\"questionId\":1,\"answer\":\"C\"}]},"
                + "\"speaking\":{\"prompts\":[{\"promptId\":1}]}}");
        StudentProfile old = new StudentProfile();
        old.setVocabularyScore(90); old.setGrammarScore(90); old.setReadingScore(90);
        old.setListeningScore(90); old.setWritingScore(90); old.setSpeakingScore(90);
        when(profiles.getLatestByStudentId("s1")).thenReturn(old);
        when(sessions.evaluation("s1", "test:1")).thenReturn(JSON.parseObject("{\"overallScore\":0}"));
        SubmitTestDTO dto = JSON.parseObject("{\"studentId\":\"s1\",\"testId\":\"test\",\"examType\":\"CET4\","
                + "\"answers\":[{\"questionId\":1,\"studentAnswer\":\"A\"},{\"questionId\":2,\"studentAnswer\":\"A\"},"
                + "{\"questionId\":3,\"studentAnswer\":\"A\"},{\"questionId\":4,\"studentAnswer\":\"A\"}],"
                + "\"listeningAnswers\":[{\"questionId\":1,\"studentAnswer\":\"A\"}],"
                + "\"speakingResults\":[{\"promptId\":1,\"evaluationId\":\"test:1\"}]}", SubmitTestDTO.class);

        StudentProfile result = service.getExamResult(dto);

        assertEquals(0, result.getVocabularyScore()); assertEquals(0, result.getGrammarScore());
        assertEquals(0, result.getReadingScore()); assertEquals(0, result.getListeningScore());
        assertEquals(0, result.getWritingScore()); assertEquals(0, result.getSpeakingScore());
        verify(profiles).save(result);
        var saved = org.mockito.ArgumentCaptor.forClass(StudentDiagnosisHistory.class);
        verify(histories).save(saved.capture());
        assertEquals("EXAM", saved.getValue().getSource());
        assertEquals(0, saved.getValue().getReadingScore());
    }
    @Test void differentOrDuplicateQuestionsCannotWrite() {
        SubmitTestDTO dto=answer(); dto.getAnswers().get(0).setQuestionId(999L);
        assertThrows(IllegalArgumentException.class,()->service.getExamResult(dto));
        SubmitTestDTO duplicate=answer(); duplicate.setAnswers(List.of(duplicate.getAnswers().get(0),duplicate.getAnswers().get(0)));
        assertThrows(IllegalArgumentException.class,()->service.getExamResult(duplicate));
        verify(profiles,never()).save(any());
    }
    @Test void sameSubmissionReplaysStoredProfileWithoutAnotherHistory() {
        OperationRequest saved = new OperationRequest(); saved.setResultJson("{\"grammarScore\":80}");
        when(operations.claim(anyString(),anyString(),anyString(),anyString(),eq(false))).thenReturn(new OperationRequestService.Claim(saved,true));
        assertEquals(80,service.getExamResult(answer()).getGrammarScore()); verifyNoInteractions(profiles,histories);
    }
    @Test void missingForeignAndExpiredSessionsFailBeforeWriting() {
        OperationRequestMapper rows=mock(OperationRequestMapper.class);
        DiagnosisSessionService actual=new DiagnosisSessionService(operations,rows);
        String id=UUID.randomUUID().toString();
        assertThrows(IllegalArgumentException.class,()->actual.read("s1","forged"));
        assertThrows(RuntimeException.class,()->actual.read("s1",id));
        OperationRequest row=new OperationRequest();row.setStatus("COMPLETED");row.setResultJson("{\"expiresAt\":1}");
        when(rows.select(any())).thenReturn(row);
        assertThrows(IllegalArgumentException.class,()->actual.read("s1",id));
        verify(rows,never()).update(any());
    }
}
