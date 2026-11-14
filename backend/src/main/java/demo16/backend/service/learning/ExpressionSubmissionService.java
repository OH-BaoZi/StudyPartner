package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.*;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.function.SpeakingTool;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.common.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.time.Instant;
import java.util.*;

/** 表达练习使用发题快照；文本批改、任务完成、画像和账本原子保存。 */
@Service
@RequiredArgsConstructor
public class ExpressionSubmissionService {
    private final OperationRequestService operations;
    private final OperationRequestMapper requests;
    private final LearningRecordService records;
    private final TaskCompletionService completion;
    private final PlanReflectionService reflection;
    private final AIService ai;
    private final SpeakingTool speaking;

    @Transactional
    public Map<String,Object> issue(String student, String type, Map<String,Object> content, Long taskId) {
        if (!Set.of("SPEAKING", "WRITING", "TRANSLATION").contains(type)) throw new IllegalArgumentException("表达练习类型无效");
        if (content==null || Boolean.FALSE.equals(content.get("success"))) throw new IllegalArgumentException("没有可用题目，请重新获取");
        String id = UUID.randomUUID().toString();
        var claim = operations.claim(student, "EXPR_ISSUE:"+type, id, type, false);
        if (taskId != null) completion.requireOpen(taskId, student, type);
        Map<String,Object> snapshot = new LinkedHashMap<>(); snapshot.put("content", content); snapshot.put("taskId", taskId);
        snapshot.put("expiresAt", Instant.now().plusSeconds(86400).toEpochMilli());
        operations.complete(claim.request(), JSON.toJSONString(snapshot));
        Map<String,Object> visible = new LinkedHashMap<>(content); visible.put("practiceId", id); return visible;
    }

