package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class StudentPoints {
    private Long id;
    private String studentId;
    private Integer totalPoints;
    private Integer currentStreak;
    private Integer maxStreak;
    private LocalDate lastStudyDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}