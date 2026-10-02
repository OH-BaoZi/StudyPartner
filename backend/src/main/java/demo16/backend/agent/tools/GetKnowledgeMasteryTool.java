package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.service.KnowledgeGraphService;
import demo16.backend.service.KnowledgeMasteryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 工具：查询学生各知识点的掌握度。
 *
 * <p>与画像的六维分数不同，本工具给出的是**细粒度知识点**层面的掌握情况，
 * 让 Agent 能精确指出"你在定语从句上只有 30% 掌握度"这类结论，
 * 而不是笼统地说"语法弱"。
 */
@Slf4j
@Component
public class GetKnowledgeMasteryTool implements AgentCapabilityTool {

    private final KnowledgeMasteryService masteryService;
    private final KnowledgeGraphService knowledgeGraphService;

    public GetKnowledgeMasteryTool(KnowledgeMasteryService masteryService,
                                   KnowledgeGraphService knowledgeGraphService) {
        this.masteryService = masteryService;
        this.knowledgeGraphService = knowledgeGraphService;
    }

    @Override
    public String name() {
        return "get_knowledge_mastery";
    }

    @Override
    public String description() {
        return "查询当前学生在各个具体知识点上的掌握度百分比（0-100），并标明最薄弱的知识点。"
                + "当需要精确定位学生的薄弱环节、推荐优先复习的知识点，或解释\"为什么这类题总错\"时调用。"
                + "若只需要六维总体分数，请改用 get_student_profile。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("limit", Map.of(
                "type", "integer",
                "description", "最多返回多少个知识点。不填默认 10。"));
        props.put("onlyWeak", Map.of(
                "type", "boolean",
                "description", "是否只返回掌握度低于 60% 的薄弱知识点。不填默认 false。"));
        props.put("studentId", Map.of(
                "type", "string",
                "description", "学生ID。无需填写，服务端会自动注入当前登录学生。"));
        schema.put("properties", props);
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        String studentId = context == null ? null : context.getStudentId();
        Map<String, Object> result = new LinkedHashMap<>();

        if (studentId == null || studentId.isBlank()) {
            result.put("error", "缺少学生身份，无法查询掌握度");
            return result;
        }

        int limit = toInt(arguments.get("limit"), 10);
        boolean onlyWeak = Boolean.TRUE.equals(arguments.get("onlyWeak"));

        List<StudentKnowledgeMastery> list = masteryService.getMasteryList(studentId);
        if (list == null || list.isEmpty()) {
            result.put("hasData", false);
            result.put("message", "该学生暂无知识点掌握度记录。需要通过做题或诊断累积数据。");
            return result;
        }

        List<StudentKnowledgeMastery> filtered = list.stream()
                .filter(m -> m != null && m.getMasteryLevel() != null)
                .filter(m -> !onlyWeak || m.getMasteryLevel() < 60)
                .sorted(Comparator.comparingInt(StudentKnowledgeMastery::getMasteryLevel))
                .limit(Math.max(1, limit))
                .collect(Collectors.toList());

        List<Map<String, Object>> items = new ArrayList<>();
        for (StudentKnowledgeMastery m : filtered) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("knowledgeName", resolveName(m.getKnowledgeId()));
            item.put("masteryLevel", m.getMasteryLevel());
            item.put("attemptCount", m.getAttemptCount());
            item.put("correctCount", m.getCorrectCount());
            item.put("status", statusOf(m.getMasteryLevel()));
            items.add(item);
        }

        result.put("hasData", true);
        result.put("totalTracked", list.size());
        result.put("returned", items.size());
        result.put("items", items);
        return result;
    }

    private String statusOf(int level) {
        if (level >= 80) return "已掌握";
        if (level >= 60) return "基本掌握";
        if (level >= 40) return "薄弱";
        return "严重薄弱";
    }

    /** 知识点ID → 可读名称；查询失败时退回ID，保证工具不因关联数据缺失而失败 */
    private String resolveName(String knowledgeId) {
        if (knowledgeId == null || knowledgeId.isBlank()) {
            return "未命名知识点";
        }
        try {
            KnowledgeGraph node = knowledgeGraphService.getByKnowledgeId(knowledgeId);
            if (node != null && node.getKnowledgeName() != null && !node.getKnowledgeName().isBlank()) {
                return node.getKnowledgeName();
            }
        } catch (Exception e) {
            log.debug("查询知识点名称失败，knowledgeId={}：{}", knowledgeId, e.getMessage());
        }
        return knowledgeId;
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
