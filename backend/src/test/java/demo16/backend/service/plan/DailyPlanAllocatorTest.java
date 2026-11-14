package demo16.backend.service.plan;

import demo16.backend.entity.StudentProfile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DailyPlanAllocatorTest {
    private final DailyPlanAllocator allocator = new DailyPlanAllocator();
    private final LocalDate friday = LocalDate.of(2026, 11, 13);

    @Test
    void coversTodayAndAddsOneTaskPerWeakDimensionWithLessTimeForStrengths() {
        StudentProfile profile = profile();
        List<DailyPlanAllocator.Allocation> tasks = allocator.allocations(profile);
        Map<String, List<DailyPlanAllocator.Allocation>> grouped = tasks.stream()
                .collect(Collectors.groupingBy(DailyPlanAllocator.Allocation::type));

        assertEquals(6, grouped.size());
        assertEquals(8, tasks.size());
        assertEquals(2, grouped.get("GRAMMAR").size());
        assertEquals(2, grouped.get("LISTENING").size());
        assertEquals(1, grouped.get("VOCABULARY").size());
        assertEquals(1, grouped.get("SPEAKING").size());
        assertEquals("未评估", grouped.get("SPEAKING").get(0).level());
        assertEquals(90, tasks.stream().mapToInt(DailyPlanAllocator.Allocation::duration).sum());
        assertTrue(minutes(grouped.get("GRAMMAR")) > minutes(grouped.get("READING")));
        assertTrue(minutes(grouped.get("READING")) > minutes(grouped.get("VOCABULARY")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void repairsMissingDimensionsAndTodayWithoutChangingOtherDaysOrInput() {
        Map<String, Object> monday = Map.of("day", "周一", "type", "READING", "detail", "原有阅读材料", "duration", 20);
        Map<String, Object> grammar = Map.of("day", "周五", "type", "GRAMMAR", "detail", "完成语法训练（虚拟语气）", "duration", 20);
        Map<String, Object> candidate = Map.of("planName", "新计划", "weeklyPlans",
                List.of(Map.of("week", 1, "tasks", List.of(monday, grammar))));

        Map<String, Object> plan = allocator.allocateToday(candidate, profile(), friday);
        new PlanContentValidator().validate(plan);
        List<Map<String, Object>> tasks = (List<Map<String, Object>>) ((List<Map<String, Object>>) plan.get("weeklyPlans")).get(0).get("tasks");
        assertEquals(monday, tasks.get(0));
        List<Map<String, Object>> today = tasks.stream().filter(task -> "周五".equals(task.get("day"))).toList();
        assertEquals(8, today.size());
        assertEquals(6, today.stream().map(task -> task.get("type")).distinct().count());
        assertEquals(90, today.stream().mapToInt(task -> ((Number) task.get("duration")).intValue()).sum());
        assertTrue(today.stream().anyMatch(task -> "完成语法训练（虚拟语气）".equals(task.get("detail"))));
        assertEquals(2, today.stream().filter(task -> "GRAMMAR".equals(task.get("type"))).map(task -> task.get("detail")).distinct().count());
        assertEquals(2, ((List<?>) ((Map<?, ?>) ((List<?>) candidate.get("weeklyPlans")).get(0)).get("tasks")).size());
    }

    @Test
    void freshAssessmentReversesTrainingPrioritiesAndZeroIsDifferentFromUnknown() {
        StudentProfile profile = profile();
        profile.setVocabularyScore(0);
        profile.setGrammarScore(92);
        List<DailyPlanAllocator.Allocation> tasks = allocator.allocations(profile);
        assertEquals(2, tasks.stream().filter(task -> task.type().equals("VOCABULARY")).count());
        assertEquals(1, tasks.stream().filter(task -> task.type().equals("GRAMMAR")).count());
        assertEquals(1, tasks.stream().filter(task -> task.type().equals("SPEAKING")).count());
        assertTrue(allocator.promptRequirements(profile, friday).contains("2026-11-13（周五）"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void suppliesWeekOneOnSundayAndTreatsTranslationAsWritingCoverage() {
        var translation = Map.of("day", "周天", "type", "TRANSLATION", "detail", "完成翻译训练（校园短文）", "duration", 10);
        var result = allocator.allocateToday(Map.of("planName", "周日计划", "weeklyPlans",
                List.of(Map.of("week", 1, "tasks", List.of(translation)))), new StudentProfile(), friday.plusDays(2));
        var tasks = (List<Map<String, Object>>) ((List<Map<String, Object>>) result.get("weeklyPlans")).get(0).get("tasks");
        assertEquals(6, tasks.size());
        assertTrue(tasks.stream().allMatch(task -> "周日".equals(task.get("day"))));
        assertTrue(tasks.stream().anyMatch(task -> "TRANSLATION".equals(task.get("type"))));
        new PlanContentValidator().validate(result);

        var missingToday = allocator.allocateToday(Map.of("planName", "补全今天", "weeklyPlans",
                List.of(Map.of("week", 2, "tasks", List.of(translation)))), new StudentProfile(), friday);
        new PlanContentValidator().validate(missingToday);
        assertEquals(1, ((Number) ((List<Map<String, Object>>) missingToday.get("weeklyPlans")).get(0).get("week")).intValue());
    }

    @Test
    void shortAndLongDailyBudgetsKeepEveryTaskWithinBusinessLimits() {
        for (int budget : List.of(1, 30, 1440, 5000)) {
            StudentProfile profile = profile();
            profile.setDailyMinutes(budget);
            var tasks = allocator.allocations(profile);
            assertTrue(tasks.stream().allMatch(task -> task.duration() >= 1 && task.duration() <= 240));
            assertEquals(Math.max(tasks.size(), Math.min(budget, 1440)), minutes(tasks));
        }
    }

    private int minutes(List<DailyPlanAllocator.Allocation> tasks) {
        return tasks.stream().mapToInt(DailyPlanAllocator.Allocation::duration).sum();
    }

    private StudentProfile profile() {
        StudentProfile profile = new StudentProfile();
        profile.setVocabularyScore(90); profile.setGrammarScore(35); profile.setReadingScore(70);
        profile.setListeningScore(50); profile.setWritingScore(85); profile.setDailyMinutes(90);
        return profile;
    }
}
