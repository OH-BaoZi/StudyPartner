package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.dto.VocabularyReviewDTO;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.Word;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.WordMapper;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.word.WordReviewService;
import demo16.backend.service.wrong.WrongQuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@RequiredArgsConstructor
public class VocabularySubmissionService {
    private final OperationRequestService operations;
    private final WordMapper words;
    private final WordReviewService reviews;
    private final WrongQuestionService wrongs;
    private final LearningRecordService records;
    private final PlanReflectionService reflection;
    private final TaskCompletionService taskCompletion;
    private final demo16.backend.mapper.OperationRequestMapper requests;
    private final demo16.backend.service.IncentiveService incentives;

    @Transactional
    public List<Word> issueTask(String studentId, Long taskId, List<Word> material) {
        if (material == null || material.isEmpty() || material.size() > 100)
            throw new IllegalArgumentException("词汇任务没有有效词汇，请重新开始");
        var claim = operations.claim(studentId, "VOCAB_TASK_ISSUE", taskId.toString(), "VOCABULARY", false);
        taskCompletion.requireOpen(taskId, studentId, "VOCABULARY");
        if (claim.replayed()) return JSON.parseArray(claim.request().getResultJson(), Word.class);
        operations.complete(claim.request(), JSON.toJSONString(material));
        return material;
    }

    @Transactional
    public Map<String, Object> submit(String studentId, VocabularyReviewDTO dto) {
        if (dto == null || dto.getResults() == null || dto.getResults().isEmpty() || dto.getResults().size() > 100)
            throw new IllegalArgumentException("请提交1至100条有效词汇训练结果");
        if (dto.getDuration() != null && (dto.getDuration()<0 || dto.getDuration()>1440)) throw new IllegalArgumentException("学习时长无效");
        Set<Long> ids = new HashSet<>();
        for (var item : dto.getResults()) {
            if (item == null || item.getWordId() == null || !ids.add(item.getWordId()) || item.getQuality() == null
                    || item.getQuality() < 0 || item.getQuality() > 5) throw new IllegalArgumentException("词汇结果无效或含重复词汇");
        }
        // 排序使网络重试不因列表序变化而重复写入。
        dto.setResults(dto.getResults().stream().sorted(Comparator.comparing(VocabularyReviewDTO.Item::getWordId)).toList());
        if (dto.getRequestId() == null || !dto.getRequestId().matches("[A-Za-z0-9_.:-]{1,128}"))
            throw new IllegalArgumentException("请求标识无效");
        var claim = operations.claim(studentId, dto.getTaskId() == null ? "VOCAB_REVIEW" : "VOCAB_TASK_SUBMIT",
                dto.getTaskId() == null ? dto.getRequestId() : dto.getTaskId().toString(),
                JSON.toJSONString(Map.of("completed", dto.isCompleted(), "results", dto.getResults())), false);
        if (claim.replayed()) {
            Map<String, Object> replay = JSON.parseObject(claim.request().getResultJson()); replay.put("replayed", true); return replay;
        }
        PlanTask task = null;
        if (dto.getTaskId() != null) {
            if (!dto.isCompleted()) throw new IllegalArgumentException("计划词汇任务须一次性提交完整结果");
            task = taskCompletion.requireOpen(dto.getTaskId(), studentId, "VOCABULARY");
            OperationRequest key = new OperationRequest(); key.setStudentId(studentId);
            key.setScope("VOCAB_TASK_ISSUE"); key.setRequestId(dto.getTaskId().toString());
            OperationRequest issued = requests.select(key);
            if (issued == null || !"COMPLETED".equals(issued.getStatus())) throw new IllegalArgumentException("请先开始词汇任务");
            Set<Long> issuedIds = new HashSet<>();
            for (Word word : JSON.parseArray(issued.getResultJson(), Word.class)) issuedIds.add(word.getId());
            if (!issuedIds.equals(ids)) throw new IllegalArgumentException("作答词汇与任务发放词汇不一致");
        }
        Map<Long, Word> trusted = new HashMap<>();
        for (var item : dto.getResults()) {
            Word word = words.selectById(item.getWordId());
            if (word == null) throw new IllegalArgumentException("词汇不存在，请重新加载训练");
            trusted.put(word.getId(), word);
        }
        int known = 0, wrong = 0;
        for (var item : dto.getResults()) {
            reviews.recordResult(studentId, item.getWordId(), item.getQuality());
            if (item.getQuality() >= 4) known++;
            if (item.getQuality() < 3) {
                Word word = trusted.get(item.getWordId());
                if (wrongs.recordWrong(studentId, WrongQuestion.SOURCE_WORD_TRAIN, word.getId(), "【单词】" + word.getWord(),
                        null, "不认识", word.getTranslation(), null, null, null) == null) throw new IllegalStateException("词汇错题保存失败");
                wrong++;
            }
        }
        int total = dto.getResults().size();
        Map<String, Object> result = new LinkedHashMap<>(Map.of("processed", total, "wrongRecorded", wrong, "replayed", false));
        if (dto.isCompleted()) {
            LearningRecord record = new LearningRecord(); record.setStudentId(studentId); record.setTaskType("VOCABULARY");
            record.setTaskId(task == null ? null : task.getId());
            record.setContent(task == null ? "词汇自评复习" : task.getTaskTitle());
            record.setAiFeedback("本次为自报认识程度，用于间隔复习调度，不是客观测验，不更新六维能力评分。");
            record.setScore(null); record.setDuration(dto.getDuration());
            if (records.insert(record) != 1) throw new IllegalStateException("词汇学习记录保存失败");
            if (task != null) {
                taskCompletion.complete(task, record);
                result.put("points", 0);
            }
            result.put("record", record);
        }
        operations.complete(claim.request(), JSON.toJSONString(result));
        return result;
    }
}
