package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 计划任务明细表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PlanTask {
    private Long id;
    private Long planId;
    private String studentId;
    private String taskType; // VOCABULARY/LISTENING/SPEAKING/READING/GRAMMAR
    private String taskTitle;
    private String taskDesc;
    private String taskData; // JSON类型
    private Integer weekNumber;
    private Integer dayNumber;
    private Integer estimatedMinutes;
    private Integer priority; // 0普通 1高
    private String status; // PENDING/IN_PROGRESS/COMPLETED/SKIPPED
    private Integer score; // 0-100
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}