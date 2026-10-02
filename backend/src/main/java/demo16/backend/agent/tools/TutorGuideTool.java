package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.cache.ProfileCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：苏格拉底式引导答疑。
 *
 * <p>本项目的**招牌交互**。当学生索要答案时，本工具不会直接给出答案，
 * 而是根据学生的实际薄弱项生成启发式提问，引导其自行推导。
 *
 * <p>与通用 AI 聊天工具的核心区别：这里的引导必须**结合该学生的
 * 真实学情**（薄弱项、分数）来问，而不是泛泛地"你觉得呢"。
 */
@Slf4j
@Component
public class TutorGuideTool implements AgentCapabilityTool {

    private final AIService aiService;
    private final ProfileCacheService profileCacheService;

    public TutorGuideTool(AIService aiService, ProfileCacheService profileCacheService) {
        this.aiService = aiService;
        this.profileCacheService = profileCacheService;
    }

    @Override
    public String name() {
        return "tutor_guide";
    }

    @Override
    public String description() {
        return "以苏格拉底式提问引导学生自己推导出答案，而不是直接给出答案。"
                + "当学生说\"这题怎么做\"\"答案是什么\"\"我不会\"，或明显在求解某道具体题目时调用。"
                + "本工具会返回一段引导性提问，由你据此回复学生。"
                + "注意：若学生明确表示\"就要答案\"，也可以调用本工具但把 mode 设为 direct。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("question", Map.of(
                "type", "string",
                "description", "学生提出的原始问题或题目内容，尽量保留完整原文。"));
        props.put("studentAttempt", Map.of(
                "type", "string",
                "description", "学生已经尝试过的思路或答案。若学生尚未尝试，可留空。"));
        props.put("mode", Map.of(
                "type", "string",
                "enum", List.of("guided", "direct"),
                "description", "guided（默认）=引导式提问，不直接给答案；direct=学生明确要求直接讲解。"));
        props.put("studentId", Map.of(
                "type", "string",
                "description", "学生ID。无需填写，服务端会自动注入当前登录学生。"));
        schema.put("properties", props);
        schema.put("required", List.of("question"));
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();

        String question = arguments.get("question") == null ? null : String.valueOf(arguments.get("question"));
        if (question == null || question.isBlank()) {
            result.put("error", "缺少参数 question，无法生成引导");
            return result;
        }

        String attempt = arguments.get("studentAttempt") == null
                ? null : String.valueOf(arguments.get("studentAttempt"));
        boolean direct = "direct".equalsIgnoreCase(String.valueOf(arguments.get("mode")));

        String prompt = buildTutorPrompt(question, attempt, direct, context);
        Map<String, Object> aiResponse = aiService.callChatAPI(prompt);

        if (aiResponse == null || !Boolean.TRUE.equals(aiResponse.get("success"))) {
            result.put("error", "生成引导问题失败，请稍后重试");
            return result;
        }

        result.put("mode", direct ? "direct" : "guided");
        result.put("guidance", aiResponse.get("content"));
        result.put("instruction", direct
                ? "请把上述讲解改写成自然的回复发给学生。"
                : "请把上述引导改写成自然的回复发给学生，保持提问语气，不要泄露最终答案。");
        return result;
    }

    /**
     * 构建苏格拉底式引导 prompt。
     * 关键点：注入学生真实薄弱项，让引导"问在对的地方"；并内嵌防止越权的约束。
     */
    private String buildTutorPrompt(String question, String attempt, boolean direct, AgentContext context) {
        StringBuilder p = new StringBuilder();

        if (direct) {
            p.append("你是一名经验丰富的英语教师。学生明确要求直接讲解，请给出清晰的解题思路与讲解。\n\n");
        } else {
            p.append("你是一名经验丰富的英语教师，擅长苏格拉底式教学法。")
                    .append("请**不要直接给出答案**，而是通过提问引导学生自己推导出正确答案。\n\n");
            p.append("【引导四步法】\n")
                    .append("1. 先确认学生当前的理解程度，问一个简单问题切入\n")
                    .append("2. 逐步给提示，每次只给一个，引导学生自己发现关键点\n")
                    .append("3. 若学生仍困惑，给出更具体的类比或例子\n")
                    .append("4. 学生答对后，用一句话总结原理并给予鼓励\n\n");
        }

        // 注入真实学情：让引导针对该学生的薄弱环节，而不是泛泛而谈
        String memory = buildStudentContext(context);
        if (!memory.isEmpty()) {
            p.append(memory).append("\n");
        }

        p.append("【学生的问题】\n").append(question).append("\n\n");

        if (attempt != null && !attempt.isBlank()) {
            p.append("【学生已尝试的思路】\n").append(attempt).append("\n");
            p.append("请先判断这个思路卡在哪一步，再针对该处引导。\n\n");
        } else {
            p.append("学生尚未尝试作答，请先引导其说出自己的思路。\n\n");
        }

        p.append("【输出要求】\n")
                .append("- 使用鼓励性、耐心的语气\n")
                .append("- 不要输出与学生无关的其他学生的信息\n")
                .append("- 只围绕英语学习话题\n");

        if (!direct) {
            p.append("- 结尾必须是一个引导性问题，而不是结论\n");
        }
        return p.toString();
    }

    /** 读取学生画像，拼成简短的背景信息块 */
    private String buildStudentContext(AgentContext context) {
        if (context == null || context.getStudentId() == null) {
            return "";
        }
        try {
            StudentProfile profile = profileCacheService.getProfileWithCache(context.getStudentId());
            if (profile == null) {
                return "";
            }
            StringBuilder sb = new StringBuilder("【该学生的学情背景】\n");
            if (profile.getExamType() != null && !profile.getExamType().isBlank()) {
                sb.append("- 备考：").append(profile.getExamType()).append("\n");
            }
            sb.append("- 六维得分：词汇").append(nz(profile.getVocabularyScore()))
                    .append(" / 语法").append(nz(profile.getGrammarScore()))
                    .append(" / 阅读").append(nz(profile.getReadingScore()))
                    .append(" / 听力").append(nz(profile.getListeningScore()))
                    .append(" / 写作").append(nz(profile.getWritingScore()))
                    .append(" / 口语").append(nz(profile.getSpeakingScore()))
                    .append("\n");
            if (profile.getWeaknesses() != null && !profile.getWeaknesses().isBlank()) {
                sb.append("- 已知薄弱项：").append(profile.getWeaknesses()).append("\n");
            }
            sb.append("请结合该学生的薄弱环节设计引导问题。\n");
            return sb.toString();
        } catch (Exception e) {
            log.debug("读取学情失败，跳过背景注入：{}", e.getMessage());
            return "";
        }
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
