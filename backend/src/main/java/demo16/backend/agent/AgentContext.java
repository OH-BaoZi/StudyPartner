package demo16.backend.agent;

import demo16.backend.dto.MasteryDeltaDTO;
import lombok.Data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 一次 Agent 运行的上下文。
 *
 * <p><b>安全要点</b>：{@code studentId} 等身份信息由**服务端从会话/令牌解析后写入**，
 * 绝不采用大模型在工具参数里提供的值。工具实现必须只读这里的取值，
 * 否则模型被提示词注入后可越权查询其他学生的数据。
 */
@Data
public class AgentContext {

    /** 当前学生ID（服务端可信来源） */
    private String studentId;

    /** 会话ID */
    private String sessionId;

    /** 本次运行可信的学情记忆摘要，由服务端生成后注入 Prompt。 */
    private String learningMemory;

    private boolean writeAuthorized;
    private String requestId;
    private final long startedNanos = System.nanoTime();
    private final List<Long> modelCallMs = new ArrayList<>();
    private final List<Long> decisionCallMs = new ArrayList<>();
    private long firstVisibleTokenMs = -1;
    public void recordModelCall(long milliseconds) { modelCallMs.add(milliseconds); }
    public void recordDecisionCall(long milliseconds) { decisionCallMs.add(milliseconds); }
    public void markFirstToken() { if (firstVisibleTokenMs < 0) firstVisibleTokenMs = elapsedMs(); }
    public long elapsedMs() { return (System.nanoTime() - startedNanos) / 1_000_000; }
    public Map<String, Object> timings() {
        return Map.of("modelCalls", modelCallMs.size(), "modelCallMs", List.copyOf(modelCallMs),
                "decisionCallMs", List.copyOf(decisionCallMs),
                "toolMs", invocations.stream().mapToLong(ToolInvocation::getCostMs).sum(),
                "firstVisibleTokenMs", firstVisibleTokenMs, "totalMs", elapsedMs());
    }


    /** 最大工具调用轮次，防止死循环与 token 爆炸 */
    private int maxRounds = 5;

    /** 已执行的工具调用轨迹，用于前端展示"AI 正在做什么" */
    private final List<ToolInvocation> invocations = new ArrayList<>();

    /**
     * 引用编号计数器：同一轮 Agent 运行内多次 search_materials 的编号连续递增，
     * 保证模型回复中的 [n] 与最终 citations 列表一一对应，不串号。
     */
    private final AtomicInteger citationCounter = new AtomicInteger(0);

    public AgentContext() {
    }

    public AgentContext(String studentId, String sessionId) {
        this.studentId = studentId;
        this.sessionId = sessionId;
    }

    /** 分配 count 个引用编号，返回分配前的起始偏移（编号 = 偏移 + 1 起） */
    public int nextCitationOffset(int count) {
        return citationCounter.getAndAdd(Math.max(0, count));
    }

    /** 当前已分配的引用编号总数 */
    public int citationCount() {
        return citationCounter.get();
    }

    /**
     * 会话级「题目→知识点」登记表：出题工具按题干写入（题干归一化为键），
     * 仅用于教学上下文，不落库，也不能作为可信题目、答案或正式判分依据。
     */
    private final Map<String, String> questionKnowledgeMap = new ConcurrentHashMap<>();

    /** 题目→难度（1-5）登记：与上表同键，仅供教学参考 */
    private final Map<String, Integer> questionDifficultyMap = new ConcurrentHashMap<>();

    /** 本次运行是否发生过出题交互；该标记本身不触发画像写入 */
    private boolean quizGenerated;

    /** 保留批改交互标记的兼容性；正式写入须另有可信结果，参考反馈不设置此标记 */
    private boolean quizEvaluated;

    /**
     * 本次运行中批改回写产生的掌握度变化（含更新前值），随 done 事件返回前端
     * 渲染「掌握度变化」卡片。仅本次运行内存态。
     */
    private final List<MasteryDeltaDTO> masteryDeltas = new ArrayList<>();

