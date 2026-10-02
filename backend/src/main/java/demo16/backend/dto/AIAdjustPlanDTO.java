package demo16.backend.dto;

import lombok.Data;

/**
 * AI 智能调整计划请求 DTO
 * 封装所有 AI 调整需要的参数
 */
@Data
public class AIAdjustPlanDTO {
    /**
     * 调整原因
     */
    private String reason;

    /**
     * 学生反馈
     */
    private String feedback;

    /**
     * 困难点
     */
    private String difficulties;

    /**
     * 时间调整
     */
    private String timeAdjustment;

    /**
     * 当前进度（0-100），可选
     */
    private Integer currentProgress;
}