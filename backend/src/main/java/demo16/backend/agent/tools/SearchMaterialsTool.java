package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.service.RAG.RAGService;
import demo16.backend.service.RAG.RetrievalResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：检索学习资料（RAG）。
 *
 * <p>这是 RAG 能力在 Agent 中的入口。检索层本身支持两种模式：
 * 启用 Milvus 时走**向量语义检索**，否则回退到关键词加权检索
 * （见 {@code application.yml} 的 {@code milvus.auto-init}）。
 * 工具层对两种模式无感知，便于后续平滑开启向量检索。
 */
@Slf4j
@Component
public class SearchMaterialsTool implements AgentCapabilityTool {

    /** 单次返回内容的最大字符数，避免把超长原文灌进上下文导致 token 爆炸 */
    private static final int MAX_CONTENT_CHARS = 1200;

    private final RAGService ragService;

    public SearchMaterialsTool(RAGService ragService) {
        this.ragService = ragService;
    }

    @Override
    public String name() {
        return "search_materials";
    }

    @Override
    public String description() {
        return "在题库与学习资料库中检索与学生问题相关的阅读、听力、语法等学习材料。"
                + "当学生问到某个具体语法点、词汇用法、题型技巧，或需要提供练习素材时调用。"
                + "返回的是资料库中的真实材料（带全局引用编号 index），可用于讲解或布置练习；"
                + "在回答中引用这些材料时必须标注对应的 [编号]。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("query", Map.of(
                "type", "string",
                "description", "检索关键词或学生的问题，例如\"定语从句\"\"听力同义替换\"。"));
        props.put("topK", Map.of(
                "type", "integer",
                "description", "返回条数，1-10，不填默认 5。"));
        schema.put("properties", props);
        schema.put("required", List.of("query"));
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();

        String query = arguments.get("query") == null ? null : String.valueOf(arguments.get("query"));
        if (query == null || query.isBlank()) {
            result.put("error", "缺少检索关键词 query");
            return result;
        }

        int topK = clamp(toInt(arguments.get("topK"), 5), 1, 10);

        RetrievalResult retrieval;
        try {
            retrieval = ragService.retrieveWithTrace(query, topK);
        } catch (Exception e) {
            log.error("检索学习资料失败：{}", e.getMessage(), e);
            result.put("error", "检索失败：" + e.getMessage());
            return result;
        }

        result.put("degradationReason", retrieval.getDegradationReason());
        List<LearningMaterial> materials = retrieval.getMaterials();
        if (materials == null || materials.isEmpty()) {
            result.put("found", 0);
            result.put("mode", retrieval.getMode());
            result.put("message", "资料库中未找到与该关键词匹配的材料，可换一个更具体的说法再试。");
            return result;
        }

        // 引用编号在同一轮 Agent 运行内全局递增，保证模型回复中的 [n] 与最终引用列表一致
        int offset = context == null ? 0 : context.nextCitationOffset(materials.size());

        List<Map<String, Object>> items = new ArrayList<>();
        int index = offset;
        for (LearningMaterial m : materials) {
            if (m == null) {
                continue;
            }
            index++;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("index", index);
            item.put("id", m.getId());
            item.put("title", m.getTitle());
            item.put("type", m.getMaterialType());
            item.put("topic", m.getTopic());
            item.put("difficulty", m.getDifficulty());
            item.put("source", m.getSource());
            item.put("sourceUrl", demo16.backend.util.SourceLinks.safeHttp(m.getSourceUrl()));
            item.put("audioUrl", m.getAudioUrl());
            item.put("content", truncate(m.getContent()));
            item.put("snippet", truncate(m.getContent()));
            items.add(item);
        }

        result.put("found", items.size());
        result.put("mode", retrieval.getMode());
        result.put("items", items);
        result.put("citationHint", "以上资料编号 index 在本次回答内全局唯一。"
                + "引用某条资料时，请在对应句末标注 [编号]（如 [1]）；"
                + "没有检索到的资料不得编造来源或编号。");
        return result;
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= MAX_CONTENT_CHARS
                ? trimmed
                : trimmed.substring(0, MAX_CONTENT_CHARS) + "…（内容已截断）";
    }

    /** 引用摘录截断（比给模型看的 content 更短，用于前端来源卡片） */
    private String truncateSnippet(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= 250 ? trimmed : trimmed.substring(0, 250) + "…";
    }

    private int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private int toInt(Object v, int defaultValue) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        if (v instanceof String) {
            try {
                return Integer.parseInt((String) v);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
}
