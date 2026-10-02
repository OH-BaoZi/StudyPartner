package demo16.backend.dto;

import lombok.Data;

@Data
public class AdjustPlanDTO {
    // ==================== 通用字段 ====================

    /**
     * 调整方式：AI（AI 智能调整）或 USER（用户自定义调整）
     * 默认为 AI
     */
    private String mode = "AI";

    /**
     * 调整原因
     */
    private String reason;

    // ==================== AI 调整模式字段 ====================

    /**
     * 用户反馈（如“我上周听为很差”、“作业太多完成不了”）
     * AI 调整模式下使用
     */
    private String feedback;

    /**
     * 困难点（如“虚拟语气”、“定语从句”）
     * AI 调整模式下使用
     */
    private String difficulties;

    /**
     * 时间调整（如“每天只有15分钟”、“增加到1小时”）
     * AI 调整模式下使用
     */
    private String timeAdjustment;

    // ==================== 用户自定义调整模式字段 ====================

    /**
     * 调整内容（JSON格式或文本）
     * 用户自定义调整模式下使用
     */
    private String adjustments;
}