package demo16.backend.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学情诊断历史（每次诊断留痕，student_profile 只保留最新）
 */
@Data
public class StudentDiagnosisHistory {
    private Long id;
    private String studentId;
    private String source;              // FILE / EXAM / CHAT
    private String examType;
    private Integer targetScore;
    private Integer vocabularyScore;
    private Integer grammarScore;
    private Integer readingScore;
    private Integer listeningScore;
    private Integer writingScore;
    private Integer speakingScore;
    private String weaknesses;          // JSON 数组
    private String strengths;           // JSON 数组
    private LocalDateTime diagnosedAt;
    private LocalDateTime createdAt;
}
