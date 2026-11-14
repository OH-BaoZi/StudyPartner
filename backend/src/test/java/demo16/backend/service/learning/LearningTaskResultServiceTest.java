package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.vo.learning.LearningRecordVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearningTaskResultServiceTest {
    private final PlanTaskMapper tasks = mock(PlanTaskMapper.class);
    private final LearningRecordMapper records = mock(LearningRecordMapper.class);
    private final OperationRequestMapper requests = mock(OperationRequestMapper.class);
    private final LearningTaskResultService service = new LearningTaskResultService(tasks, records, requests);
    private final PlanTask task = new PlanTask();
    private final LearningRecord record = new LearningRecord();

    @BeforeEach
    void setup() {
        task.setId(91L); task.setStudentId("student-a"); task.setTaskType("GRAMMAR"); task.setStatus("COMPLETED");
        record.setTaskId(91L); record.setStudentId("student-a"); record.setScore(0);
        record.setCorrectCount(0); record.setTotalCount(1); record.setAiFeedback("请复习冠词");
        when(tasks.selectByIdAndStudentId(91L, "student-a")).thenReturn(task);
        when(records.selectLatestByTaskAndStudent(91L, "student-a")).thenReturn(record);
    }

    private OperationRequest saved(Object value) {
        OperationRequest row = new OperationRequest();
        row.setStatus("COMPLETED"); row.setResultJson(JSON.toJSONString(value));
        return row;
    }

    @Test
    void restoresTheOriginalQuestionsAndEvaluationWithoutStartingOrSubmittingAgain() {
        var questions = List.of(Map.of("questionId", 1, "stem", "I saw ___ elephant.", "options", List.of("A. a", "B. an")));
        var evaluation = Map.of("details", List.of(Map.of("questionId", 1, "correct", false,
                "userAnswer", "A", "correctAnswer", "B", "analysis", "元音音素前用 an")));
        when(requests.select(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            assertEquals("student-a", key.getStudentId());
            assertEquals("91", key.getRequestId());
            return switch (key.getScope()) {
                case "TASK_START" -> saved(Map.of("questions", questions));
                case "TASK_SUBMIT:GRAMMAR" -> saved(Map.of("evaluation", evaluation));
                default -> throw new AssertionError("unexpected scope");
            };
        });

        for (int i = 0; i < 2; i++) {
            var result = service.getCompletedResult(91L, "student-a");
            assertEquals(0, ((LearningRecordVO) result.get("record")).getScore());
            assertEquals(JSON.toJSONString(questions), JSON.toJSONString(result.get("questions")));
            assertEquals(JSON.toJSONString(evaluation), JSON.toJSONString(result.get("evaluation")));
        }
        verify(tasks, times(2)).selectByIdAndStudentId(91L, "student-a");
        verify(records, times(2)).selectLatestByTaskAndStudent(91L, "student-a");
        verify(requests, times(4)).select(any());
        verifyNoMoreInteractions(tasks, records, requests);
    }

    @Test
    void doesNotExposeResultsOrAnswersForAnotherStudentsTask() {
        assertThrows(ResourceNotFoundException.class, () -> service.getCompletedResult(91L, "student-b"));
        verifyNoInteractions(records, requests);
    }

    @Test
    void unfinishedTasksDoNotExposeStoredAnswersOrChangeStatus() {
        task.setStatus("IN_PROGRESS");
        assertNull(service.getCompletedResult(91L, "student-a"));
        verifyNoInteractions(records, requests);
        verify(tasks).selectByIdAndStudentId(91L, "student-a");
        verifyNoMoreInteractions(tasks);
    }

    @Test
    void legacyRecordsRemainReadableWithoutInventingPerQuestionFeedback() {
        var result = service.getCompletedResult(91L, "student-a");
        assertEquals(0, ((LearningRecordVO) result.get("record")).getScore());
        assertEquals("请复习冠词", ((LearningRecordVO) result.get("record")).getAiFeedback());
        assertEquals(List.of(), result.get("questions"));
        assertEquals(Map.of(), result.get("evaluation"));
    }

    @Test
    void incompleteSnapshotsAreNotTreatedAsSavedResults() {
        OperationRequest running = saved(Map.of("questions", List.of(Map.of("answer", "B"))));
        running.setStatus("RUNNING");
        when(requests.select(any())).thenReturn(running);
        var result = service.getCompletedResult(91L, "student-a");
        assertEquals(List.of(), result.get("questions"));
        assertEquals(Map.of(), result.get("evaluation"));
    }

    @Test
    void missingRecordsReportAnErrorInsteadOfInventingAScore() {
        when(records.selectLatestByTaskAndStudent(91L, "student-a")).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.getCompletedResult(91L, "student-a"));
        verifyNoInteractions(requests);
    }

    @Test
    void listeningResultsRestoreTheLatestRoundAndItsAudioInsteadOfThePreviousSubmission() {
        task.setTaskType("LISTENING");
        var material = Map.of("materialId", 31, "audioUrl", "/audio/fixture.mp3", "mode", "AI_GENERATED");
        var questions = List.of(Map.of("questionId", 1, "stem", "What time?", "options", List.of("A. Nine", "B. Ten")));
        var evaluation = Map.of("score", 80, "details", List.of(Map.of("questionId", 1, "analysis", "new round")));
        when(requests.select(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            assertEquals("student-a", key.getStudentId());
            if ("TASK_START".equals(key.getScope()))
                return saved(Map.of("practiceId", "next-practice", "material", material, "questions", questions));
            assertEquals("TASK_SUBMIT:LISTENING", key.getScope()); assertEquals("next-practice", key.getRequestId());
            return saved(Map.of("evaluation", evaluation));
        });

        var result = service.getCompletedResult(91L, "student-a");

        assertEquals("next-practice", result.get("practiceId"));
        assertEquals(JSON.toJSONString(material), JSON.toJSONString(result.get("material")));
        assertEquals(JSON.toJSONString(questions), JSON.toJSONString(result.get("questions")));
        assertEquals(JSON.toJSONString(evaluation), JSON.toJSONString(result.get("evaluation")));
    }

    @Test
    void listeningResultsStillReadSubmissionsStoredUnderTheLegacyTaskKey() {
        task.setTaskType("LISTENING");
        when(requests.select(any())).thenAnswer(call -> {
            OperationRequest key = call.getArgument(0);
            if ("TASK_START".equals(key.getScope())) return saved(Map.of("practiceId", "previous-practice"));
            return "91".equals(key.getRequestId()) ? saved(Map.of("evaluation", Map.of("score", 70))) : null;
        });
        var result = service.getCompletedResult(91L, "student-a");
        assertEquals(70, ((Map<?, ?>) result.get("evaluation")).get("score"));
        assertEquals("previous-practice", result.get("practiceId"));
    }
}
