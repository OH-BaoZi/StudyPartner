package demo16.backend.dto;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

@Data
public class GeneratePlanDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;
    private String targetExam;      // CET4/CET6/IELTS/TOEFL
    private Integer targetScore;    // 目标分数
    private String deadline;        // 截止日期
    private String description;     // 自定义描述（可选）

    /**
     * 手动拖拽编排的每日任务时间表（Overview 构建器保存时传入）
     * 存在时后端直接保存该时间表，不再调用 AI 生成
     */
    private List<Map<String, Object>> schedule;
}
