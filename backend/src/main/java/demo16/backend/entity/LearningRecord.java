package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 学习记录表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LearningRecord {
    private Long id;
    private String studentId;
    private Long taskId;
    private String taskType; // VOCABULARY/LISTENING/SPEAKING/READING/GRAMMAR
    private String content;
    private Integer score; // 0-100
    private Integer duration; // 分钟
    private Integer correctCount;
    private Integer totalCount;
    private String weakPoints; // JSON类型
    private String errorDetails; // JSON类型
    private String aiFeedback;
    private BigDecimal sentimentScore; // 0-1
    private LocalDateTime createdAt;
}