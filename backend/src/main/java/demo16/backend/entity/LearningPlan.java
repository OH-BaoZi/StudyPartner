package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习计划表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LearningPlan {
    private Long id;
    private String studentId;
    private String planName;
    private String longTermGoal;
    private String milestones; // JSON类型
    private String planJson; // JSON类型
    private Boolean isActive;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer progress; // 0-100
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}