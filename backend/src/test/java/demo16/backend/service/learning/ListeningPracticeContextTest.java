package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.dto.FreePracticeSubmitDTO;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.IncentiveService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.wrong.WrongQuestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ListeningPracticeContextTest {
    OperationRequestService operations = mock(OperationRequestService.class);
    OperationRequestMapper requests = mock(OperationRequestMapper.class);
    LearningRecordService records = mock(LearningRecordService.class);
    WrongQuestionService wrongs = mock(WrongQuestionService.class);
    IncentiveService incentives = mock(IncentiveService.class);
    PlanReflectionService reflection = mock(PlanReflectionService.class);
    FreePracticeService service = new FreePracticeService(operations, requests, records, wrongs, incentives,
            reflection, mock(TaskCompletionService.class), mock(PlanTaskMapper.class), mock(QuestionKnowledgeService.class), mock(demo16.backend.service.KnowledgeMasteryService.class));

    @BeforeEach
    void setup() {
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(new OperationRequestService.Claim(new OperationRequest(), false));
    }

    @Test
    void submissionUsesIssuedMaterialAndKeepsMissingTranscriptUnknown() {
        var issued = service.issue("s1", "LISTENING", List.of(Map.of("stem", "What does the man mean?",
                "options", List.of("A. first", "B. second"), "answer", "B")), Map.of("materialId", 31L));
        ArgumentCaptor<String> snapshotJson = ArgumentCaptor.forClass(String.class);
        verify(operations).complete(any(), snapshotJson.capture());
        JSONObject snapshot = JSON.parseObject(snapshotJson.getValue());
        assertEquals(31L, snapshot.getLong("materialId"));
        assertFalse(((Map<?, ?>) ((List<?>) issued.get("questions")).get(0)).containsKey("answer"));

        OperationRequest issuedRow = new OperationRequest();
        issuedRow.setStatus("COMPLETED");
        issuedRow.setResultJson(snapshot.toJSONString());
        when(requests.select(any())).thenReturn(issuedRow);
        when(records.insert(any())).thenReturn(1);
        when(wrongs.recordWrong(eq("s1"), eq(WrongQuestion.SOURCE_TASK_SUBMIT), isNull(),
                eq("What does the man mean?"), anyString(), eq("A"), eq("B"), isNull(), isNull(), isNull(),
                eq("LISTENING"), eq(31L))).thenReturn(new WrongQuestion());
        FreePracticeSubmitDTO dto = new FreePracticeSubmitDTO();
        dto.setPracticeId(issued.get("practiceId").toString());
        dto.setAnswers(List.of("A"));
        service.submit("s1", "LISTENING", dto);

        verify(wrongs).recordWrong(eq("s1"), eq(WrongQuestion.SOURCE_TASK_SUBMIT), isNull(),
                eq("What does the man mean?"), anyString(), eq("A"), eq("B"), isNull(), isNull(), isNull(),
                eq("LISTENING"), eq(31L));
        ArgumentCaptor<OperationRequest> key = ArgumentCaptor.forClass(OperationRequest.class);
        verify(requests).select(key.capture());
        assertEquals("s1", key.getValue().getStudentId());
        assertEquals("FREE_ISSUE:LISTENING", key.getValue().getScope());
    }
}
