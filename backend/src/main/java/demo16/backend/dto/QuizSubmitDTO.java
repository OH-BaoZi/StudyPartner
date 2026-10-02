package demo16.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class QuizSubmitDTO {
    private String studentId;
    private String sessionId;
    private List<SubmitTestDTO.AnswerItem> answers;
}