    /** 批改回写成功后登记一条掌握度变化 */
    public void registerMasteryDelta(MasteryDeltaDTO delta) {
        if (delta != null) {
            masteryDeltas.add(delta);
        }
    }

    public List<MasteryDeltaDTO> getMasteryDeltas() {
        return Collections.unmodifiableList(masteryDeltas);
    }

    /** 出题成功后登记题目对应的知识点（knowledgePoint 缺失时通常传考点主题） */
    public void registerQuestionKnowledge(String stem, String knowledgePoint) {
        registerQuestionKnowledge(stem, knowledgePoint, null);
    }

    /** 同上，并登记题目难度（1-5），供批改后按难度加权更新掌握度 */
    public void registerQuestionKnowledge(String stem, String knowledgePoint, Integer difficulty) {
        if (stem == null || stem.isBlank() || knowledgePoint == null || knowledgePoint.isBlank()) {
            return;
        }
        questionKnowledgeMap.put(normalizeStem(stem), knowledgePoint.trim());
        if (difficulty != null && difficulty >= 1 && difficulty <= 5) {
            questionDifficultyMap.put(normalizeStem(stem), difficulty);
        }
    }

    /** 按题干匹配已登记的题目难度（同 findKnowledgeByStem 的匹配规则）；找不到返回 null */
    public Integer findDifficultyByStem(String stem) {
        if (stem == null || stem.isBlank() || questionDifficultyMap.isEmpty()) {
            return null;
        }
        String key = normalizeStem(stem);
        Integer exact = questionDifficultyMap.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, Integer> entry : questionDifficultyMap.entrySet()) {
            if (!entry.getKey().isEmpty()
                    && (key.contains(entry.getKey()) || entry.getKey().contains(key))) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 按题干匹配已登记的知识点；先精确匹配归一化键，再做包含匹配。找不到返回 null */
    public String findKnowledgeByStem(String stem) {
        if (stem == null || stem.isBlank() || questionKnowledgeMap.isEmpty()) {
            return null;
        }
        String key = normalizeStem(stem);
        String exact = questionKnowledgeMap.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, String> entry : questionKnowledgeMap.entrySet()) {
            if (!entry.getKey().isEmpty()
                    && (key.contains(entry.getKey()) || entry.getKey().contains(key))) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 归一化：去空白/中英文标点并转小写，容忍模型转述题干时的差异 */
    private static String normalizeStem(String text) {
        return text == null ? ""
                : text.toLowerCase().replaceAll("[\\s\\p{Punct}\\u3000-\\u303F\\uFF00-\\uFFEF]+", "");
    }

    public boolean canWrite() {
        return writeAuthorized;
    }


    public void record(String toolName, long costMs, boolean success, String summary) {
        invocations.add(new ToolInvocation(toolName, costMs, success, summary));
    }

    /** 给最近一次工具调用补充过程详情（如检索关键词、模式、引用列表） */
    public void attachDetailToLastInvocation(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty() || invocations.isEmpty()) {
            return;
        }
        invocations.get(invocations.size() - 1).setDetail(detail);
    }

    public List<ToolInvocation> getInvocations() {
        return Collections.unmodifiableList(invocations);
    }

    /** 本轮已用轮次 */
    public int usedRounds() {
        return invocations.size();
    }

    /** 单次工具调用记录 */
    @Data
    public static class ToolInvocation {
        private final String tool;
        private final long costMs;
        private final boolean success;
        private final String summary;

        /** 过程详情（可选）：search_materials 记录 query/检索模式/命中数/引用列表 */
        private Map<String, Object> detail;

        public ToolInvocation(String tool, long costMs, boolean success, String summary) {
            this.tool = tool;
            this.costMs = costMs;
            this.success = success;
            this.summary = summary;
        }
    }
}
