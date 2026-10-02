package demo16.backend.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class LearningStatsDTO {
    private int totalTasks;
    private int completedTasks;
    private int completionRate;        // 0-100
    private int averageScore;          // 0-100
    private int totalDurationMinutes;
    private int todayTasks;
    private int streakDays;            // 连续学习天数
    private List<TypeStats> typeBreakdown;
    private List<WeeklyStats> weeklyTrend;
    private List<DailyStats> last7Days;

    @Data
    public static class TypeStats {
        private String taskType;       // VOCABULARY/LISTENING/SPEAKING/READING/GRAMMAR/WRITING
        private String label;          // 中文名
        private int count;
        private int avgScore;
        private int totalDuration;
    }

    @Data
    public static class WeeklyStats {
        private String week;
        private int taskCount;
        private int avgScore;
    }

    @Data
    public static class DailyStats {
        private String date;
        private int taskCount;
        private int totalDuration;
    }
}