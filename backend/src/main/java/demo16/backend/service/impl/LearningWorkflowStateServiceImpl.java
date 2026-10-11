package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.entity.LearningPlan;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.service.LearningWorkflowStateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LearningWorkflowStateServiceImpl implements LearningWorkflowStateService {
    private final LearningPlanMapper planMapper;

    @Override
    public void initialize(LearningPlan plan) {
        if (plan == null) return;
        Map<String, Object> root = parse(plan.getPlanJson());
        Map<String, Object> workflow = new LinkedHashMap<>();
        workflow.put("mode", "PLAN_AND_EXECUTE");
        workflow.put("stages", new String[]{"ASSESSMENT", "PLAN", "TASK_EXECUTION", "REFLECTION"});
        workflow.put("currentStage", "TASK_EXECUTION");
        workflow.put("nextAction", "完成当前学习任务并记录学习结果");
        workflow.put("updatedAt", LocalDateTime.now().toString());
        root.put("workflow", workflow);
        plan.setPlanJson(JSON.toJSONString(root));
    }

    @Override
    public void markAfterTask(Long planId, String studentId) {
        update(planId, studentId, "TASK_EXECUTION", "继续执行学习任务；计划完成后进入学情反思");
    }

    @Override
    public void markAfterReflection(Long planId, String studentId) {
        update(planId, studentId, "REFLECTION", "已完成本轮学情反思，可基于新画像重新规划");
    }

    private void update(Long planId, String studentId, String stage, String nextAction) {
        if (planId == null || studentId == null || studentId.isBlank()) return;
        LearningPlan plan = planMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) return;
        Map<String, Object> root = parse(plan.getPlanJson());
        Map<String, Object> workflow = root.get("workflow") instanceof Map
                ? new LinkedHashMap<>((Map<String, Object>) root.get("workflow")) : new LinkedHashMap<>();
        workflow.put("mode", "PLAN_AND_EXECUTE");
        workflow.put("currentStage", stage);
        workflow.put("nextAction", nextAction);
        workflow.put("updatedAt", LocalDateTime.now().toString());
        root.put("workflow", workflow);
        planMapper.updatePlanJsonOwned(planId, studentId, JSON.toJSONString(root));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return new LinkedHashMap<>(JSON.parseObject(json, Map.class));
        } catch (Exception e) {
            log.warn("学习流程元数据解析失败，使用空结构：{}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }
}
