package demo16.backend.service.learning;

import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.LearningMemoryService;
import demo16.backend.service.LearningWorkflowStateService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 与提交账本共用学生行锁及事务，任务状态、学习记录和奖励一起提交。 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class TaskCompletionService {
    private final PlanTaskMapper tasks;
    private final LearningMemoryService memories;
    private final LearningWorkflowStateService workflow;
    private final demo16.backend.mapper.LearningPlanMapper plans;
    private final demo16.backend.service.cache.LearningPlanCacheService cache;
    private final demo16.backend.service.PlanReflectionService reflection;

    public PlanTask requireOpen(Long id, String studentId, String type) {
        PlanTask task = tasks.selectOwnedForUpdate(id, studentId);
        if (task == null || !type.equals(task.getTaskType())) throw new ResourceNotFoundException("任务不存在");
        if ("COMPLETED".equals(task.getStatus())) throw new RequestConflictException("任务已完成，请查看学习记录");
        var plan = plans.selectDetailByIdAndStudentId(task.getPlanId(), studentId);
        if (plan == null || !Boolean.TRUE.equals(plan.getIsActive()) || "SKIPPED".equals(task.getStatus()))
            throw new RequestConflictException("任务所属计划已调整，请刷新学习中心");
        return task;
    }

    public void complete(PlanTask task, LearningRecord record) {
        if (tasks.updateTaskStatusOwned(task.getId(), task.getStudentId(), "COMPLETED", record.getScore()) != 1)
            throw new ResourceNotFoundException("任务不存在");
        memories.recordTaskSummary(record.getStudentId(), task.getId(), task.getTaskType(),
                record.getScore(), record.getAiFeedback(), record.getWeakPoints());
        workflow.markAfterTask(task.getPlanId(), task.getStudentId());
        var all = tasks.selectByPlanId(task.getPlanId()).stream().filter(t -> !"SKIPPED".equals(t.getStatus())).toList();
        int progress = all.isEmpty() ? 0 : (int)(all.stream().filter(t -> "COMPLETED".equals(t.getStatus())).count()*100/all.size());
        if (plans.updatePlanProgressOwned(task.getPlanId(), task.getStudentId(), progress) != 1)
            throw new IllegalStateException("计划进度保存失败");
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive())
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                @Override public void afterCommit() {
                    cache.evictLearningPlan(task.getStudentId());
                    try { reflection.checkAndReflect(task.getPlanId(), task.getStudentId()); }
                    catch (RuntimeException e) { log.warn("计划自动审核失败 planId={} type={}", task.getPlanId(), e.getClass().getSimpleName()); }
                }
            });
        else cache.evictLearningPlan(task.getStudentId());
    }
}
