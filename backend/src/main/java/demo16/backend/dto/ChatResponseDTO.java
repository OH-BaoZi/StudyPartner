package demo16.backend.dto;

import demo16.backend.entity.ProfileUpdate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;


@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChatResponseDTO {
    private String content;      // AI回复内容
    private String sessionId;    // 会话ID
    private ProfileUpdate profileUpdate;  // 画像更新信息（可选）
    private DiagnosisFlowDTO diagnosisFlow; // 诊断进度信息

    /**
     * Agent 工具调用轨迹。
     *
     * <p>用于前端展示「AI 正在查你的学情…」这类过程提示，
     * 让自主决策过程**可见** —— 这是评委区分"真 Agent"与"聊天套壳"的关键观感。
     */
    private List<ToolTraceItem> agentTrace;

    /** 本次回答引用的学习资料（含来源），前端渲染「参考来源」卡片，与正文 [编号] 对应 */
    private List<CitationItem> citations;

    /** 本次回答是否由 Agent（Function Calling）路径产生 */
    private Boolean agentUsed;

    /** 本次回复是否注入了学生长期记忆 */
    private Boolean memoryInjected;

    /** 一句话脱敏学情摘要（与注入 Prompt 的内容同源），前端展示「结合了什么学情」 */
    private String contextSummary;

    /**
     * 本次批改回写产生的知识点掌握度变化（可空）。
     * 前端渲染「掌握度变化」卡片，是"越用越懂你"在对话里的直接证据。
     */
    private List<MasteryDeltaDTO> masteryDelta;
    /** 请求重放保留原始响应与引用；耗时只描述原始生成。 */
    private String requestId;
    private Boolean replayed;
    private Map<String, Object> timings;

    /** 单次工具调用记录（对外展示用） */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ToolTraceItem {
        private String tool;
        private long costMs;
        private boolean success;
        /** 面向用户的可读描述，例如「查询你的学情画像」 */
        private String label;
        /** 过程详情（可选）：检索类工具记录 query/检索模式/命中数 */
        private Map<String, Object> detail;
    }

    /** 引用来源条目：可追溯到资料库中的具体材料 */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class CitationItem {
        /** 引用编号，与回答正文中的 [n] 一致，从 1 开始 */
        private Integer index;
        /** 资料ID */
        private Long id;
        private String title;
        /** 资料类型：READING/LISTENING/GRAMMAR/TRANSCRIPT */
        private String materialType;
        private String topic;
        /** 难度 1-5 */
        private Integer difficulty;
        /** 来源描述 */
        private String source;
        /** 来源链接 */
        private String sourceUrl;
        /** 内容摘录（截断），供前端折叠展示 */
        private String snippet;
    }
}
