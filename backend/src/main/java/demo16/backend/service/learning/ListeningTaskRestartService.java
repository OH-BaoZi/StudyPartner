package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.RestartListeningTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.OperationRequest;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.service.chat.OperationRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;
import java.util.Objects;

/** 显式重练创建新一轮练习，保留历史记录；失败时状态和发题账本一起回滚。 */
@Service
@RequiredArgsConstructor
public class ListeningTaskRestartService {
    private final PlanTaskMapper tasks;
    private final LearningPlanMapper plans;
    private final OperationRequestMapper requests;
    private final OperationRequestService operations;
    private final FreePracticeService practices;
    private final LearningWorkflowStateService workflow;
    private final LearningPlanCacheService cache;

    @Transactional
    public TaskResultDTO restart(String studentId, RestartListeningTaskDTO dto) {
        if (dto == null || dto.getTaskId() == null || dto.getTaskId() <= 0
                || dto.getPracticeId() == null || !dto.getPracticeId().matches("[A-Za-z0-9-]{1,64}"))
            throw new IllegalArgumentException("请使用有效的任务和练习编号重新练习");
        var claim = operations.claim(studentId, "LISTENING_RESTART", dto.getPracticeId(),
                dto.getTaskId() + "\n" + dto.getPracticeId(), false);
        var task = tasks.selectOwnedForUpdate(dto.getTaskId(), studentId);
        if (task == null || !"LISTENING".equals(task.getTaskType())) throw new ResourceNotFoundException("听力任务不存在");
        var plan = plans.selectDetailByIdAndStudentId(task.getPlanId(), studentId);
        if (plan == null || !Boolean.TRUE.equals(plan.getIsActive()) || "SKIPPED".equals(task.getStatus()))
            throw new RequestConflictException("任务所属计划已调整，请刷新学习中心");

        OperationRequest key = new OperationRequest();
        key.setStudentId(studentId); key.setScope("TASK_START"); key.setRequestId(task.getId().toString());
        var started = requests.lock(key);
        if (started == null || !"COMPLETED".equals(started.getStatus()) || started.getResultJson() == null)
            throw new RequestConflictException("听力练习记录暂不可用，请刷新后重试");
        var current = JSON.parseObject(started.getResultJson(), TaskResultDTO.class);
        if (claim.replayed()) {
            var saved = JSON.parseObject(claim.request().getResultJson(), TaskResultDTO.class);
            if ("COMPLETED".equals(task.getStatus()) || !Objects.equals(saved.getPracticeId(), current.getPracticeId()))
                throw new RequestConflictException("听力练习已更新，请刷新后重试");
            return saved;
        }
        if (!"COMPLETED".equals(task.getStatus()) || !dto.getPracticeId().equals(current.getPracticeId()))
            throw new RequestConflictException("听力练习已更新，请刷新后重试");

        OperationRequest issueKey = new OperationRequest();
        issueKey.setStudentId(studentId); issueKey.setScope("FREE_ISSUE:LISTENING"); issueKey.setRequestId(dto.getPracticeId());
        var previousIssue = requests.lock(issueKey);
        if (previousIssue == null || !"COMPLETED".equals(previousIssue.getStatus()) || previousIssue.getResultJson() == null)
            throw new RequestConflictException("原听力题目暂不可用，请刷新后重试");
        var previous = JSON.parseObject(previousIssue.getResultJson());
        if (!Objects.equals(task.getId(), previous.getLong("taskId")) || previous.getJSONArray("questions") == null
                || (previous.getJSONArray("questions").isEmpty() && !"PLAYBACK_ONLY".equals(previous.getString("mode"))))
            throw new RequestConflictException("原听力题目与当前任务不匹配，请刷新后重试");
        var questions = JSON.<Map<String, Object>>parseArray(previous.getJSONArray("questions").toJSONString(),
                (java.lang.reflect.Type) Map.class);
        if (tasks.restartListeningTaskOwned(task.getId(), studentId) != 1)
            throw new RequestConflictException("听力任务状态已更新，请刷新后重试");
        Map<String, Object> material = current.getMaterial() == null ? Map.of()
                : JSON.parseObject(JSON.toJSONString(current.getMaterial()));
        var issued = practices.issue(studentId, "LISTENING", questions, material, task.getId());
        var prepared = current;
        prepared.setPracticeId(issued.get("practiceId").toString());
        prepared.setQuestions(JSON.<Map<String, Object>>parseArray(JSON.toJSONString(issued.get("questions")),
                (java.lang.reflect.Type) Map.class));
        String snapshot = JSON.toJSONString(prepared);
        operations.complete(started, snapshot);
        operations.complete(claim.request(), snapshot);

        var all = tasks.selectByPlanId(task.getPlanId()).stream().filter(t -> !"SKIPPED".equals(t.getStatus())).toList();
        int progress = all.isEmpty() ? 0 : (int) (all.stream().filter(t -> "COMPLETED".equals(t.getStatus())).count() * 100 / all.size());
        if (plans.updatePlanProgressOwned(task.getPlanId(), studentId, progress) != 1)
            throw new IllegalStateException("计划进度保存失败");
        workflow.markAfterTask(task.getPlanId(), studentId);
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { cache.evictLearningPlan(studentId); }
            });
        else cache.evictLearningPlan(studentId);
        return prepared;
    }
}
