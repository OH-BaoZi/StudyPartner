package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.agent.FunctionDispatcher;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.StartTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.Word;
import demo16.backend.function.VocabularyTool;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.mapper.WordMapper;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.impl.LearningServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VocabularyTaskFlowTest {
    private final LearningPlanMapper plans = mock(LearningPlanMapper.class);
    private final PlanTaskMapper tasks = mock(PlanTaskMapper.class);
    private final FunctionDispatcher dispatcher = mock(FunctionDispatcher.class);
    private final VocabularySubmissionService vocabulary = mock(VocabularySubmissionService.class);
    private final FreePracticeService practices = mock(FreePracticeService.class);
    private final OperationRequestService operations = mock(OperationRequestService.class);
    private final StudentProfileService profiles = mock(StudentProfileService.class);
    private final LearningServiceImpl service = new LearningServiceImpl(plans, tasks);
    private final PlanTask task = new PlanTask();
    private final StartTaskDTO start = new StartTaskDTO();
    private final OperationRequest request = new OperationRequest();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "functionDispatcher", dispatcher);
        ReflectionTestUtils.setField(service, "vocabularySubmissions", vocabulary);
        ReflectionTestUtils.setField(service, "freePractices", practices);
        ReflectionTestUtils.setField(service, "operations", operations);
        ReflectionTestUtils.setField(service, "studentProfileService", profiles);
        task.setId(91L); task.setPlanId(19L); task.setStudentId("student-a");
        task.setTaskType("VOCABULARY"); task.setTaskTitle("词根词缀与词汇识别"); task.setStatus("PENDING");
        start.setTaskId(task.getId()); start.setStudentId(task.getStudentId());
        LearningPlan plan = new LearningPlan(); plan.setIsActive(true);
        when(plans.selectDetailByIdAndStudentId(19L, "student-a")).thenReturn(plan);
        when(tasks.selectOwnedForUpdate(91L, "student-a")).thenReturn(task);
        when(tasks.updateTaskStatusOwned(91L, "student-a", "IN_PROGRESS", null)).thenReturn(1);
        when(operations.claim("student-a", "TASK_START", "91", "91", false))
                .thenReturn(new OperationRequestService.Claim(request, false));
        when(vocabulary.issueTask(eq("student-a"), eq(91L), anyList())).thenAnswer(call -> call.getArgument(2));
    }

    private Word word(long id) {
        Word word = new Word(); word.setId(id); word.setWord("inspect"); word.setTranslation("检查"); return word;
    }

    private TaskResultDTO cards() {
        TaskResultDTO result = new TaskResultDTO(); result.setMaterial(List.of(word(1))); return result;
    }

    @Test
    void preparesWordCardsFromTheVocabularyBankEvenForSpecializedTaskTitles() {
        WordMapper words = mock(WordMapper.class);
        VocabularyTool tool = new VocabularyTool();
        ReflectionTestUtils.setField(tool, "wordMapper", words);
        StudentProfile profile = new StudentProfile(); profile.setExamType("CET6");
        when(words.selectRandomByCategory("CET6", 10)).thenReturn(List.of(word(1)));
        TaskResultDTO result = tool.prepare(task, profile);
        assertEquals(List.of(word(1)), result.getMaterial());
        assertNull(result.getQuestions());
        assertTrue(result.getInstruction().contains("不计能力分"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"vocab", " VOCAB ", ""})
    void scheduleCategoryDoesNotOverrideTheStudentsWordBank(String category) {
        WordMapper words = mock(WordMapper.class);
        VocabularyTool tool = new VocabularyTool();
        ReflectionTestUtils.setField(tool, "wordMapper", words);
        StudentProfile profile = new StudentProfile(); profile.setExamType("CET6");
        task.setTaskData(JSON.toJSONString(Map.of("category", category, "count", 12)));
        when(words.selectRandomByCategory("CET6", 12)).thenReturn(List.of(word(1)));

        TaskResultDTO result = tool.prepare(task, profile);

        assertEquals(List.of(word(1)), result.getMaterial());
        verify(words).selectRandomByCategory("CET6", 12);
    }

    @Test
    void normalizesAnExplicitWordBankCategory() {
        WordMapper words = mock(WordMapper.class);
        VocabularyTool tool = new VocabularyTool();
        ReflectionTestUtils.setField(tool, "wordMapper", words);
        StudentProfile profile = new StudentProfile(); profile.setExamType("CET6");
        task.setTaskData("{\"category\":\" cet4 \",\"count\":10}");
        when(words.selectRandomByCategory("CET4", 10)).thenReturn(List.of(word(1)));

        TaskResultDTO result = tool.prepare(task, profile);

        assertEquals(List.of(word(1)), result.getMaterial());
        verify(words).selectRandomByCategory("CET4", 10);
    }

    @Test
    void respectsServerWordCountAndCategoryWithinTheSubmissionLimit() {
        WordMapper words = mock(WordMapper.class);
        VocabularyTool tool = new VocabularyTool();
        ReflectionTestUtils.setField(tool, "wordMapper", words);
        task.setTaskData("{\"category\":\"CET4\",\"count\":500}");
        tool.prepare(task, null);
        verify(words).selectRandomByCategory("CET4", 100);
    }

    @Test
    void startRegistersTheExactWordsForReviewSubmission() {
        when(dispatcher.dispatchPrepare(task, null)).thenReturn(cards());
        TaskResultDTO result = service.startTask(start);
        verify(vocabulary).issueTask("student-a", 91L, List.of(word(1)));
        assertEquals(List.of(word(1)), result.getMaterial());
        assertNull(result.getQuestions()); assertNull(result.getPracticeId());
        verifyNoInteractions(practices);
        verify(operations).complete(eq(request), anyString());
    }

    @Test
    void preparesTasksUsingTheLatestProfileEvenWhenTheLatestScoreIsZero() {
        StudentProfile latest = new StudentProfile(); latest.setStudentId("student-a"); latest.setVocabularyScore(0);
        when(profiles.getLatestByStudentId("student-a")).thenReturn(latest);
        when(dispatcher.dispatchPrepare(task, latest)).thenReturn(cards());

        service.startTask(start);

        verify(dispatcher).dispatchPrepare(task, latest);
        verify(profiles, never()).getByStudentId(anyString());
    }

    @Test
    void convertsCachedObjectiveTasksToCardsWithoutReusingTheQuiz() {
        TaskResultDTO oldQuiz = new TaskResultDTO(); oldQuiz.setMaterial(Map.of("mode", "RECOGNITION"));
        oldQuiz.setQuestions(List.of(Map.of("questionId", 1, "stem", "旧测验"))); oldQuiz.setPracticeId("old-quiz");
        request.setResultJson(JSON.toJSONString(oldQuiz));
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(request, true));
        when(dispatcher.dispatchPrepare(task, null)).thenReturn(cards());
        TaskResultDTO result = service.startTask(start);
        assertEquals(List.of(word(1)), result.getMaterial());
        assertNull(result.getQuestions()); assertNull(result.getPracticeId());
        verify(vocabulary).issueTask("student-a", 91L, List.of(word(1)));
        verify(operations).complete(eq(request), anyString());
    }

    @Test
    void replaysExistingCardsWithTheSameWordsAndRepairsTheIssueLedger() {
        request.setResultJson(JSON.toJSONString(cards()));
        when(operations.claim(anyString(), anyString(), anyString(), anyString(), eq(false)))
                .thenReturn(new OperationRequestService.Claim(request, true));
        TaskResultDTO result = service.startTask(start);
        assertEquals(List.of(word(1)), result.getMaterial());
        verify(vocabulary).issueTask("student-a", 91L, List.of(word(1)));
        verifyNoInteractions(dispatcher, practices);
    }

    @Test
    void foreignTaskCannotIssueAnyWords() {
        when(tasks.selectOwnedForUpdate(91L, "student-a")).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.startTask(start));
        verifyNoInteractions(dispatcher, vocabulary, practices);
        verify(operations, never()).complete(any(), anyString());
    }
}
