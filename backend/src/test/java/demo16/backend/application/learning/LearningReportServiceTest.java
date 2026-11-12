package demo16.backend.application.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.client.AiModelClient;
import demo16.backend.common.ContentSafetyService;
import demo16.backend.dto.LearningReportDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.StudentDiagnosisHistory;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.StudentDiagnosisHistoryMapper;
import demo16.backend.util.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearningReportServiceTest {
    private final LearningRecordMapper records = mock(LearningRecordMapper.class);
    private final StudentDiagnosisHistoryMapper history = mock(StudentDiagnosisHistoryMapper.class);
    private final AiModelClient ai = mock(AiModelClient.class);
    private final ContentSafetyService safety = mock(ContentSafetyService.class);
    private final RedisUtil redis = mock(RedisUtil.class);
    private final LocalDateTime now = LocalDateTime.parse("2026-11-12T15:00:00");
    private LearningReportService service;

    @BeforeEach
    void setup() {
        Clock clock = Clock.fixed(now.atZone(ZoneId.of("Asia/Shanghai")).toInstant(), ZoneId.of("Asia/Shanghai"));
        service = new LearningReportService(records, history, ai, safety, redis, clock);
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of());
        when(history.selectForReport(anyString(), any(), any())).thenReturn(List.of());
        when(safety.sanitizeOutput(anyString())).thenReturn(ContentSafetyService.CheckResult.pass());
    }

    @Test
    void dayUsesShanghaiMidnightAndDoesNotIncludeYesterdayFutureOrForeignRecords() {
        LearningRecord midnight = record(1, now.toLocalDate().atStartOfDay(), 0);
        LearningRecord yesterday = record(2, now.toLocalDate().atStartOfDay().minusNanos(1), 90);
        LearningRecord future = record(3, now.plusSeconds(1), 90);
        LearningRecord foreign = record(4, now, 100);
        foreign.setStudentId("another-student");
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(yesterday, midnight, future, foreign));
        LearningReportDTO report = service.getReport("student", ReportPeriod.DAY, false);
        verify(records).selectForReport("student", now.toLocalDate().atStartOfDay(), now);
        verify(history).selectForReport("student", now.toLocalDate().atStartOfDay(), now);
        assertEquals(1, report.getStatistics().getRecordCount());
        assertEquals(0, report.getStatistics().getAverageScore());
        assertEquals(1, report.getStatistics().getScoredCount());
        assertEquals(List.of(1L), report.getEvidence().stream().map(LearningReportDTO.Evidence::getRecordId).toList());
        assertEquals("2026-11-12", report.getStartDate());
        assertEquals(1, report.getActivity().size());
    }

    @Test
    void weekIncludesSevenCalendarDaysAndBothChartsAndTextUseThatWindow() {
        LocalDateTime firstDay = now.toLocalDate().minusDays(6).atStartOfDay();
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(
                record(1, firstDay.minusNanos(1), 100), record(2, firstDay, 40), record(3, now, 80)));
        when(history.selectForReport(anyString(), any(), any())).thenReturn(List.of(
                snapshot(1, firstDay.minusSeconds(1), "student"), snapshot(2, firstDay, "student"),
                snapshot(3, now, "student"), snapshot(4, now, "other")));
        LearningReportDTO report = service.getReport("student", ReportPeriod.WEEK, false);
        assertEquals("2026-11-06", report.getStartDate());
        assertEquals(2, report.getStatistics().getRecordCount());
        assertEquals(60, report.getStatistics().getAverageScore());
        assertEquals(2, report.getStatistics().getStudyDays());
        assertEquals(7, report.getActivity().size());
        assertEquals(2, report.getActivity().stream().mapToInt(LearningReportDTO.Activity::getCount).sum());
        assertEquals(List.of(2L, 3L), report.getDiagnosisHistory().stream().map(item -> item.getId()).toList());
        assertTrue(section(report, "nextSteps").contains("下一周"));
    }

    @Test
    void overallStatisticsCoverMoreThanThirtyRecordsAndKeepTrueFirstSnapshot() {
        when(records.selectForReport(anyString(), any(), any())).thenReturn(IntStream.range(0, 60)
                .mapToObj(index -> record(index + 1, now.minusDays(60 - index), index)).toList());
        when(history.selectForReport(anyString(), any(), any())).thenReturn(List.of(
                snapshot(1, now.minusYears(1), "student"), snapshot(2, now, "student")));
        LearningReportDTO report = service.getReport("student", ReportPeriod.ALL, false);
        verify(records).selectForReport("student", null, now);
        assertEquals(60, report.getStatistics().getRecordCount());
        assertEquals(60, report.getStatistics().getScoredCount());
        assertEquals(30, report.getStatistics().getAverageScore());
        assertEquals(600, report.getStatistics().getDurationMinutes());
        assertEquals("2025-11-12", report.getStartDate());
        assertEquals(1L, report.getDiagnosisHistory().get(0).getId());
        assertEquals(60, report.getActivity().stream().mapToInt(LearningReportDTO.Activity::getCount).sum());
        assertTrue(section(report, "nextSteps").contains("下一阶段"));
        assertTrue(report.getEvidence().size() <= 12);
    }

    @Test
    void missingScoreAndInvalidCountsAreUnknownRatherThanZeroPerformance() {
        LearningRecord item = record(1, now, null);
        item.setCorrectCount(6);
        item.setTotalCount(5);
        item.setWeakPoints("not-json");
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(item));
        LearningReportDTO report = service.getReport("student", ReportPeriod.DAY, false);
        assertNull(report.getStatistics().getAverageScore());
        assertNull(report.getStatistics().getAccuracyRate());
        assertNull(report.getEvidence().get(0).getCorrectCount());
        assertTrue(section(report, "performance").contains("尚无有效评分"));
        assertTrue(section(report, "problems").contains("暂不能确定"));
        assertTrue(section(report, "engagement").contains("暂无足够依据"));
    }

    @Test
    void zeroCorrectAnswersCountAndDuplicateWeakPointsOnlyCountOncePerRecord() {
        LearningRecord item = record(1, now, 0);
        item.setCorrectCount(0);
        item.setTotalCount(5);
        item.setWeakPoints("[\"关系词选择\",\"关系词选择\"]");
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(item));
        LearningReportDTO report = service.getReport("student", ReportPeriod.DAY, false);
        assertEquals(0, report.getStatistics().getAccuracyRate());
        assertTrue(section(report, "problems").contains("在 1 次练习"));
        assertEquals(List.of("关系词选择"), report.getEvidence().get(0).getWeakPoints());
    }

    @Test
    void noPracticeDoesNotCallModelOrInferWeakAbilityFromMissingData() {
        LearningReportDTO report = service.getReport("student", ReportPeriod.WEEK, true);
        assertEquals("DATA", report.getMode());
        assertNull(report.getStatistics().getAverageScore());
        assertTrue(report.getSummary().contains("暂无学习练习记录"));
        assertTrue(section(report, "problems").contains("不推断"));
        verifyNoInteractions(ai, redis);
    }

    @Test
    void aiFailurePreservesFactReportAndDoesNotCacheAnEmptyAnswer() {
        practice();
        when(ai.chat(anyList(), isNull(), isNull(), anyDouble(), eq(true))).thenReturn(AiModelClient.AiModelResponse.failure("unavailable"));
        LearningReportDTO report = service.getReport("student", ReportPeriod.DAY, true);
        assertEquals("DATA", report.getMode());
        assertTrue(report.getNotice().contains("已保留"));
        assertTrue(section(report, "problems").contains("关系词选择"));
        verify(redis, never()).set(anyString(), any(), anyLong(), any());
    }

    @Test
    void validAnalysisUsesRealEvidenceAndIsReusedUntilPracticeChanges() {
        practice();
        String valid = analysis("先判断从句缺少的句子成分，再检查关系词。", 1);
        Map<String, Object> cache = new HashMap<>();
        when(redis.get(anyString())).thenAnswer(call -> cache.get(call.getArgument(0)));
        doAnswer(call -> { cache.put(call.getArgument(0), call.getArgument(1)); return null; })
                .when(redis).set(anyString(), any(), eq(6L), eq(TimeUnit.HOURS));
        when(ai.chat(anyList(), isNull(), isNull(), anyDouble(), eq(true))).thenReturn(response(valid));
        LearningReportDTO generated = service.getReport("student", ReportPeriod.DAY, true);
        assertEquals("AI", generated.getMode());
        assertTrue(section(generated, "problems").contains("先判断从句"));
        assertEquals("AI", service.getReport("student", ReportPeriod.DAY, false).getMode());
        verify(ai, times(1)).chat(anyList(), isNull(), isNull(), anyDouble(), eq(true));
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(record(1, now, 50), record(2, now, 80)));
        assertEquals("DATA", service.getReport("student", ReportPeriod.DAY, false).getMode());
    }

    @Test
    void unsupportedNumbersForeignEvidenceAndBrokenCacheDoNotReplaceData() {
        practice();
        when(redis.get(anyString())).thenReturn("{\"problems\":[]}");
        for (String invalid : List.of(analysis("成绩提高了20分", 1), analysis("先复盘原题。", 999), "not-json")) {
            when(ai.chat(anyList(), isNull(), isNull(), anyDouble(), eq(true))).thenReturn(response(invalid));
            LearningReportDTO report = service.getReport("student", ReportPeriod.DAY, true);
            assertEquals("DATA", report.getMode());
            assertFalse(section(report, "problems").contains("20分"));
        }
    }

    @Test
    void safetyBlockedOutputIsNotDisplayedAndRedisFailureStillAllowsFacts() {
        practice();
        when(redis.get(anyString())).thenThrow(new IllegalStateException("offline"));
        String content = "异常的内部输出";
        when(safety.sanitizeOutput(content)).thenReturn(ContentSafetyService.CheckResult.block("blocked", "SENSITIVE_OUTPUT"));
        when(ai.chat(anyList(), isNull(), isNull(), anyDouble(), eq(true))).thenReturn(response(analysis(content, 1)));
        LearningReportDTO report = service.getReport("student", ReportPeriod.WEEK, true);
        assertEquals("DATA", report.getMode());
        assertFalse(section(report, "problems").contains(content));
    }

    private void practice() {
        LearningRecord record = record(1, now, 50);
        record.setWeakPoints("[\"关系词选择\"]");
        when(records.selectForReport(anyString(), any(), any())).thenReturn(List.of(record));
    }
    private LearningRecord record(long id, LocalDateTime at, Integer score) {
        LearningRecord record = new LearningRecord();
        record.setId(id); record.setStudentId("student"); record.setTaskType("GRAMMAR");
        record.setScore(score); record.setDuration(10); record.setCreatedAt(at);
        return record;
    }
    private StudentDiagnosisHistory snapshot(long id, LocalDateTime at, String student) {
        StudentDiagnosisHistory result = new StudentDiagnosisHistory();
        result.setId(id); result.setStudentId(student); result.setDiagnosedAt(at); result.setGrammarScore(50);
        return result;
    }
    private String section(LearningReportDTO report, String key) {
        return report.getSections().stream().filter(item -> item.getKey().equals(key)).findFirst().orElseThrow().getContent();
    }
    private String analysis(String content, long id) {
        return JSON.toJSONString(Map.of("problems", Map.of("content", content, "evidenceIds", List.of(id)),
                "nextSteps", Map.of("content", "先复盘错题，再用新题核对相同错因。", "evidenceIds", List.of(id))));
    }
    private AiModelClient.AiModelResponse response(String content) {
        return new AiModelClient.AiModelResponse(true, "stop", content, Map.of(), List.of(), false, null);
    }
}
