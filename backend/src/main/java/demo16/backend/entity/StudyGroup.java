package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class StudyGroup {
    private Long id;
    private String name;
    private String description;
    private String creatorId;
    private String inviteCode;
    private Integer maxMembers;
    private Integer currentMembers;
    private Long totalPoints;
    private Integer groupStreak;
    private Boolean allStudiedToday;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}