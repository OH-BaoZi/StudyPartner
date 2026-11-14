package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.RestartListeningTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.service.chat.OperationRequestService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ListeningTaskRestartServiceTest {
    final PlanTaskMapper tasks = mock(PlanTaskMapper.class);
    final LearningPlanMapper plans = mock(LearningPlanMapper.class);
    final OperationRequestMapper requests = mock(OperationRequestMapper.class);
    final OperationRequestService operations = mock(OperationRequestService.class);
    final FreePracticeService practices = mock(FreePracticeService.class);
    final LearningWorkflowStateService workflow = mock(LearningWorkflowStateService.class);
    final LearningPlanCacheService cache = mock(LearningPlanCacheService.class);
    final ListeningTaskRestartService service = new ListeningTaskRestartService(tasks, plans, requests,
            operations, practices, workflow, cache);
    final PlanTask task = new PlanTask();
    final LearningPlan plan = new LearningPlan();
    final OperationRequest restartRequest = new OperationRequest();
    final OperationRequest started = new OperationRequest();
    final OperationRequest previousIssue = new OperationRequest();
    final RestartListeningTaskDTO dto = new RestartListeningTaskDTO();
    final List<Map<String, Object>> questions = List.of(Map.of("questionId", 1, "stem", "What time?",
            "options", List.of("A. Nine", "B. Ten", "C. Eleven", "D. Twelve")));

    @BeforeEach
    void setup() {
        task.setId(17L); task.setPlanId(8L); task.setStudentId("student-a");
        task.setTaskType("LISTENING"); task.setStatus("COMPLETED");
        plan.setIsActive(true);
        dto.setTaskId(17L); dto.setPracticeId("previous-practice");
        started.setStatus("COMPLETED"); started.setResultJson(JSON.toJSONString(round("previous-practice")));
        previousIssue.setStatus("COMPLETED");
        var trustedQuestion = new java.util.LinkedHashMap<>(questions.get(0));
        trustedQuestion.put("answer", "B"); trustedQuestion.put("analysis", "The speaker says ten.");
        previousIssue.setResultJson(JSON.toJSONString(Map.of("taskId", 17L, "mode", "AI_GENERATED", "questions", List.of(trustedQuestion))));
        when(operations.claim("student-a", "LISTENING_RESTART", "previous-practice", "17\nprevious-practice", false))
                .thenReturn(new OperationRequestService.Claim(restartRequest, false));
        when(tasks.selectOwnedForUpdate(17L, "student-a")).thenReturn(task);
        when(plans.selectDetailByIdAndStudentId(8L, "student-a")).thenReturn(plan);
        when(requests.lock(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            assertEquals("student-a", key.getStudentId());
            if ("TASK_START".equals(key.getScope())) {
                assertEquals("17", key.getRequestId()); return started;
            }
            assertEquals("FREE_ISSUE:LISTENING", key.getScope()); assertEquals("previous-practice", key.getRequestId());
            return previousIssue;
        });
    }

    TaskResultDTO round(String id) {
        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(17L); result.setTaskType("LISTENING"); result.setPracticeId(id);
        result.setMaterial(Map.of("materialId", 31L, "audioUrl", "/audio/fixture.mp3", "mode", "AI_GENERATED"));
        result.setQuestions(questions);
        return result;
    }

    @Test
    void restartsTheOwnedTaskAndRecalculatesProgressWithoutDeletingHistory() {
        when(tasks.restartListeningTaskOwned(17L, "student-a")).thenAnswer(call -> {
            task.setStatus("IN_PROGRESS"); return 1;
        });
        when(practices.issue(eq("student-a"), eq("LISTENING"), anyList(), anyMap(), eq(17L)))
                .thenReturn(Map.of("practiceId", "next-practice", "questions", questions));
        PlanTask other = new PlanTask(); other.setStatus("COMPLETED");
        PlanTask skipped = new PlanTask(); skipped.setStatus("SKIPPED");
        when(tasks.selectByPlanId(8L)).thenReturn(List.of(task, other, skipped));
        when(plans.updatePlanProgressOwned(8L, "student-a", 50)).thenReturn(1);

        TaskResultDTO result = service.restart("student-a", dto);

        assertEquals("next-practice", result.getPracticeId()); assertEquals("IN_PROGRESS", task.getStatus());
        assertEquals(questions, result.getQuestions());
        verify(practices).issue(eq("student-a"), eq("LISTENING"),
                argThat(rows -> "B".equals(rows.get(0).get("answer")) && "The speaker says ten.".equals(rows.get(0).get("analysis"))),
                anyMap(), eq(17L));
        verify(operations).complete(started, JSON.toJSONString(result));
        verify(operations).complete(restartRequest, JSON.toJSONString(result));
        verify(plans).updatePlanProgressOwned(8L, "student-a", 50);
        verify(workflow).markAfterTask(8L, "student-a"); verify(cache).evictLearningPlan("student-a");
    }

    @Test
    void repeatedRestartReturnsTheSameRoundWithoutGeneratingOrResettingAgain() {
        restartRequest.setResultJson(JSON.toJSONString(round("next-practice")));
        started.setResultJson(JSON.toJSONString(round("next-practice"))); task.setStatus("IN_PROGRESS");
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(restartRequest, true));

        assertEquals("next-practice", service.restart("student-a", dto).getPracticeId());
        verifyNoInteractions(practices, workflow, cache);
        verify(tasks, never()).restartListeningTaskOwned(anyLong(), anyString());
        verify(operations, never()).complete(any(), anyString());
    }

    @Test
    void anEarlierRestartCannotReplaceAStillNewerRound() {
        restartRequest.setResultJson(JSON.toJSONString(round("next-practice")));
        started.setResultJson(JSON.toJSONString(round("third-practice")));
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(restartRequest, true));
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(practices);
    }

    @Test
    void anOldRestartResponseCannotReopenARoundThatHasAlreadyBeenCompleted() {
        restartRequest.setResultJson(JSON.toJSONString(round("next-practice")));
        started.setResultJson(JSON.toJSONString(round("next-practice")));
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(restartRequest, true));
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(practices);
        verify(tasks, never()).restartListeningTaskOwned(anyLong(), anyString());
    }

    @Test
    void rejectsAnotherStudentsTaskBeforePreparingOrResettingAnything() {
        when(tasks.selectOwnedForUpdate(17L, "student-a")).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(practices, plans);
        verify(tasks, never()).restartListeningTaskOwned(anyLong(), anyString());
    }

    @Test
    void doesNotReopenOtherTaskTypesOrInactivePlans() {
        task.setTaskType("GRAMMAR");
        assertThrows(ResourceNotFoundException.class, () -> service.restart("student-a", dto));
        task.setTaskType("LISTENING"); plan.setIsActive(false);
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(practices);
    }

    @Test
    void rejectsStalePracticeIdsAndTasksThatAreNotCompleted() {
        started.setResultJson(JSON.toJSONString(round("another-practice")));
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        started.setResultJson(JSON.toJSONString(round("previous-practice"))); task.setStatus("IN_PROGRESS");
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(practices);
        verify(tasks, never()).restartListeningTaskOwned(anyLong(), anyString());
    }

    @Test
    void missingTrustedQuestionsLeaveTheCompletedTaskAndStartSnapshotAlone() {
        previousIssue.setResultJson(JSON.toJSONString(Map.of("taskId", 17L, "questions", List.of())));
        String snapshot = started.getResultJson();
        assertThrows(RequestConflictException.class, () -> service.restart("student-a", dto));
        assertEquals("COMPLETED", task.getStatus()); assertEquals(snapshot, started.getResultJson());
        verify(tasks, never()).restartListeningTaskOwned(anyLong(), anyString());
        verify(operations, never()).complete(any(), anyString()); verifyNoInteractions(practices, workflow, cache);
    }

    @Test
    void invalidIdentifiersCannotClaimOrMutateAnything() {
        dto.setTaskId(-1L);
        assertThrows(IllegalArgumentException.class, () -> service.restart("student-a", dto));
        dto.setTaskId(17L); dto.setPracticeId("invalid/id");
        assertThrows(IllegalArgumentException.class, () -> service.restart("student-a", dto));
        verifyNoInteractions(operations, tasks, practices);
    }
}
