package demo16.backend.agent.tools;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.service.AI.AIService;
import demo16.backend.util.JsonTolerance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：针对学生薄弱点生成练习题。
 *
 * <p>让 Agent 能真正"布置作业"，而不只是给建议。题目难度与考点
 * 依据学生画像与请求的知识点生成，形成「诊断 → 出题 → 批改 → 反思」闭环。
 *
 * <p>本工具**只生成题目，不返回答案给用户** —— 答案单独返回，由上层决定
 * 是否展示（引导式教学下应先让学生作答）。
 */
@Slf4j
@Component
public class GenerateQuestionsTool implements AgentCapabilityTool {

    private static final int MAX_QUESTIONS = 10;

    private final AIService aiService;

    public GenerateQuestionsTool(AIService aiService) {
        this.aiService = aiService;
    }

    @Override
    public String name() {
        return "generate_questions";
    }

    @Override
    public String description() {
        return "针对指定知识点生成英语练习题（四六级常见题型：词汇、语法、阅读、听力理解）。"
                + "当学生说\"给我出几道题\"\"我想练一下定语从句\"\"做点练习\"时调用。"
                + "生成结果包含题干、选项与正确答案；回复学生时**不要直接给出正确答案**，"
                + "应先引导学生作答（除非学生明确要求直接看答案）。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("topic", Map.of(
                "type", "string",
                "description", "知识点或考点，例如\"定语从句\"\"虚拟语气\"\"听力同义替换\"。留空则针对学生最薄弱的环节出题。"));
        props.put("count", Map.of(
                "type", "integer",
                "description", "题目数量，1-10，默认 3。"));
        props.put("difficulty", Map.of(
                "type", "string",
                "enum", List.of("easy", "medium", "hard"),
                "description", "难度，默认 medium。"));
        props.put("studentId", Map.of(
                "type", "string",
                "description", "学生ID。无需填写，服务端会自动注入当前登录学生。"));
        schema.put("properties", props);
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();

        String topic = arguments.get("topic") == null ? null : String.valueOf(arguments.get("topic"));
        int count = clamp(toInt(arguments.get("count"), 3), 1, MAX_QUESTIONS);
        String difficulty = normalizeDifficulty(arguments.get("difficulty"));

        String studentId = context == null ? null : context.getStudentId();

        String prompt = buildPrompt(topic, count, difficulty);
        // Agent 工具运行在异步线程（SSE 路径），必须显式传 studentId 才能注入学情
        Map<String, Object> aiResponse = aiService.callChatAPI(studentId, "generate_questions", prompt);

        if (aiResponse == null || !Boolean.TRUE.equals(aiResponse.get("success"))) {
            result.put("error", "生成练习题失败，请稍后重试");
            return result;
        }

        Object content = aiResponse.get("content");
        if (content == null) {
            result.put("error", "AI 未返回题目内容");
            return result;
        }

        JSONArray questions = parseQuestions(String.valueOf(content));
        if (questions == null || questions.isEmpty()) {
            // 解析失败时把原文交回模型，由模型自行整理，而不是直接报错
            result.put("parsed", false);
            result.put("rawContent", String.valueOf(content));
            result.put("instruction", "题目为原始文本，请整理成题目列表后引导学生作答。");
            return result;
        }

        result.put("parsed", true);
        result.put("topic", topic == null || topic.isBlank() ? "薄弱环节" : topic);
        result.put("difficulty", difficulty);
        result.put("count", questions.size());
        result.put("questions", questions);
        result.put("instruction", "请引导学生作答，不要直接给出正确答案。");

        // 记忆闭环：登记「题目→知识点(+难度)」，批改工具按题干匹配后加权回写掌握度
        if (context != null) {
            context.setQuizGenerated(true);
            Integer difficultyLevel = difficultyLevel(difficulty);
            for (int i = 0; i < questions.size(); i++) {
                JSONObject q = questions.getJSONObject(i);
                if (q == null) continue;
                String knowledgePoint = q.getString("knowledgePoint");
                if (knowledgePoint == null || knowledgePoint.isBlank()) {
                    knowledgePoint = topic;
                }
                context.registerQuestionKnowledge(q.getString("stem"), knowledgePoint, difficultyLevel);
            }
        }
        return result;
    }

    /** easy/medium/hard → 数字难度 2/3/4（SM-2 式加权用），未知按 3 */
    private Integer difficultyLevel(String difficulty) {
        return switch (difficulty == null ? "" : difficulty) {
            case "easy" -> 2;
            case "hard" -> 4;
            default -> 3;
        };
    }

    /** 解析模型返回的题目 JSON；容错处理 markdown 代码块包裹 */
    private JSONArray parseQuestions(String content) {
        String cleaned = JsonTolerance.stripFences(content);
        try {
            // 优先尝试整体是数组
            if (cleaned.startsWith("[")) {
                return JSON.parseArray(cleaned);
            }
            // 其次尝试对象里含数组字段
            JSONObject obj = JSON.parseObject(cleaned);
            if (obj != null) {
                for (String key : new String[]{"questions", "items", "data", "list"}) {
                    JSONArray arr = obj.getJSONArray(key);
                    if (arr != null && !arr.isEmpty()) {
                        return arr;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析题目 JSON 失败：{}", e.getMessage());
        }
        return null;
    }

    private String buildPrompt(String topic, int count, String difficulty) {
        StringBuilder p = new StringBuilder();
        p.append("你是一名四六级英语命题老师。请生成 ").append(count)
                .append(" 道练习题，难度：").append(difficultyLabel(difficulty)).append("。\n\n");

        if (topic != null && !topic.isBlank()) {
            p.append("【指定考点】").append(topic).append("\n\n");
        }

        // 学生学情（备考类型/薄弱项/掌握度）由 callChatAPI 统一注入，这里保留出题特化指令
        p.append("【出题要求】\n")
                .append("- 结合学生学情上下文，优先考查其薄弱项和掌握度最低的知识点\n")
                .append("- 题目难度贴合学生水平，不要超出其备考阶段\n\n");

        p.append("【输出要求】\n")
                .append("严格返回 JSON 对象，不要任何解释文字；顶层 questions 字段是题目数组，格式如下：\n")
                .append("{\"questions\":[\n")
                .append("  {\n")
                .append("    \"id\": 1,\n")
                .append("    \"type\": \"单选\",\n")
                .append("    \"stem\": \"题干内容\",\n")
                .append("    \"options\": [\"A. 选项1\", \"B. 选项2\", \"C. 选项3\", \"D. 选项4\"],\n")
                .append("    \"answer\": \"A\",\n")
                .append("    \"explanation\": \"简要解析\",\n")
                .append("    \"knowledgePoint\": \"考查的知识点名称\"\n")
                .append("  }\n")
                .append("]}\n");
        return p.toString();
    }

    private String difficultyLabel(String d) {
        switch (d) {
            case "easy":
                return "简单（基础巩固）";
            case "hard":
                return "困难（冲刺高分）";
            default:
                return "中等（常规练习）";
        }
    }

    private String normalizeDifficulty(Object v) {
        String d = v == null ? "" : String.valueOf(v).toLowerCase();
        if ("easy".equals(d) || "hard".equals(d)) {
            return d;
        }
        return "medium";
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
