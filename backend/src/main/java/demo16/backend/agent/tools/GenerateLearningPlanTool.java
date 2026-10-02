package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.LearningPlan;
import demo16.backend.service.PlanService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class GenerateLearningPlanTool implements AgentCapabilityTool {
    private final PlanService planService;

    public GenerateLearningPlanTool(PlanService planService) {
        this.planService = planService;
    }

    @Override
    public String name() {
        return "generate_learning_plan";
    }

    @Override
    public String description() {
        return "根据当前学生已经存在的学情画像、目标考试、目标分数和截止日期生成并保存学习计划。"
                + "只有在已经查询到学生画像且用户明确要求制定、生成或重新生成计划时调用。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("targetExam", Map.of("type", "string", "description", "目标考试，例如 CET4、CET6、IELTS、TOEFL"));
        properties.put("targetScore", Map.of("type", "integer", "description", "目标分数，可选"));
        properties.put("deadline", Map.of("type", "string", "description", "截止日期，格式 YYYY-MM-DD，可选"));
        properties.put("description", Map.of("type", "string", "description", "学生对计划的补充要求，可选"));
        schema.put("properties", properties);
        schema.put("required", List.of("targetExam"));
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public boolean isWriteOperation() {
        return true;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (context == null || context.getStudentId() == null || context.getStudentId().isBlank()) {
            result.put("success", false);
            result.put("error", "缺少学生身份，无法生成学习计划");
            return result;
        }
        String targetExam = text(arguments.get("targetExam"));
        if (targetExam == null || targetExam.isBlank()) {
            result.put("success", false);
            result.put("error", "缺少目标考试");
            return result;
        }
        GeneratePlanDTO dto = new GeneratePlanDTO();
        dto.setStudentId(context.getStudentId());
        dto.setTargetExam(targetExam);
        dto.setTargetScore(integer(arguments.get("targetScore")));
        dto.setDeadline(text(arguments.get("deadline")));
        dto.setDescription(text(arguments.get("description")));
        try {
            LearningPlan plan = planService.generatePlan(dto);
            result.put("success", true);
            result.put("message", "学习计划已生成并保存");
            result.put("plan", plan);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage() == null ? "生成学习计划失败" : e.getMessage());
        }
        return result;
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private Integer integer(Object value) {
        if (value instanceof Number number) return number.intValue();
        try {
            return value == null ? null : Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
