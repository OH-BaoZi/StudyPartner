package demo16.backend.service;

import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.LearningPlan;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.service.impl.PlanServiceImpl;
import demo16.backend.service.plan.DailyPlanAllocator;
import demo16.backend.service.plan.PlanContentValidator;
import demo16.backend.service.plan.PlanUpdateService;
import com.alibaba.fastjson2.JSON;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlanRegenerationSafetyTest {
    private final PlanServiceImpl service = new PlanServiceImpl();
    private final StudentProfileService profiles = mock(StudentProfileService.class);
    private final AIService ai = mock(AIService.class);
    private final LearningPlanMapper plans = mock(LearningPlanMapper.class);
    private final LearningPlanCacheService planCache = mock(LearningPlanCacheService.class);
    private final PlanUpdateService updates = mock(PlanUpdateService.class);
    private final demo16.backend.mapper.PlanTaskMapper tasks = mock(demo16.backend.mapper.PlanTaskMapper.class);

    @BeforeEach
    void setup() {
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student");
        when(profiles.getLatestByStudentId("student")).thenReturn(profile);
        ReflectionTestUtils.setField(service, "studentProfileService", profiles);
        ReflectionTestUtils.setField(service, "aIService", ai);
        ReflectionTestUtils.setField(service, "learningPlanMapper", plans);
        ReflectionTestUtils.setField(service, "learningPlanCacheService", planCache);
        ReflectionTestUtils.setField(service, "reflectionValidator", new LearningReflectionValidator());
        ReflectionTestUtils.setField(service, "planValidator", new PlanContentValidator());
        ReflectionTestUtils.setField(service, "dailyPlanAllocator", new DailyPlanAllocator());
        ReflectionTestUtils.setField(service, "planUpdates", updates);
        ReflectionTestUtils.setField(service, "planTasks", tasks);
        ReflectionTestUtils.setField(service, "learningWorkflowStateService", mock(LearningWorkflowStateService.class));
    }

    @Test void claimedProgressIsRecomputedFromPersistedTasksAndSkippedTasksAreExcluded() {
        when(plans.selectDetailByIdAndStudentId(7L,"student")).thenReturn(new LearningPlan());
        var done=new demo16.backend.entity.PlanTask();done.setStatus("COMPLETED");
        var pending=new demo16.backend.entity.PlanTask();pending.setStatus("PENDING");
        var skipped=new demo16.backend.entity.PlanTask();skipped.setStatus("SKIPPED");
        when(tasks.selectByPlanId(7L)).thenReturn(List.of(done,pending,skipped));
        when(plans.updatePlanProgressOwned(7L,"student",50)).thenReturn(1);
        service.updatePlanProgress(7L,"student",100);
        verify(plans).updatePlanProgressOwned(7L,"student",50);
        verify(planCache).evictLearningPlan("student");
    }

    @Test
    void invalidCandidateDoesNotDeactivateCurrentPlanOrInvalidateCache() {
        when(ai.createLearningPlans(any(), any())).thenReturn(Map.of());
        assertThrows(IllegalStateException.class,
                () -> service.regeneratePlan("student", new GeneratePlanDTO()));
        verifyNoInteractions(plans, planCache);
    }

    @Test
    void failedModelRequestDoesNotDeactivateCurrentPlanOrInvalidateCache() {
        when(ai.createLearningPlans(any(), any())).thenThrow(new IllegalStateException("simulated timeout"));
        assertThrows(IllegalStateException.class,
                () -> service.regeneratePlan("student", new GeneratePlanDTO()));
        verifyNoInteractions(plans, planCache);
    }

    @Test
    void generationUsesLatestPersistedSixDimensionsAndSavesAllOfTodaysAllocation() {
        StudentProfile latest = new StudentProfile();
        latest.setStudentId("student"); latest.setVocabularyScore(92); latest.setGrammarScore(35);
        latest.setReadingScore(70); latest.setListeningScore(64); latest.setWritingScore(83); latest.setSpeakingScore(0);
        when(profiles.getLatestByStudentId("student")).thenReturn(latest);
        when(ai.createLearningPlans(same(latest), any())).thenReturn(Map.of("planName", "最新计划", "weeklyPlans",
                List.of(Map.of("week", 1, "tasks", List.of(Map.of("day", "周一", "type", "READING", "detail", "阅读训练", "duration", 20))))));
        when(updates.replaceActive(any(), eq(false))).thenAnswer(call -> call.getArgument(0));
        GeneratePlanDTO request = new GeneratePlanDTO(); request.setStudentId("student");

        var saved = service.generatePlan(request);

        var data = JSON.parseObject(saved.getPlanJson());
        var week = data.getJSONArray("weeklyPlans").getJSONObject(0);
        String day = List.of("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                .get(java.time.LocalDate.now().getDayOfWeek().getValue() - 1);
        var today = week.getJSONArray("tasks").toJavaList(com.alibaba.fastjson2.JSONObject.class).stream()
                .filter(task -> day.equals(task.getString("day"))).toList();
        assertEquals(6, today.stream().map(task -> task.getString("type")).distinct().count());
        assertEquals(2, today.stream().filter(task -> "GRAMMAR".equals(task.getString("type"))).count());
        assertEquals(2, today.stream().filter(task -> "SPEAKING".equals(task.getString("type"))).count());
        verify(profiles, never()).getByStudentId(anyString());
        verify(updates).replaceActive(same(saved), eq(false));
    }

    @Test
    void malformedTasksCannotReplaceActivePlanEvenIfTheTopLevelReflectionPasses() {
        when(ai.createLearningPlans(any(), any())).thenReturn(Map.of("planName", "无效计划", "weeklyPlans",
                List.of(Map.of("week", 1, "tasks", List.of(Map.of("day", "周一", "type", "UNKNOWN", "detail", "无效训练", "duration", 20))))));
        GeneratePlanDTO request = new GeneratePlanDTO(); request.setStudentId("student");
        assertThrows(IllegalArgumentException.class, () -> service.generatePlan(request));
        verifyNoInteractions(updates, plans, planCache);
    }
}
