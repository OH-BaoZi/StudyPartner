package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class StudyGroupMember {
    private Long id;
    private Long groupId;
    private String studentId;
    private Integer contributionPoints;
    private Boolean studiedToday;
    private LocalDate lastStudyDate;
    private LocalDateTime joinedAt;
}