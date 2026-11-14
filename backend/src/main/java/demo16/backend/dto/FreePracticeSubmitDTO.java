package demo16.backend.dto;

import lombok.Data;
import java.util.List;

/** 标准答案和题目内容只能从服务端已发放的快照取得。 */
@Data
public class FreePracticeSubmitDTO {
    private String practiceId;
    private List<String> answers;
    private Integer duration;
}
