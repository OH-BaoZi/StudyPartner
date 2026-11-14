package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.VocabularyReviewDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.Word;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.WordMapper;
import demo16.backend.service.IncentiveService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.word.WordReviewService;
import demo16.backend.service.wrong.WrongQuestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VocabularySubmissionServiceTest {
    private final OperationRequestService operations = mock(OperationRequestService.class);
    private final WordMapper words = mock(WordMapper.class);
    private final WordReviewService reviews = mock(WordReviewService.class);
    private final WrongQuestionService wrongs = mock(WrongQuestionService.class);
    private final LearningRecordService records = mock(LearningRecordService.class);
    private final PlanReflectionService reflection = mock(PlanReflectionService.class);
    private final TaskCompletionService completion = mock(TaskCompletionService.class);
    private final OperationRequestMapper requests = mock(OperationRequestMapper.class);
    private final IncentiveService incentives = mock(IncentiveService.class);
    private final VocabularySubmissionService service = new VocabularySubmissionService(
            operations, words, reviews, wrongs, records, reflection, completion, requests, incentives);
    private final PlanTask task = new PlanTask();

    @BeforeEach
    void setup() {
        task.setId(91L); task.setStudentId("student-a"); task.setTaskType("VOCABULARY"); task.setTaskTitle("背单词");
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(new OperationRequest(), false));
        when(completion.requireOpen(91L, "student-a", "VOCABULARY")).thenReturn(task);
        Word word = new Word(); word.setId(1L); word.setWord("inspect"); word.setTranslation("检查");
        when(words.selectById(1L)).thenReturn(word);
        OperationRequest issued = new OperationRequest(); issued.setStatus("COMPLETED");
        issued.setResultJson(JSON.toJSONString(List.of(word)));
        when(requests.select(any())).thenReturn(issued);
        when(records.insert(any())).thenReturn(1);
    }

    private VocabularyReviewDTO answer(long id) {
        VocabularyReviewDTO.Item item = new VocabularyReviewDTO.Item(); item.setWordId(id); item.setQuality(5);
        VocabularyReviewDTO dto = new VocabularyReviewDTO(); dto.setRequestId("review-once"); dto.setTaskId(91L);
        dto.setCompleted(true); dto.setDuration(1); dto.setResults(List.of(item)); return dto;
    }

    @Test
    void savesSelfAssessmentWithoutAbilityScoresAndCompletesTheOwnedTask() {
        var result = service.submit("student-a", answer(1));
        assertEquals(1, result.get("processed"));
        verify(reviews).recordResult("student-a", 1L, 5);
        verify(requests).select(argThat(key -> "student-a".equals(key.getStudentId())
                && "VOCAB_TASK_ISSUE".equals(key.getScope()) && "91".equals(key.getRequestId())));
        verify(records).insert(argThat(record -> record.getScore() == null && record.getCorrectCount() == null
                && Long.valueOf(91).equals(record.getTaskId()) && record.getAiFeedback().contains("不更新六维能力评分")));
        verify(completion).complete(eq(task), any(LearningRecord.class));
        verifyNoInteractions(reflection, incentives, wrongs);
    }

    @Test
    void rejectsWordsOutsideTheIssuedTaskBeforeWritingAnything() {
        assertThrows(IllegalArgumentException.class, () -> service.submit("student-a", answer(2)));
        verifyNoInteractions(words, reviews, wrongs, records);
        verify(completion, never()).complete(any(), any());
        verify(operations, never()).complete(any(), anyString());
    }

    @Test
    void rejectsForeignTaskBeforeWritingAnything() {
        when(completion.requireOpen(91L, "student-a", "VOCABULARY")).thenThrow(new ResourceNotFoundException("任务不存在"));
        assertThrows(ResourceNotFoundException.class, () -> service.submit("student-a", answer(1)));
        verifyNoInteractions(requests, words, reviews, wrongs, records);
    }

    @Test
    void replayDoesNotAdvanceSchedulingOrCompleteTheTaskAgain() {
        OperationRequest saved = new OperationRequest(); saved.setResultJson("{\"processed\":1,\"replayed\":false}");
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(saved, true));
        assertEquals(true, service.submit("student-a", answer(1)).get("replayed"));
        verifyNoInteractions(completion, requests, words, reviews, wrongs, records, reflection, incentives);
    }

    @Test
    void duplicateWordsAndPartialTaskSubmissionsAreRejected() {
        VocabularyReviewDTO duplicate = answer(1);
        duplicate.setResults(List.of(duplicate.getResults().get(0), duplicate.getResults().get(0)));
        assertThrows(IllegalArgumentException.class, () -> service.submit("student-a", duplicate));
        VocabularyReviewDTO partial = answer(1); partial.setCompleted(false);
        assertThrows(IllegalArgumentException.class, () -> service.submit("student-a", partial));
        verifyNoInteractions(reviews, wrongs, records, completion);
    }

    @Test
    void persistenceFailureCannotMarkTheTaskOrLedgerComplete() {
        when(records.insert(any())).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.submit("student-a", answer(1)));
        verify(completion, never()).complete(any(), any());
        verify(operations, never()).complete(any(), anyString());
    }
}
