package demo16.backend.dto;

import lombok.Data;

/** 经用户核对的录入内容，仍不是可信判分依据。 */
@Data
public class WrongQuestionDraftDTO {
    private String requestId;
    private String stem;
    private Object options;
    private String userAnswer;
    private String correctAnswer;
    private String analysis;
    private String knowledgePoint;
    private Integer difficulty;
}
