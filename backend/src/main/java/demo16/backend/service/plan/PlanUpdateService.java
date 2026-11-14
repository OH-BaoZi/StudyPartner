package demo16.backend.service.plan;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.LearningPlan;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.StudentMapper;
import demo16.backend.service.RecommendationEvidenceService;
import demo16.backend.service.cache.LearningPlanCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PlanUpdateService {
    private final StudentMapper students;
    private final LearningPlanMapper plans;
    private final PlanContentValidator validator;
    private final RecommendationEvidenceService evidence;
    private final LearningPlanCacheService cache;
    private final PlanTaskMaterializer taskMaterializer;

    @Transactional
    public LearningPlan replaceActive(LearningPlan plan, boolean manual) {
        validator.validate(JSON.parseObject(plan.getPlanJson()));
        if (students.selectByIdForUpdate(plan.getStudentId()) == null) throw new ResourceNotFoundException("学生不存在");
        LearningPlan previous = plans.selectActiveForUpdate(plan.getStudentId());
        evidence.attach(plan, previous, manual);
        // 清理该用户所有旧的生效标记，兼容历史竞态已经产生多份生效计划的情况。
        plans.deactivateAllOwned(plan.getStudentId());
        plans.insertPlan(plan);
        taskMaterializer.synchronize(plan);
        evictAfterCommit(plan.getStudentId());
        return plan;
    }

    @Transactional
    public LearningPlan revise(Long id, String studentId, String expectedJson, Map<String, Object> changes, boolean manual) {
        if (changes == null || changes.isEmpty()) throw new IllegalArgumentException("调整内容不能为空");
        if (students.selectByIdForUpdate(studentId) == null) throw new ResourceNotFoundException("学生不存在");
        LearningPlan plan = plans.selectOwnedForUpdate(id, studentId);
        if (plan == null) throw new ResourceNotFoundException("学习计划不存在");
        if (!Objects.equals(expectedJson, plan.getPlanJson())) throw new RequestConflictException("计划已发生变化，请刷新后重新调整");
        LearningPlan previous = JSON.parseObject(JSON.toJSONString(plan), LearningPlan.class);
        Map<String, Object> data = JSON.parseObject(plan.getPlanJson());
        // 三种表示只保留本次调整采用的任务结构，防止旧 schedule 掩盖新 weeklyPlans。
        for (String format : List.of("schedule", "weeklyPlans", "tasks")) if (changes.containsKey(format)) {
            for (String old : List.of("schedule", "weeklyPlans", "tasks")) if (!format.equals(old)) data.remove(old);
            break;
        }
        Set<String> allowed = Set.of("planName", "longTermGoal", "milestones", "schedule", "weeklyPlans", "tasks");
        Map<String, Object> accepted = new LinkedHashMap<>();
        for (var e : changes.entrySet()) if (allowed.contains(e.getKey())) accepted.put(e.getKey(), e.getValue());
        if (accepted.isEmpty()) throw new IllegalArgumentException("没有可调整的计划内容");
        Map<String, Object> oldData = JSON.parseObject(previous.getPlanJson());
        data.putAll(accepted);
        validator.validate(data);
        if (businessData(data).equals(businessData(oldData))) throw new IllegalArgumentException("调整没有改变计划内容");
        plan.setPlanJson(JSON.toJSONString(data));
        plan.setPlanName(Objects.toString(data.get("planName"), plan.getPlanName()));
        plan.setLongTermGoal(Objects.toString(data.get("longTermGoal"), null));
        plan.setMilestones(data.get("milestones") == null ? null : JSON.toJSONString(data.get("milestones")));
        evidence.attach(plan, previous, manual);
        if (plans.updateContentOwned(plan) != 1) throw new ResourceNotFoundException("学习计划不存在");
        taskMaterializer.synchronize(plan);
        evictAfterCommit(studentId);
        return plan;
    }

    private void evictAfterCommit(String studentId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { cache.evictLearningPlan(studentId); }
            });
        } else cache.evictLearningPlan(studentId);
    }

    private Map<String, Object> businessData(Map<String, Object> source) {
        Map<String, Object> copy = JSON.parseObject(JSON.toJSONString(source));
        copy.remove("recommendationEvidence"); copy.remove("workflow");
        stripEvidence(copy);
        return copy;
    }
    private void stripEvidence(Object value) {
        if (value instanceof Map<?, ?> map) {
            map.remove("recommendationEvidence");
            map.values().forEach(this::stripEvidence);
        } else if (value instanceof List<?> list) list.forEach(this::stripEvidence);
    }
}
