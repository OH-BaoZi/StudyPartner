package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * SM-2 单词间隔复习调度记录（每学生每单词一条）。
 * 算法见 {@link demo16.backend.util.SrsScheduler}。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class StudentWordReview {

    private Long id;
    private String studentId;
    private Long wordId;
    /** SM-2 难度系数，1.3 起，默认 2.5 */
    private Double easeFactor;
    /** 当前间隔天数 */
    private Integer intervalDays;
    /** 连续记住次数（q<3 归零） */
    private Integer reps;
    /** 累计遗忘次数 */
    private Integer lapses;
    /** 下次到期时间 */
    private LocalDateTime dueAt;
    /** 上次质量分 0-5 */
    private Integer lastQuality;
    private LocalDateTime lastReviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
