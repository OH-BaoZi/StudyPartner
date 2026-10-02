package demo16.backend.vo.learning;

import demo16.backend.entity.LearningRecord;
import lombok.Data;

@Data
public class LearningRecordVO {
    private Long id;
    private String studentId;
    private Long taskId;
    private String taskType;
    private String content;
    private Integer score;
    private Integer duration;
    private Integer correctCount;
    private Integer totalCount;
    private String weakPoints;
    private String errorDetails;
    private String aiFeedback;
    private String sentimentScore;
    private String createdAt;

    public static LearningRecordVO from(LearningRecord source) {
        if (source == null) return null;
        LearningRecordVO target = new LearningRecordVO();
        target.id = source.getId();
        target.studentId = source.getStudentId();
        target.taskId = source.getTaskId();
        target.taskType = source.getTaskType();
        target.content = source.getContent();
        target.score = source.getScore();
        target.duration = source.getDuration();
        target.correctCount = source.getCorrectCount();
        target.totalCount = source.getTotalCount();
        target.weakPoints = source.getWeakPoints();
        target.errorDetails = source.getErrorDetails();
        target.aiFeedback = source.getAiFeedback();
        target.sentimentScore = source.getSentimentScore() == null ? null : source.getSentimentScore().toString();
        target.createdAt = source.getCreatedAt() == null ? null : source.getCreatedAt().toString();
        return target;
    }
}
