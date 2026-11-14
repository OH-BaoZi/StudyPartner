package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.FreePracticeSubmitDTO;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.service.IncentiveService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.wrong.WrongQuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/** 复用持久化操作账本保存发题快照；提交、关联写入与结果账本在同一事务提交。 */
@Service
@RequiredArgsConstructor
public class FreePracticeService {
    private final OperationRequestService operations;
    private final OperationRequestMapper requests;
    private final LearningRecordService records;
    private final WrongQuestionService wrongs;
    private final IncentiveService incentives;
    private final PlanReflectionService reflection;
    private final TaskCompletionService taskCompletion;
    private final demo16.backend.mapper.PlanTaskMapper tasks;
    private final QuestionKnowledgeService knowledge;
    private final demo16.backend.service.KnowledgeMasteryService mastery;

    @Transactional
    public Map<String, Object> issue(String studentId, String type, List<Map<String, Object>> questions,
                                     Map<String, Object> material) {
        return issue(studentId, type, questions, material, null);
    }

    @Transactional
    public Map<String, Object> issue(String studentId, String type, List<Map<String, Object>> questions,
                                     Map<String, Object> material, Long taskId) {
        if (material == null) material = Map.of();
        if (!Set.of("GRAMMAR", "LISTENING", "READING", "VOCABULARY").contains(type)) throw new IllegalArgumentException("练习类型无效");
        if (questions == null || (questions.isEmpty() && !("LISTENING".equals(type) && "PLAYBACK_ONLY".equals(material.get("mode")))) || questions.size() > 50) throw new IllegalArgumentException("题目生成无效，请重试");
        List<Map<String, Object>> trusted = new ArrayList<>();
        List<Map<String, Object>> visible = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            Map<String, Object> q = questions.get(i);
            if (q != null && q.get("stem") == null && q.get("question") instanceof String) {
                q = new LinkedHashMap<>(q); q.put("stem", q.get("question"));
            }
            if (q == null || !(q.get("stem") instanceof String stem) || stem.isBlank() || stem.length() > 12000
                    || !(q.get("options") instanceof List<?> options) || options.size() < 2 || options.size() > 26
                    || options.stream().anyMatch(o -> !(o instanceof String s) || s.isBlank() || s.length() > 4000))
                throw new IllegalArgumentException("题目内容无效，请重新生成");
            String answer = Objects.toString(q.get("answer"), "").trim().toUpperCase(Locale.ROOT);
            if (!answer.matches("[A-Z]") || answer.charAt(0) - 'A' >= options.size()) throw new IllegalArgumentException("题目标准答案无效，请重新生成");
            Map<String, Object> row = new LinkedHashMap<>(q);
            var node = knowledge.resolve(Objects.toString(q.get("knowledgePoint"), null), type);
            row.remove("knowledgeId");
            if (node != null) {
                row.put("knowledgeId", node.getKnowledgeId()); row.put("knowledgePoint", node.getKnowledgeName());
            }
            List<String> labeled = new ArrayList<>();
            for (int j=0;j<options.size();j++) labeled.add((char)('A'+j) + ". " + options.get(j).toString().replaceFirst("^[A-Z][.、:：)]\\s*", ""));
            row.put("options", labeled);
            row.put("questionId", i + 1); row.put("answer", answer);
            String passage = Objects.toString(material.getOrDefault("passage", material.get("content")), "");
            if ("READING".equals(type) && !passage.isBlank()) row.put("repracticeStem", passage + "\n\n" + stem);
            trusted.add(row);
            // 使用白名单，模型意外返回的 answer/analysis 等字段不提前发送。
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("questionId", i + 1); view.put("stem", stem); view.put("options", labeled);
            visible.add(view);
        }
        String id = UUID.randomUUID().toString();
        long expiresAt = Instant.now().plusSeconds(24 * 3600).toEpochMilli();
        Map<String, Object> snapshot = new LinkedHashMap<>(Map.of("questions", trusted, "expiresAt", expiresAt));
        snapshot.put("taskId", taskId);
        snapshot.put("mode", material.get("mode"));
        if ("LISTENING".equals(type)) snapshot.put("materialId", material.get("materialId"));
        var claim = operations.claim(studentId, "FREE_ISSUE:" + type, id, type, false);
        if (taskId != null) taskCompletion.requireOpen(taskId, studentId, type);
        operations.complete(claim.request(), JSON.toJSONString(snapshot));
        Map<String, Object> result = new LinkedHashMap<>(material);
        result.put("practiceId", id); result.put("expiresAt", expiresAt); result.put("questions", visible);
        return result;
    }

    @Transactional
    public Map<String, Object> submit(String studentId, String type, FreePracticeSubmitDTO dto) {
        return submit(studentId, type, dto, null);
    }

    @Transactional
    public Map<String, Object> submitTask(String studentId, SubmitTaskDTO dto) {
        PlanTask task = tasks.selectByIdAndStudentId(dto.getTaskId(), studentId);
        if (task == null) throw new ResourceNotFoundException("任务不存在");
        FreePracticeSubmitDTO answers = new FreePracticeSubmitDTO();
        answers.setPracticeId(dto.getPracticeId()); answers.setDuration(dto.getDuration());
        if (dto.getAnswers() != null) {
            List<String> values = new ArrayList<>();
            for (int i = 0; i < dto.getAnswers().size(); i++) {
                Map<String, Object> row = dto.getAnswers().get(i);
                if (row == null || !Objects.toString(row.get("questionId"), "").equals(String.valueOf(i + 1)))
                    throw new IllegalArgumentException("请按发放题目顺序提交作答");
                values.add(Objects.toString(row.get("answer"), ""));
            }
            answers.setAnswers(values);
        }
        return submit(studentId, task.getTaskType(), answers, task);
    }

    private Map<String, Object> submit(String studentId, String type, FreePracticeSubmitDTO dto, PlanTask task) {
        if (!Set.of("GRAMMAR", "LISTENING", "READING", "VOCABULARY").contains(type)) throw new IllegalArgumentException("练习类型无效");
        if (dto == null || dto.getPracticeId() == null || !dto.getPracticeId().matches("[A-Za-z0-9-]{1,64}"))
            throw new IllegalArgumentException("请重新加载练习并使用有效的练习编号提交");
        if (dto.getAnswers() == null || (dto.getAnswers().isEmpty() && !"LISTENING".equals(type)) || dto.getAnswers().size() > 50
                || dto.getAnswers().stream().anyMatch(a -> a == null || !a.trim().matches("(?i)[A-Z]")))
            throw new IllegalArgumentException("请选择有效答案");
        if (dto.getDuration() != null && (dto.getDuration() < 0 || dto.getDuration() > 1440)) throw new IllegalArgumentException("练习时长无效");
        List<String> answers = dto.getAnswers().stream().map(a -> a.trim().toUpperCase(Locale.ROOT)).toList();
        // 听力任务按本轮练习编号幂等，显式重练可以提交新一轮，旧轮不能完成新轮任务。
        boolean listeningTask = task != null && "LISTENING".equals(type);
        String submissionId = task == null || listeningTask ? dto.getPracticeId() : task.getId().toString();
        var claim = operations.claim(studentId, (task == null ? "FREE_SUBMIT:" : "TASK_SUBMIT:") + type,
                submissionId,
                dto.getPracticeId() + "\n" + JSON.toJSONString(answers), false);
        if (listeningTask) {
            OperationRequest startKey = new OperationRequest();
            startKey.setStudentId(studentId); startKey.setScope("TASK_START"); startKey.setRequestId(task.getId().toString());
            // 使用当前读，避免提交请求等待学生锁时仍读到重练前的事务快照。
            OperationRequest started = requests.lock(startKey);
            if (started == null || !"COMPLETED".equals(started.getStatus()) || started.getResultJson() == null
                    || !dto.getPracticeId().equals(JSON.parseObject(started.getResultJson()).getString("practiceId")))
                throw new RequestConflictException("听力练习已重置，请刷新后提交当前一轮的作答");
            // 兼容升级前按任务编号保存的提交账本，同一旧轮重复提交仍返回已保存的结果。
            if (!claim.replayed() && "COMPLETED".equals(task.getStatus())) {
                startKey.setScope("TASK_SUBMIT:LISTENING");
                OperationRequest legacy = requests.select(startKey);
                if (legacy != null && "COMPLETED".equals(legacy.getStatus()) && legacy.getResultJson() != null
                        && OperationRequestService.hash(dto.getPracticeId() + "\n" + JSON.toJSONString(answers)).equals(legacy.getFingerprint())) {
                    operations.complete(claim.request(), legacy.getResultJson());
                    Map<String, Object> replay = JSON.parseObject(legacy.getResultJson());
                    replay.put("replayed", true);
                    return replay;
                }
            }
        }
        if (claim.replayed()) {
            Map<String, Object> replay = JSON.parseObject(claim.request().getResultJson());
            replay.put("replayed", true);
            return replay;
        }
        OperationRequest issued = new OperationRequest();
        issued.setStudentId(studentId); issued.setScope("FREE_ISSUE:" + type); issued.setRequestId(dto.getPracticeId());
        OperationRequest row = requests.select(issued);
        if (row == null || !"COMPLETED".equals(row.getStatus())) throw new ResourceNotFoundException("练习不存在或不属于当前账号");
        JSONObject snapshot = JSON.parseObject(row.getResultJson());
        if (!Objects.equals(snapshot.getLong("taskId"), task == null ? null : task.getId()))
            throw new IllegalArgumentException("练习与提交任务不匹配，请重新开始任务");
        if (task != null) task = taskCompletion.requireOpen(task.getId(), studentId, type);
        if (snapshot.getLongValue("expiresAt") <= Instant.now().toEpochMilli()) throw new IllegalArgumentException("练习已过期，请重新加载");
        List<JSONObject> questions = snapshot.getJSONArray("questions").toJavaList(JSONObject.class);
        if (answers.size() != questions.size()) throw new IllegalArgumentException("作答数量与发放题目不一致");
        if (questions.isEmpty()) {
            if (!"PLAYBACK_ONLY".equals(snapshot.getString("mode"))) throw new IllegalArgumentException("练习没有有效题目");
            LearningRecord record = new LearningRecord(); record.setStudentId(studentId); record.setTaskType(type);
            record.setTaskId(task == null ? null : task.getId()); record.setDuration(dto.getDuration());
            record.setContent(task == null ? "听力材料播放" : task.getTaskTitle());
            record.setAiFeedback("已记录音频播放；缺少原题或原文，本次不评分，不更新能力与掌握度。");
            if (records.insert(record) != 1) throw new IllegalStateException("播放记录保存失败");
            if (task != null) taskCompletion.complete(task, record);
            Map<String, Object> result = new LinkedHashMap<>(Map.of("record", record, "evaluation",
                    Map.of("mode", "PLAYBACK_ONLY", "aiFeedback", record.getAiFeedback()), "points", 0, "replayed", false));
            operations.complete(claim.request(), JSON.toJSONString(result)); return result;
        }
        int correct = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        Set<String> weaknesses = new LinkedHashSet<>();
        List<demo16.backend.dto.MasteryDeltaDTO> deltas = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            JSONObject q = questions.get(i);
            if (answers.get(i).charAt(0) - 'A' >= q.getJSONArray("options").size()) throw new IllegalArgumentException("作答选项不存在");
            boolean right = answers.get(i).equals(q.getString("answer"));
            if (right) correct++;
            String explanation = q.getString("explanation");
            if (explanation == null) explanation = q.getString("analysis");
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("questionId", i + 1); detail.put("correct", right); detail.put("userAnswer", answers.get(i));
            detail.put("correctAnswer", q.getString("answer")); detail.put("analysis", Objects.toString(explanation, "暂无解析"));
            detail.put("evidenceQuote", q.getString("evidenceQuote"));
            detail.put("knowledgePoint", q.getString("knowledgePoint"));
            details.add(detail);
            if (q.getString("knowledgeId") != null) {
                var delta = mastery.updateMasteryWithDelta(studentId, q.getString("knowledgeId"), right ? 1 : 0, 1, q.getInteger("difficulty"));
                if (delta == null) throw new IllegalStateException("知识点掌握度保存失败");
                delta.setKnowledgeName(q.getString("knowledgePoint")); deltas.add(delta);
            }
            if (!right) {
                String hint = q.getString("knowledgePoint");
                if (hint != null && !hint.isBlank()) weaknesses.add(hint);
                WrongQuestion saved = wrongs.recordWrong(studentId, WrongQuestion.SOURCE_TASK_SUBMIT, q.getLong("sourceQuestionId"),
                        Objects.toString(q.get("repracticeStem"), q.getString("stem")),
                        JSON.toJSONString(q.get("options")), answers.get(i), q.getString("answer"), explanation,
                        hint, q.getInteger("difficulty"), type, snapshot.getLong("materialId"));
                if (saved == null)
                    throw new IllegalStateException("错题保存失败");
            }
        }
        int score = correct * 100 / questions.size();
        String feedback = "本次答对 " + correct + "/" + questions.size() + " 题，正确率 " + score + "%。“逐题反馈”提供本次题目的标准答案与解析。"
                + (correct < questions.size() ? "建议先重读错题解析，再完成错题重练。" : "本次练习已完成，可尝试新的题目巩固。");
        Map<String, Object> evaluation = new LinkedHashMap<>();
        evaluation.put("score", score); evaluation.put("correctCount", correct); evaluation.put("totalCount", questions.size());
        evaluation.put("weakPoints", JSON.toJSONString(weaknesses)); evaluation.put("aiFeedback", feedback); evaluation.put("details", details);
        evaluation.put("masteryDelta", deltas);
        LearningRecord record = new LearningRecord();
        record.setStudentId(studentId); record.setTaskType(type);
        record.setTaskId(task == null ? null : task.getId());
        record.setContent(task == null ? "自由练习 " + dto.getPracticeId() : task.getTaskTitle());
        record.setScore(score); record.setCorrectCount(correct); record.setTotalCount(questions.size()); record.setDuration(dto.getDuration());
        record.setAiFeedback(feedback); record.setWeakPoints(JSON.toJSONString(weaknesses));
        if (records.insert(record) != 1) throw new IllegalStateException("学习记录保存失败");
        reflection.updateFromTaskResult(studentId, type, score);
        if (task != null) taskCompletion.complete(task, record);
        int points = incentives.awardTaskPoints(studentId, type, task == null ? null : task.getId(), score);
        Map<String, Object> result = new LinkedHashMap<>(Map.of("evaluation", evaluation, "record", record, "points", points, "replayed", false));
        operations.complete(claim.request(), JSON.toJSONString(result));
        return result;
    }
}
