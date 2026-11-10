package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDateTime;

/** 服务端签发的不可变练习快照；答案只用于服务端判分。 */
@Data
public class WrongQuestionPractice {
    private String id;
    private String studentId;
    private Long wrongQuestionId;
    private String kind;
    private Long sourceQuestionId;
    private String stem;
    private String options;
    private String correctAnswer;
    private String analysis;
    private String knowledgeId;
    private String knowledgeName;
    private Integer difficulty;
    private LocalDateTime expiresAt;
    private LocalDateTime submittedAt;
    private String userAnswer;
    private String resultJson;
}
