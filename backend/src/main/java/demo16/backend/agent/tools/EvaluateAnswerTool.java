package demo16.backend.agent.tools;

import com.alibaba.fastjson2.JSONObject;
import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.wrong.WrongQuestionService;
import demo16.backend.util.JsonTolerance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：批改学生作答并给出针对性反馈。
 *
 * <p>与出题工具配对，构成「出题 → 作答 → 批改 → 反思」的最小闭环。
 * 反馈必须说明**错因**（而不只是对错），这是产品对比传统题库的核心差异。
 * 批改 prompt 额外注入目标知识点掌握度（buildFocus），让反馈能点名学生的真实水平。
 * 批改成功后回写知识点掌握度（记忆闭环），失败不影响批改主流程。
 */
@Slf4j
@Component
public class EvaluateAnswerTool implements AgentCapabilityTool {

    private final AIService aiService;
    private final PromptContextService promptContextService;
    private final KnowledgeMasteryService knowledgeMasteryService;
    private final WrongQuestionService wrongQuestionService;

    public EvaluateAnswerTool(AIService aiService,
                              PromptContextService promptContextService,
                              KnowledgeMasteryService knowledgeMasteryService,
                              WrongQuestionService wrongQuestionService) {
        this.aiService = aiService;
        this.promptContextService = promptContextService;
        this.knowledgeMasteryService = knowledgeMasteryService;
        this.wrongQuestionService = wrongQuestionService;
    }

    @Override
    public String name() {
        return "evaluate_answer";
    }

    @Override
    public String description() {
        return "批改学生对某道题目的作答，返回是否正确、得分与**错因分析**。"
                + "当学生提交了答案（如\"我选B\"\"我的答案是……\"）需要判断对错，"
                + "或需要针对错误给出讲解时调用。"
                + "批改后请结合错因继续引导，而不是只报对错。";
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
                "description", "标准答案。若已知请提供，可显著提高批改准确度。"));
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
                        + "用于按难度加权更新知识点掌握度，未知可省略。"));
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
        // 难度：模型显式提供优先，否则取出题时登记的难度，都没有按 null（加权公式按中等难度 3 处理）
        Integer difficulty = toIntOrNull(arguments.get("difficulty"));
        if (difficulty == null && context != null) {
            difficulty = context.findDifficultyByStem(stem);
        }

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
            result.put("instruction", "批改结果未能结构化，请据此整理后回复学生。");
            return result;
        }

        result.put("parsed", true);
        result.put("isCorrect", parsed.getBoolean("isCorrect"));
        result.put("score", parsed.get("score"));
        result.put("errorType", parsed.getString("errorType"));
        result.put("feedback", parsed.getString("feedback"));
        result.put("explanation", parsed.getString("explanation"));
        // 明确提示模型：批改之后应继续引导，体现产品的教学理念
        result.put("instruction", "请结合错因引导学生理解，采用提问方式，不要直接公布完整答案。");

        // 记忆闭环：批改成功后回写知识点掌握度（updateByWeakPoints 内部做名称→图谱节点匹配，
        // 匹配不到时静默跳过，绝不阻塞批改主流程）
        if (context != null) {
            context.setQuizEvaluated(true);
        }
        boolean masteryUpdated = false;
        String knowledge = knowledgePoint;
        if ((knowledge == null || knowledge.isBlank()) && context != null) {
            knowledge = context.findKnowledgeByStem(stem);
        }
        if (knowledge != null && !knowledge.isBlank() && studentId != null && !studentId.isBlank()) {
            try {
                int correctCount = Boolean.TRUE.equals(parsed.getBoolean("isCorrect")) ? 1 : 0;
                List<demo16.backend.dto.MasteryDeltaDTO> deltas = knowledgeMasteryService
                        .updateByWeakPointsWithDelta(studentId, List.of(knowledge), correctCount, 1, difficulty);
                masteryUpdated = !deltas.isEmpty();
                if (context != null) {
                    deltas.forEach(context::registerMasteryDelta);
                }
                if (knowledgePoint != null && context != null) {
                    context.registerQuestionKnowledge(stem, knowledgePoint, difficulty);
                }
            } catch (Exception e) {
                log.warn("批改后回写掌握度失败（不阻塞主流程）：{}", e.getMessage());
            }
        }
        result.put("masteryUpdated", masteryUpdated);
        if (masteryUpdated) {
            result.put("instruction", "请结合错因引导学生理解，采用提问方式，不要直接公布完整答案。"
                    + "可顺带提及：这次练习已计入该知识点的掌握度记录。");
        }

        // 错题自动入库（Phase B1）：批改判错 → 错题本留痕，供错题本页/重练/agent 查询。
        // 失败不阻塞批改主流程
        if (studentId != null && !studentId.isBlank()
                && !Boolean.TRUE.equals(parsed.getBoolean("isCorrect"))) {
            try {
                String analysis = buildAnalysis(parsed);
                wrongQuestionService.recordWrong(studentId, WrongQuestion.SOURCE_AGENT_EVAL, null,
                        stem, null, studentAnswer,
                        correctAnswer != null ? correctAnswer : parsed.getString("correctAnswer"),
                        analysis, knowledge, difficulty);
                result.put("wrongQuestionRecorded", true);
                result.put("instruction", "请结合错因引导学生理解，采用提问方式，不要直接公布完整答案。"
                        + "可顺带用一句话告知学生：这道题已自动收进错题本，之后可在错题本里重练同类题"
                        + (masteryUpdated ? "，本次作答也已计入掌握度。" : "。"));
            } catch (Exception e) {
                log.warn("错题入库失败（不阻塞主流程）：{}", e.getMessage());
            }
        }
        return result;
    }

    /** 错因分析文案：错因类别 + 解析拼接 */
    private String buildAnalysis(JSONObject parsed) {
        StringBuilder sb = new StringBuilder();
        String errorType = parsed.getString("errorType");
        String explanation = parsed.getString("explanation");
        if (errorType != null && !errorType.isBlank() && !"null".equalsIgnoreCase(errorType)) {
            sb.append("错因：").append(errorType);
        }
        if (explanation != null && !explanation.isBlank() && !"null".equalsIgnoreCase(explanation)) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(explanation);
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    /** 宽松取整型参数（难度等）；空/非法返回 null */
    private Integer toIntOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        try {
            String s = String.valueOf(v).trim();
            return s.isEmpty() ? null : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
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
            p.append("【标准答案】\n").append(correctAnswer).append("\n\n");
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