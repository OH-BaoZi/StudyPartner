package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class PointRecord {
    private Long id;
    private String studentId;
    private Integer points;
    private String reason;
    private String reasonType;   // TASK / STREAK / GROUP / CHECKIN / BONUS
    private String taskType;
    private Long taskId;
    private LocalDateTime createdAt;
}