    @Transactional
    public TaskResultDTO prepareTask(PlanTask task, StudentProfile profile) {
        var claim = operations.claim(task.getStudentId(), "EXPR_TASK_START", task.getId().toString(), task.getTaskType(), false);
        if (claim.replayed()) {
            TaskResultDTO saved = JSON.parseObject(claim.request().getResultJson(), TaskResultDTO.class);
            if (matchesTaskMode(task, saved)) return saved;
        }
        completion.requireOpen(task.getId(), task.getStudentId(), task.getTaskType());
        Map<String,Object> material;
        if ("SPEAKING".equals(task.getTaskType())) material = speaking.generateTopicWithProfile(task.getTaskTitle(), profile);
        else if ("WRITING".equals(task.getTaskType())) material = ai.generateWritingTopic(profile, task.getTaskTitle());
        else throw new IllegalArgumentException("翻译任务请从翻译页面获取题目");
        if (Boolean.FALSE.equals(material.get("success"))) throw new IllegalStateException("题目生成失败，请重试");
        var issued = issue(task.getStudentId(), task.getTaskType(), material, task.getId());
        TaskResultDTO result = new TaskResultDTO(); result.setTaskId(task.getId()); result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle()); result.setEstimatedMinutes(task.getEstimatedMinutes());
        result.setMaterial(material); result.setPracticeId(issued.get("practiceId").toString());
        operations.complete(claim.request(), JSON.toJSONString(result)); return result;
    }

    public boolean matchesTaskMode(PlanTask task, TaskResultDTO prepared) {
        if (!"WRITING".equals(task.getTaskType())) return true;
        JSONObject material = JSON.parseObject(JSON.toJSONString(prepared.getMaterial()));
        return material != null && demo16.backend.util.LearningTaskMode.resolve("WRITING", task.getTaskTitle()).equals(material.getString("mode"));
    }

    public JSONObject read(String student, String type, String id, Long taskId) {
        if (id == null || !id.matches("[a-f0-9-]{36}")) throw new IllegalArgumentException("请先获取有效练习题目");
        OperationRequest key = new OperationRequest(); key.setStudentId(student); key.setScope("EXPR_ISSUE:"+type); key.setRequestId(id);
        OperationRequest row = requests.select(key);
        if (row == null || !"COMPLETED".equals(row.getStatus())) throw new ResourceNotFoundException("练习不存在或不属于当前账号");
        JSONObject data = JSON.parseObject(row.getResultJson());
        if (!Objects.equals(taskId, data.getLong("taskId"))) throw new IllegalArgumentException("练习与任务不匹配");
        if (data.getLongValue("expiresAt") <= Instant.now().toEpochMilli()) throw new IllegalArgumentException("练习已过期，请重新获取");
        return data.getJSONObject("content");
    }

    @Transactional
    public Map<String,Object> speaking(String student, String id, Long taskId, String transcript, Integer duration) {
        if (transcript==null || transcript.isBlank() || transcript.length()>10000) throw new IllegalArgumentException("请输入有效英文文本");
        JSONObject source = read(student, "SPEAKING", id, taskId);
        var claim = operations.claim(student, "EXPR_SUBMIT:SPEAKING", taskId==null ? id : "task:"+taskId, id+"\n"+transcript, false);
        if (claim.replayed()) return JSON.parseObject(claim.request().getResultJson());
        PlanTask task = taskId==null ? null : completion.requireOpen(taskId, student, "SPEAKING");
        var result = speaking.evaluateTranscript(transcript, source.getString("topic"), null);
        if (Boolean.TRUE.equals(result.get("degraded"))) throw new IllegalStateException("文本评价暂不可用，请保留回答后重试");
        LearningRecord record = save(student, "SPEAKING", task, transcript, ((Number)result.get("overallScore")).intValue(),
                Objects.toString(result.get("suggestion"), ""), duration, true);
        result.put("recordSaved", true); result.put("learningRecordId", record.getId());
        operations.complete(claim.request(), JSON.toJSONString(result)); return result;
    }

    @Transactional
    public Map<String,Object> writing(String student, String id, Long taskId, String type, MultipartFile file, Integer duration) {
        if (!Set.of("WRITING", "TRANSLATION").contains(type)) throw new IllegalArgumentException("作业类型无效");
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("请提供有效作答文件");
        JSONObject source = read(student, type, id, taskId);
        String hash;
        try { hash = OperationRequestService.hash(Base64.getEncoder().encodeToString(file.getBytes())); }
        catch (Exception e) { throw new IllegalArgumentException("文件读取失败"); }
        var claim = operations.claim(student, "EXPR_SUBMIT:"+type, id+":"+hash.substring(0,32), hash, false);
        if (claim.replayed()) return JSON.parseObject(claim.request().getResultJson());
        PlanTask task = taskId==null ? null : completion.requireOpen(taskId, student, type);
        if (task != null && "WRITING".equals(type)
                && !demo16.backend.util.LearningTaskMode.resolve(type, task.getTaskTitle()).equals(source.getString("mode")))
            throw new IllegalArgumentException("题目模式与当前任务不一致，请重新打开任务获取题目");
        String detail = "TRANSLATION".equals(type) ? source.toJSONString() : source.getString("detail")+"\n"+source.getString("requirements");
        var result = ai.verifyTaskSubmission(file, Objects.toString(source.get("title"), type), type, detail);
        if (!(result.get("score") instanceof Number n) || n.doubleValue()!=n.intValue() || n.intValue()<0 || n.intValue()>100
                || !(result.get("feedback") instanceof String feedback) || feedback.isBlank() || Boolean.TRUE.equals(result.get("degraded")))
            throw new IllegalStateException("批改服务暂不可用，请保留作答后重试");
        // 未达完成要求仍留下真实批改记录；任务保持可继续练习。
        LearningRecord record = save(student, type, task,
                Objects.toString(source.get("title"), type), n.intValue(), feedback, duration, Boolean.TRUE.equals(result.get("completed")));
        result.put("recordSaved", true); result.put("learningRecordId", record.getId());
        operations.complete(claim.request(), JSON.toJSONString(result)); return result;
    }

    private LearningRecord save(String student, String type, PlanTask task, String content, int score, String feedback, Integer duration, boolean completed) {
        if (duration != null && (duration<0 || duration>1440)) throw new IllegalArgumentException("学习时长无效");
        LearningRecord record = new LearningRecord(); record.setStudentId(student); record.setTaskType(type);
        record.setTaskId(task==null ? null : task.getId()); record.setContent(content); record.setScore(score);
        record.setDuration(duration); record.setAiFeedback(feedback);
        if (records.insert(record)!=1) throw new IllegalStateException("学习记录保存失败");
        reflection.updateFromTaskResult(student, type, score);
        if (task!=null && completed) completion.complete(task, record);
        return record;
    }
}
