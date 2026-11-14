package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.common.RequestConflictException;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.IncentiveService;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.wrong.WrongQuestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ListeningTaskSubmissionTest {
    final OperationRequestService operations = mock(OperationRequestService.class);
    final OperationRequestMapper requests = mock(OperationRequestMapper.class);
    final LearningRecordService records = mock(LearningRecordService.class);
    final IncentiveService incentives = mock(IncentiveService.class);
    final PlanReflectionService reflection = mock(PlanReflectionService.class);
    final TaskCompletionService completion = mock(TaskCompletionService.class);
    final PlanTaskMapper tasks = mock(PlanTaskMapper.class);
    final FreePracticeService service = new FreePracticeService(operations, requests, records,
            mock(WrongQuestionService.class), incentives, reflection, completion, tasks,
            mock(QuestionKnowledgeService.class), mock(KnowledgeMasteryService.class));
    final Map<String, OperationRequest> ledger = new HashMap<>();
    final PlanTask task = new PlanTask();

    @BeforeEach
    void setup() {
        task.setId(17L); task.setStudentId("student-a"); task.setTaskType("LISTENING"); task.setStatus("IN_PROGRESS");
        when(tasks.selectByIdAndStudentId(17L, "student-a")).thenReturn(task);
        when(completion.requireOpen(17L, "student-a", "LISTENING")).thenReturn(task);
        when(records.insert(any())).thenReturn(1);
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false))).thenAnswer(call -> {
            String student = call.getArgument(0), scope = call.getArgument(1), id = call.getArgument(2), input = call.getArgument(3);
            assertEquals("student-a", student);
            String key = scope + "/" + id;
            OperationRequest row = ledger.get(key);
            if (row != null) {
                assertEquals(OperationRequestService.hash(input), row.getFingerprint());
                return new OperationRequestService.Claim(row, true);
            }
            row = new OperationRequest(); row.setStudentId(student); row.setScope(scope); row.setRequestId(id);
            row.setFingerprint(OperationRequestService.hash(input)); ledger.put(key, row);
            return new OperationRequestService.Claim(row, false);
        });
        doAnswer(call -> {
            OperationRequest row = call.getArgument(0); row.setStatus("COMPLETED"); row.setResultJson(call.getArgument(1)); return null;
        }).when(operations).complete(any(), anyString());
        when(requests.select(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            assertEquals("student-a", key.getStudentId()); return ledger.get(key.getScope() + "/" + key.getRequestId());
        });
        when(requests.lock(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            assertEquals("student-a", key.getStudentId()); return ledger.get(key.getScope() + "/" + key.getRequestId());
        });
    }

    OperationRequest saved(String scope, String id, Object value) {
        OperationRequest row = new OperationRequest(); row.setStatus("COMPLETED"); row.setResultJson(JSON.toJSONString(value));
        ledger.put(scope + "/" + id, row); return row;
    }

    SubmitTaskDTO answers(String id) {
        SubmitTaskDTO dto = new SubmitTaskDTO(); dto.setTaskId(17L); dto.setPracticeId(id); dto.setDuration(0);
        dto.setAnswers(List.of(Map.of("questionId", 1, "answer", "A"))); return dto;
    }

    void issueCurrentRound(String id) {
        saved("TASK_START", "17", Map.of("practiceId", id));
        saved("FREE_ISSUE:LISTENING", id, Map.of("taskId", 17L, "materialId", 31L,
                "expiresAt", Instant.now().plusSeconds(3600).toEpochMilli(), "mode", "AI_GENERATED",
                "questions", List.of(Map.of("questionId", 1, "stem", "What time?", "options", List.of("A. Nine", "B. Ten"),
                        "answer", "A", "analysis", "The speaker says nine."))));
    }

    @Test
    void aNewRoundCanBeSubmittedAfterThePreviousRoundAndReplaysWithoutDuplicateWrites() {
        saved("TASK_SUBMIT:LISTENING", "17", Map.of("evaluation", Map.of("score", 0)));
        issueCurrentRound("next-practice");
        var result = service.submitTask("student-a", answers("next-practice"));
        assertEquals(100, ((Map<?, ?>) result.get("evaluation")).get("score"));
        task.setStatus("COMPLETED");
        var repeated = service.submitTask("student-a", answers("next-practice"));
        assertEquals(true, repeated.get("replayed"));
        assertEquals(100, ((Map<?, ?>) repeated.get("evaluation")).get("score"));
        verify(records).insert(any()); verify(completion).complete(eq(task), any());
        verify(incentives).awardTaskPoints("student-a", "LISTENING", 17L, 100);
        assertNotNull(ledger.get("TASK_SUBMIT:LISTENING/next-practice"));
    }

    @Test
    void aStaleRoundCannotCompleteTheRestartedTaskOrAwardPoints() {
        issueCurrentRound("next-practice");
        doReturn(saved("OLD_SNAPSHOT", "17", Map.of("practiceId", "previous-practice")))
                .when(requests).select(argThat(key -> "TASK_START".equals(key.getScope())));
        assertThrows(RequestConflictException.class, () -> service.submitTask("student-a", answers("previous-practice")));
        assertEquals("IN_PROGRESS", task.getStatus());
        verifyNoInteractions(records, incentives, reflection, completion);
        verify(operations, never()).complete(any(), anyString());
        verify(requests).lock(argThat(key -> "TASK_START".equals(key.getScope()) && "17".equals(key.getRequestId())));
        verify(requests, never()).select(argThat(key -> "TASK_START".equals(key.getScope())));
    }

    @Test
    void replayingAnOlderSubmittedRoundCannotReturnItAsTheCurrentResult() {
        issueCurrentRound("next-practice");
        var old = saved("TASK_SUBMIT:LISTENING", "previous-practice", Map.of("evaluation", Map.of("score", 100)));
        old.setFingerprint(OperationRequestService.hash("previous-practice\n[\"A\"]"));
        assertThrows(RequestConflictException.class, () -> service.submitTask("student-a", answers("previous-practice")));
        verifyNoInteractions(records, incentives, reflection, completion);
    }

    @Test
    void completedLegacySubmissionsRemainIdempotentAfterTheUpgrade() {
        issueCurrentRound("previous-practice"); task.setStatus("COMPLETED");
        var old = saved("TASK_SUBMIT:LISTENING", "17", Map.of("evaluation", Map.of("score", 75), "points", 15));
        old.setFingerprint(OperationRequestService.hash("previous-practice\n[\"A\"]"));
        var result = service.submitTask("student-a", answers("previous-practice"));
        assertEquals(true, result.get("replayed")); assertEquals(75, ((Map<?, ?>) result.get("evaluation")).get("score"));
        verifyNoInteractions(records, incentives, reflection, completion);
    }
}
