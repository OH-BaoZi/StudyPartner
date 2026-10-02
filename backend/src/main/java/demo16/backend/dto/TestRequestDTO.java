package demo16.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "测试请求DTO")
public class TestRequestDTO {

    @Schema(description = "学生ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String studentId;

    @Schema(description = "题目数量,默认25道")
    private Integer questionCount;

    @Schema(description = "题目类型")
    private String questionType;

    @Schema(description = "考试类型: CET4/CET6/IELTS/TOEFL", requiredMode = Schema.RequiredMode.REQUIRED)
    private String examType;
    
}
