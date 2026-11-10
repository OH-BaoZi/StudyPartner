package demo16.backend.agent.tools;

import com.alibaba.fastjson2.JSONObject;
import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.service.AI.AIService;
import demo16.backend.util.JsonTolerance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：批改学生作答并给出针对性反馈。
 *
 * <p>题干与参考答案来自对话，尚未绑定服务端可信练习，因此只提供教学反馈。
 * 正式判分、错题和掌握度写入由可信练习提交链路负责。
 */
@Slf4j
@Component
public class EvaluateAnswerTool implements AgentCapabilityTool {

    private final AIService aiService;
    private final PromptContextService promptContextService;

    public EvaluateAnswerTool(AIService aiService,
                              PromptContextService promptContextService) {
        this.aiService = aiService;
        this.promptContextService = promptContextService;
    }

    @Override
    public String name() {
        return "evaluate_answer";
    }

    @Override
    public String description() {
        return "针对对话中的题目提供 AI 参考批改、得分与错因分析，不写入错题、掌握度或学习记录。"
                + "当学生提交了答案（如\"我选B\"\"我的答案是……\"）需要判断对错，"
                + "或需要针对错误给出讲解时调用。"
                + "请说明这是教学参考；需要计入学习记录时，引导学生在正式练习页面提交。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("stem", Map.of(
                "type", "string",
                "description", "题目原文（题干）。"));
        props.put("studentAnswer", Map.of(
                "type", "string",
                "description", "学生的作答内容。"));
        props.put("correctAnswer", Map.of(
                "type", "string",
                "description", "对话提供的参考答案，未经服务端题目记录验证，不是可信判分依据。"));
        props.put("questionType", Map.of(
                "type", "string",
                "description", "题型，例如 单选/填空/翻译/写作。默认为单选。"));
        props.put("knowledgePoint", Map.of(
                "type", "string",
                "description", "本题考查的知识点名称或ID（若已知，如出题时返回的 knowledgePoint）。"
                        + "提供后反馈会结合学生对知识点的掌握度做针对性分析。"));
        props.put("difficulty", Map.of(
                "type", "integer",
                "description", "题目难度 1-5（若已知，如出题时标注的难度）。"
                        + "仅用于教学反馈，不更新知识点掌握度，未知可省略。"));
        props.put("studentId", Map.of(
                "type", "string",
                "description", "学生ID。无需填写，服务端会自动注入当前登录学生。"));
        schema.put("properties", props);
        schema.put("required", List.of("stem", "studentAnswer"));
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("evaluationMode", "AI_FEEDBACK_ONLY");
        result.put("masteryUpdated", false);
        result.put("wrongQuestionRecorded", false);

        String stem = str(arguments.get("stem"));
        String studentAnswer = str(arguments.get("studentAnswer"));

        if (stem == null || stem.isBlank()) {
            result.put("error", "缺少题目内容 stem");
            return result;
        }
        if (studentAnswer == null || studentAnswer.isBlank()) {
            result.put("error", "缺少学生作答 studentAnswer");
            return result;
        }

        String correctAnswer = str(arguments.get("correctAnswer"));
        String questionType = str(arguments.get("questionType"));
        if (questionType == null || questionType.isBlank()) {
            questionType = "单选";
        }
        String knowledgePoint = str(arguments.get("knowledgePoint"));
        // 目标知识点掌握度精注入：批改反馈能结合学生对该知识点的真实水平
        String focus = knowledgePoint == null ? ""
                : promptContextService.buildFocus(
                        context == null ? null : context.getStudentId(), knowledgePoint);

        String prompt = buildPrompt(stem, studentAnswer, correctAnswer, questionType, focus);
        // Agent 工具运行在异步线程（SSE 路径），必须显式传 studentId 才能注入学情
        String studentId = context == null ? null : context.getStudentId();
        Map<String, Object> aiResponse = aiService.callChatAPI(studentId, "evaluate_answer", prompt);

        if (aiResponse == null || !Boolean.TRUE.equals(aiResponse.get("success"))) {
            result.put("error", "批改失败，请稍后重试");
            return result;
        }

        Object content = aiResponse.get("content");
        if (content == null) {
            result.put("error", "AI 未返回批改结果");
            return result;
        }

        JSONObject parsed = JsonTolerance.tryParseObject(String.valueOf(content));
        if (parsed == null) {
            result.put("parsed", false);
            result.put("rawContent", String.valueOf(content));
            result.put("instruction", "批改结果未能结构化，只能整理为教学参考；本次未更新学习记录。");
            return result;
        }

        result.put("parsed", true);
        result.put("isCorrect", parsed.getBoolean("isCorrect"));
        result.put("score", parsed.get("score"));
        result.put("errorType", parsed.getString("errorType"));
        result.put("feedback", parsed.getString("feedback"));
        result.put("explanation", parsed.getString("explanation"));
        result.put("instruction", "请结合错因提问并引导学生理解，明确这是 AI 参考反馈。"
                + "本次未写入错题、掌握度或学习记录；如需正式记录，请在练习页面提交。");
        return result;
    }

    private String buildPrompt(String stem, String studentAnswer, String correctAnswer,
                               String questionType, String focus) {
        StringBuilder p = new StringBuilder();
        p.append("你是一名经验丰富的英语教师，正在批改学生作答。\n\n");
        if (focus != null && !focus.isBlank()) {
            p.append(focus).append("\n");
        }
        p.append("【题型】").append(questionType).append("\n");
        p.append("【题目】\n").append(stem).append("\n\n");
        p.append("【学生作答】\n").append(studentAnswer).append("\n\n");
        if (correctAnswer != null && !correctAnswer.isBlank()) {
            p.append("【对话提供的参考答案（未验证，需独立核对）】\n").append(correctAnswer).append("\n\n");
        }

        p.append("【批改要求】\n")
                .append("1. 判断是否作答正确\n")
                .append("2. 若错误，指出**具体错因**（如：词义混淆 / 时态误用 / 未识别同义替换 / 定位偏差），不要只说\"答错了\"\n")
                .append("3. 给出鼓励性反馈\n\n");

        p.append("【输出要求】\n")
                .append("严格返回 JSON 对象，不要任何解释文字：\n")
                .append("{\n")
                .append("  \"isCorrect\": true 或 false,\n")
                .append("  \"score\": 0-100 的整数,\n")
                .append("  \"errorType\": \"错因类别，正确时填 null\",\n")
                .append("  \"feedback\": \"面向学生的鼓励性反馈\",\n")
                .append("  \"explanation\": \"本题的解析思路\"\n")
                .append("}\n");
        return p.toString();
    }

    private String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
