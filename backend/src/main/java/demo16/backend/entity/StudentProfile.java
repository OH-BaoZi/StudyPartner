package demo16.backend.entity;

import lombok.AllArgsConstructor; 
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
//学生资料
public class StudentProfile {
    private Long id;
    private String studentId;
    private String examType;
    private Integer targetScore;
    private LocalDate deadline;
    private Integer vocabularyScore;
    private Integer grammarScore;
    private Integer readingScore;
    private Integer listeningScore;
    private Integer writingScore;
    private Integer speakingScore;
    private Integer vocabularyCount;
    private Integer dailyMinutes;
    private Integer weeklyDays;
    private String weaknesses; // JSON类型
    private String strengths; // JSON类型
    private String learningStyle;
    private String profileJson; // JSON类型
    private Boolean isActive;
    private LocalDateTime diagnosedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
