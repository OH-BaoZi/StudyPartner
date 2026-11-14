package demo16.backend.dto;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

@Data
public class SubmitTaskDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;
    private Long taskId;
    private String practiceId;
    private Integer duration;                       //实际耗时（分钟）
    private Integer correctCount;
    private Integer totalCount;
    private List<Map<String, Object>> answers;      //学生答案
    private String feedback;                        //学生主观反馈
}
