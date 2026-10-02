package demo16.backend.application.learning;

import demo16.backend.dto.LearningStatsDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.application.learning.LearningRecordService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class LearningStatisticsService {
    private final LearningRecordService learningRecordService;

    public LearningStatisticsService(LearningRecordService learningRecordService) {
        this.learningRecordService = learningRecordService;
    }

    public LearningStatsDTO getStudentStats(String studentId) {
        LearningStatsDTO stats = new LearningStatsDTO();
        int total = learningRecordService.countByStudent(studentId);
        stats.setTotalTasks(total);
        List<LearningRecord> recent = learningRecordService.getRecentByStudent(studentId, 30);
        if (recent == null) recent = Collections.emptyList();

        long completed = recent.stream().filter(record -> record.getScore() != null && record.getScore() > 0).count();
        stats.setCompletedTasks((int) completed);
        double average = recent.stream().filter(record -> record.getScore() != null)
                .mapToInt(LearningRecord::getScore).average().orElse(0);
        stats.setAverageScore((int) Math.round(average));
        stats.setCompletionRate(total > 0 ? (int) (completed * 100.0 / total) : 0);
        stats.setTotalDurationMinutes(recent.stream().filter(record -> record.getDuration() != null)
                .mapToInt(LearningRecord::getDuration).sum());

        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
        stats.setTodayTasks((int) recent.stream().filter(record -> record.getCreatedAt() != null
                && record.getCreatedAt().toLocalDate().toString().equals(today)).count());
        stats.setStreakDays(calcStreak(learningRecordService.getDistinctDates(studentId)));
        stats.setTypeBreakdown(buildTypeStats(learningRecordService.statsByType(studentId)));
        stats.setWeeklyTrend(buildWeeklyStats(learningRecordService.statsByWeek(studentId)));
        stats.setLast7Days(buildDailyStats(learningRecordService.statsByDay(studentId)));
        return stats;
    }

    private List<LearningStatsDTO.TypeStats> buildTypeStats(List<Map<String, Object>> rows) {
        if (rows == null) return Collections.emptyList();
        return rows.stream().map(row -> {
            LearningStatsDTO.TypeStats stats = new LearningStatsDTO.TypeStats();
            stats.setTaskType((String) row.get("taskType"));
            stats.setLabel(typeLabel((String) row.get("taskType")));
            stats.setCount(toInt(row.get("count")));
            stats.setAvgScore(toInt(row.get("avgScore")));
            stats.setTotalDuration(toInt(row.get("totalDuration")));
            return stats;
        }).toList();
    }

    private List<LearningStatsDTO.WeeklyStats> buildWeeklyStats(List<Map<String, Object>> rows) {
        if (rows == null) return Collections.emptyList();
        return rows.stream().map(row -> {
            LearningStatsDTO.WeeklyStats stats = new LearningStatsDTO.WeeklyStats();
            stats.setWeek((String) row.get("week"));
            stats.setTaskCount(toInt(row.get("taskCount")));
            stats.setAvgScore(toInt(row.get("avgScore")));
            return stats;
        }).toList();
    }

    private List<LearningStatsDTO.DailyStats> buildDailyStats(List<Map<String, Object>> rows) {
        if (rows == null) return Collections.emptyList();
        return rows.stream().map(row -> {
            LearningStatsDTO.DailyStats stats = new LearningStatsDTO.DailyStats();
            stats.setDate(String.valueOf(row.get("date")));
            stats.setTaskCount(toInt(row.get("taskCount")));
            stats.setTotalDuration(toInt(row.get("totalDuration")));
            return stats;
        }).toList();
    }

    private int calcStreak(List<String> dates) {
        if (dates == null || dates.isEmpty()) return 0;
        int streak = 1;
        LocalDate previous = LocalDate.parse(dates.get(0));
        for (int index = 1; index < dates.size(); index++) {
            LocalDate current = LocalDate.parse(dates.get(index));
            if (!previous.minusDays(1).equals(current)) break;
            streak++;
            previous = current;
        }
        String latest = dates.get(0);
        if (!latest.equals(LocalDate.now().toString()) && !latest.equals(LocalDate.now().minusDays(1).toString())) return 0;
        return streak;
    }

    private int toInt(Object value) {
        if (value == null) return 0;
        if (value instanceof Number number) return number.intValue();
        try { return Integer.parseInt(value.toString()); } catch (Exception ignored) { return 0; }
    }

    private String typeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "VOCABULARY" -> "词汇训练";
            case "LISTENING" -> "听力训练";
            case "SPEAKING" -> "口语训练";
            case "READING" -> "阅读训练";
            case "GRAMMAR" -> "语法训练";
            case "WRITING" -> "写作训练";
            case "TRANSLATION" -> "翻译训练";
            default -> type;
        };
    }
}
