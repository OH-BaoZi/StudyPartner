package demo16.backend.dto;

import demo16.backend.vo.diagnosis.DiagnosisHistoryVO;
import lombok.Data;

import java.util.List;

@Data
public class LearningReportDTO {
    private String period;
    private String title;
    private String startDate;
    private String endDate;
    private String generatedAt;
    private String mode = "DATA";
    private String notice;
    private String analysisReason;
    private String summary;
    private Statistics statistics;
    private List<Section> sections;
    private List<Evidence> evidence;
    private List<Activity> activity;
    private List<DiagnosisHistoryVO> diagnosisHistory;

    @Data
    public static class Statistics {
        private int recordCount;
        private int scoredCount;
        private Integer averageScore;
        private int durationMinutes;
        private int studyDays;
        private int correctCount;
        private int totalCount;
        private Integer accuracyRate;
        private List<TypeStatistics> types;
    }

    @Data
    public static class TypeStatistics {
        private String taskType;
        private String label;
        private int count;
        private Integer averageScore;
    }

    @Data
    public static class Section {
        private String key;
        private String title;
        private String content;
        private List<Long> evidenceIds;

        public Section(String key, String title, String content, List<Long> evidenceIds) {
            this.key = key;
            this.title = title;
            this.content = content;
            this.evidenceIds = evidenceIds;
        }
    }

    @Data
    public static class Evidence {
        private Long recordId;
        private String taskType;
        private String label;
        private String recordedAt;
        private Integer score;
        private Integer correctCount;
        private Integer totalCount;
        private List<String> weakPoints;
        private String feedback;
    }

    @Data
    public static class Activity {
        private String date;
        private int count;
    }
}
