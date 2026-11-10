package demo16.backend.dto;

import lombok.Data;

/** 旧版传入的题干、答案、解析和难度不参与判分。 */
@Data
public class RepracticeSubmitDTO {
    private String practiceId;
    private String userAnswer;
}
