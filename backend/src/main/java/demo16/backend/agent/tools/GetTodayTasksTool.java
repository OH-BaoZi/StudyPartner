package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import demo16.backend.entity.LearningPlan;
import demo16.backend.service.PlanService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工具：查询学生的今日学习任务与计划进度。
 *
 * <p>让 Agent 能回答"我今天该学什么""我的计划进行到哪了"这类问题，
 * 并在给出建议时**与既定计划保持一致**，而不是另起一套。
 */
@Slf4j
@Component
public class GetTodayTasksTool implements AgentCapabilityTool {

    private final PlanService planService;

    public GetTodayTasksTool(PlanService planService) {
        this.planService = planService;
    }

    @Override
    public String name() {
        return "get_today_tasks";
    }

    @Override
    public String description() {
        return "查询当前学生的今日学习任务与学习计划进度，包含计划名称、起止日期、完成百分比、长期目标。"
                + "当学生询问\"我今天该学什么\"\"我的计划进度\"\"还要学多久\"时调用。"
                + "在制定或调整学习安排前，也应先调用本工具了解已有计划。";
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
            result.put("error", "缺少学生身份，无法查询学习计划");
            return result;
        }

        LearningPlan plan;
        try {
            plan = planService.getTodayPlan(studentId);
        } catch (Exception e) {
            log.error("查询今日计划失败：{}", e.getMessage(), e);
            result.put("error", "查询学习计划失败：" + e.getMessage());
            return result;
        }

        if (plan == null) {
            result.put("hasPlan", false);
            result.put("message", "该学生当前没有生效中的学习计划。建议先完成学情诊断，再生成个性化计划。");
            return result;
        }

        result.put("hasPlan", true);
        result.put("planName", plan.getPlanName());
        result.put("longTermGoal", plan.getLongTermGoal());
        result.put("startDate", plan.getStartDate() == null ? null : plan.getStartDate().toString());
        result.put("endDate", plan.getEndDate() == null ? null : plan.getEndDate().toString());
        result.put("progress", plan.getProgress());

        Integer progress = plan.getProgress();
        if (progress != null) {
            result.put("progressLabel", progress >= 80 ? "接近完成"
                    : progress >= 40 ? "进行中" : "刚起步");
        }

        // milestones / planJson 是 JSON 字符串，原样返回交由模型解读，
        // 避免在工具层做结构假设（不同版本的计划结构可能不同）
        result.put("milestones", plan.getMilestones());
        result.put("planDetail", plan.getPlanJson());
        return result;
    }
}
