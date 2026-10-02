package demo16.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "题目DTO")
public class QuestionDTO {

    @Schema(description = "题目ID")
    private Long questionId;

    @Schema(description = "题目类型")
    private String questionType;

    @Schema(description = "难度等级1-5")
    private Integer difficulty;

    @Schema(description = "题干")
    private String stem;

    @Schema(description = "选项列表")
    private List<String> options;

    @Schema(description = "知识点")
    private String knowledgePoint;

    @Schema(description = "测试ID（本次测试唯一标识）")
    private String testId;
}