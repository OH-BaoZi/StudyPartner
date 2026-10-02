package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 反馈表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Feedback {
    private Long id;
    private String studentId;
    private Long recordId;
    private String feedbackType; // PLAN/SYSTEM/SUGGESTION/QUESTION
    private Integer rating; // 1-5星
    private String content;
    private LocalDateTime createdAt;
}