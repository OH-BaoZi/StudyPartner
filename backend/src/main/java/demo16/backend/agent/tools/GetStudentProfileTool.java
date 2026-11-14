package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.StudentProfile;
import demo16.backend.application.student.StudentProfileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工具：查询学生六维学情画像。
 *
 * <p>这是「AI 记得你」的数据来源。Agent 在给个性化建议前应先调用它，
 * 而不是凭空猜测学生的水平。
 */
@Slf4j
@Component
public class GetStudentProfileTool implements AgentCapabilityTool {

    private final StudentProfileService studentProfileService;

    public GetStudentProfileTool(StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
    }

    @Override
    public String name() {
        return "get_student_profile";
    }

    @Override
    public String description() {
        return "查询当前学生的六维英语学情画像，包含词汇/语法/阅读/听力/写作/口语得分、薄弱项、优势项、目标分数与考试类型。"
                + "当学生询问\"我哪里弱\"\"该怎么提升\"\"给我制定计划\"，或需要给出任何个性化建议之前，都应先调用本工具获取真实学情。"
                + "不要凭空猜测学生的分数。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> props = new LinkedHashMap<>();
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
            result.put("error", "缺少学生身份，无法查询画像");
            return result;
        }

        StudentProfile profile = studentProfileService.getLatestByStudentId(studentId);
        if (profile == null) {
            result.put("hasProfile", false);
            result.put("message", "该学生尚未完成学情诊断，暂无画像数据。建议先引导学生做一次学情诊断。");
            return result;
        }

        result.put("hasProfile", true);
        result.put("examType", profile.getExamType());
        result.put("targetScore", profile.getTargetScore());
        result.put("deadline", profile.getDeadline() == null ? null : profile.getDeadline().toString());
        result.put("dailyMinutes", profile.getDailyMinutes());
        result.put("weeklyDays", profile.getWeeklyDays());

        Map<String, Object> scores = new LinkedHashMap<>();
        scores.put("vocabulary", profile.getVocabularyScore());
        scores.put("grammar", profile.getGrammarScore());
        scores.put("reading", profile.getReadingScore());
        scores.put("listening", profile.getListeningScore());
        scores.put("writing", profile.getWritingScore());
        scores.put("speaking", profile.getSpeakingScore());
        result.put("scores", scores);

        // 找出最低分维度，帮助模型快速定位重点
        result.put("weakestDimension", weakestDimension(scores));

        result.put("weaknesses", profile.getWeaknesses());
        result.put("strengths", profile.getStrengths());
        result.put("learningStyle", profile.getLearningStyle());
        return result;
    }

    /** 返回分数最低的维度名与分数，便于模型直接引用 */
    private Map<String, Object> weakestDimension(Map<String, Object> scores) {
        String weakestKey = null;
        int lowest = Integer.MAX_VALUE;
        for (Map.Entry<String, Object> e : scores.entrySet()) {
            if (e.getValue() instanceof Number) {
                int v = ((Number) e.getValue()).intValue();
                if (v < lowest) {
                    lowest = v;
                    weakestKey = e.getKey();
                }
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("dimension", weakestKey);
        r.put("score", weakestKey == null ? null : lowest);
        return r;
    }
}
