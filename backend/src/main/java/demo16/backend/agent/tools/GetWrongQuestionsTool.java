package demo16.backend.agent.tools;

import com.alibaba.fastjson2.JSON;
import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.service.wrong.WrongQuestionService;
import demo16.backend.util.KnowledgeNodeMatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：查询学生错题本。
 *
 * <p>让 agent 能答出「你在这个知识点还有 N 道错题」并针对性安排重练——
 * 错题本是记忆闭环的长期资产，与掌握度同源（同一套知识点匹配逻辑）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GetWrongQuestionsTool implements AgentCapabilityTool {

    private final WrongQuestionService wrongQuestionService;
    private final KnowledgeGraphMapper kgMapper;

    @Override
    public String name() {
        return "get_wrong_questions";
    }

    @Override
    public String description() {
        return "查询学生错题本中的未解决错题。"
                + "当学生询问「我有哪些错题」「这道题之前错过吗」"
                + "或需要结合历史错误安排复习时调用。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("knowledgePoint", Map.of(
                "type", "string",
                "description", "按知识点过滤（如\"虚拟语气\"）。省略则返回全部未解决错题。"));
        props.put("limit", Map.of(
                "type", "integer",
                "description", "返回条数上限，默认 8。"));
        props.put("studentId", Map.of(
                "type", "string",
                "description", "学生ID。无需填写，服务端会自动注入当前登录学生。"));
        schema.put("properties", props);
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();
        String studentId = context == null ? null : context.getStudentId();
        if (studentId == null || studentId.isBlank()) {
            result.put("error", "缺少学生身份");
            return result;
        }
        int limit = arguments.get("limit") instanceof Number n
                ? Math.max(1, Math.min(n.intValue(), 20)) : 8;
        String knowledgeHint = arguments.get("knowledgePoint") == null
                ? null : String.valueOf(arguments.get("knowledgePoint"));

        List<WrongQuestion> items;
        String matchedName = null;
        if (knowledgeHint != null && !knowledgeHint.isBlank()) {
            List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(kgMapper.selectAll(), List.of(knowledgeHint));
            if (matched.isEmpty()) {
                result.put("items", List.of());
                result.put("total", 0);
                result.put("message", "没有匹配到知识点「" + knowledgeHint + "」的错题");
                return result;
            }
            matchedName = matched.get(0).getKnowledgeName();
            items = wrongQuestionService.unresolvedByKnowledge(studentId, matched.get(0).getKnowledgeId(), limit);
        } else {
            items = wrongQuestionService.listByStudent(studentId, WrongQuestion.STATUS_UNRESOLVED, null, limit);
        }

        List<Map<String, Object>> simplified = new ArrayList<>();
        for (WrongQuestion wq : items) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("stem", wq.getStem());
            item.put("userAnswer", wq.getUserAnswer());
            item.put("correctAnswer", wq.getCorrectAnswer());
            item.put("knowledgeName", wq.getKnowledgeName());
            item.put("wrongCount", wq.getWrongCount());
            simplified.add(item);
        }
        result.put("items", simplified);
        result.put("total", simplified.size());
        if (matchedName != null) {
            result.put("knowledgeName", matchedName);
        }
        return result;
    }
}
