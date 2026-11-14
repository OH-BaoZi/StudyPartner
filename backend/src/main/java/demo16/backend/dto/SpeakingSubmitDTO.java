package demo16.backend.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class SpeakingSubmitDTO {
    private String studentId;
    private String examType;
    private String testId;
    private List<SpeakingAnswer> answers;

    @Data
    public static class SpeakingAnswer {
        private Integer promptId;
        private String promptText;
        private String recognizedText;
    }
}
