package demo16.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "提交测试DTO")
public class SubmitTestDTO {

    @Schema(description = "学生ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String studentId;

    @Schema(description = "测试ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String testId;

    @Schema(description = "考试类型")
    private String examType;

    @Schema(description = "答案列表")
    private List<AnswerItem> answers;

    @Schema(description = "耗时（分钟）")
    private Integer duration;

    @Schema(description = "听力测试答案")
    private List<Map<String, Object>> listeningAnswers;

    @Schema(description = "口语录音识别文本，随整份测试提交后统一评价")
    private List<SpeakingAnswerItem> speakingAnswers;

    @Schema(description = "旧版口语评价引用，兼容已有客户端")
    private List<Map<String, Object>> speakingResults;

    @Data
    @NoArgsConstructor
    @Schema(description = "口语识别作答，不包含客户端分数或题目标准文本")
    public static class SpeakingAnswerItem {
        private Integer promptId;
        private String recognizedText;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Schema(description = "答案项")
    public static class AnswerItem {
        @Schema(description = "题目ID")
        private Long questionId;

        @Schema(description = "学生答案")
        private String studentAnswer;
    }
}
