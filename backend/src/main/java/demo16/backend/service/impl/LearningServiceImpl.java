package demo16.backend.service.impl;

import demo16.backend.agent.FunctionDispatcher;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.*;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.Word;
import demo16.backend.mapper.LearningMaterialMapper;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.mapper.WordMapper;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.LearningService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.LearningMemoryService;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.application.student.StudentProfileService;
import com.alibaba.fastjson2.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.apache.commons.lang3.math.NumberUtils.toInt;

@Service
@Slf4j
public class LearningServiceImpl implements LearningService {


    @Autowired
    private PlanTaskMapper planTaskMapper;
    @Autowired
    private LearningRecordMapper learningRecordMapper;
    @Autowired
    private LearningPlanMapper learningPlanMapper;
    @Autowired
    private FunctionDispatcher functionDispatcher;
    @Autowired
    private WordMapper wordMapper;
    @Autowired
    private LearningMaterialMapper learningMaterialMapper;
    @Autowired
    private KnowledgeMasteryService knowledgeMasteryService;
    @Autowired
    private PlanReflectionService planReflectionService;
    @Autowired
    private LearningMemoryService learningMemoryService;
    @Autowired
    private LearningWorkflowStateService learningWorkflowStateService;
    @Autowired
    private StudentProfileService studentProfileService;
    @Autowired private demo16.backend.service.learning.ExpressionSubmissionService expressions;
    @Autowired
    private demo16.backend.service.learning.FreePracticeService freePractices;
    @Autowired
    private demo16.backend.service.learning.VocabularySubmissionService vocabularySubmissions;
    @Autowired private demo16.backend.service.chat.OperationRequestService operations;

    //设置默认分类
    private static final Map<String, String> SECTION_NAME = new HashMap<>();
    static {
        SECTION_NAME.put("VOCABULARY", "背单词");
        SECTION_NAME.put("LISTENING", "听力训练");
        SECTION_NAME.put("READING", "阅读理解");
        SECTION_NAME.put("SPEAKING", "口语陪练");
        SECTION_NAME.put("GRAMMAR", "语法练习");
    }


    public LearningServiceImpl(LearningPlanMapper learningPlanMapper, PlanTaskMapper planTaskMapper) {
        this.learningPlanMapper = learningPlanMapper;
        this.planTaskMapper = planTaskMapper;
    }

    //获取目前学生正在使用的学习计划
    @Override
    public PlanOverviewDTO getActivePlanOverview(String studentId) {
        log.info("获取学生{}的活跃计划总览", studentId);

        LearningPlan plan = learningPlanMapper.selectPlanByStudentId(studentId);
        if (plan == null) {
            log.warn("学生{}暂无使用中计划", studentId);
            return null;
        }

        //构建学习计划总览
        PlanOverviewDTO overview = new PlanOverviewDTO();
        overview.setPlan(plan);
        overview.setSections(getPlanSections(plan.getId(), studentId));

        int total = 0, completed = 0;
        //获取学习计划完成情况
        for (PlanSectionDTO s : overview.getSections()) {
            total += s.getTotalCount();
            completed+= s.getCompletedCount();
        }
        overview.setTotalTasks(total);
        overview.setCompletedTasks(completed);
        //设置完成率
        overview.setOverallProgress(total > 0 ? (int)(completed * 100.0 / total) : 0);
        return overview;
    }

    //获取学习分区的统计
    @Override
    public List<PlanSectionDTO> getPlanSections(Long planId, String studentId) {
        log.info("获取计划 {} 的分区统计", planId);

        requireOwnedPlan(planId, studentId);

        List<Map<String, Object>> rows = planTaskMapper.countByPlanAndStudentGroupByType(planId, studentId);
        List<PlanSectionDTO> sections = new ArrayList<>();

        for (Map<String, Object> row : rows) {
            PlanSectionDTO s = new PlanSectionDTO();
            String taskType = (String) row.get("taskType");
            s.setTaskType(taskType);
            s.setSectionName(SECTION_NAME.getOrDefault(taskType, taskType));

            int total = toInt(row.get("total"));
            int completed = toInt(row.get("completed"));
            int inProgress = toInt(row.get("inProgress"));
            int pending = toInt(row.get("pending"));

            s.setTotalCount(total);
            s.setCompletedCount(completed);
            s.setInProgressCount(inProgress);
            s.setPendingCount(pending);
            s.setProgress(total > 0 ? (int)(completed * 100.0 / total) : 0);
            sections.add(s);
        }
        return sections;
    }

    @Override
    public List<PlanTask> getTasksBySection(TaskQueryDTO query, String studentId) {
        //查询学习计划分区任务
        log.info("查询分区任务：planId={},taskType={}", query.getPlanId(), query.getTaskType());
        requireOwnedPlan(query.getPlanId(), studentId);
        return planTaskMapper.selectByPlanIdAndTypeOwned(
                query.getPlanId(),
                studentId,
                query.getTaskType(),
                query.getWeekNumber(),
                query.getDayNumber(),
                query.getStatus()
        );
    }

    @Override
    public Object getTaskDetail(Long taskId, String studentId) {
        PlanTask task = planTaskMapper.selectByIdAndStudentId(taskId, studentId);
        if (task == null) throw new ResourceNotFoundException("任务不存在");
        return task;
    }

    @Override
    @Transactional
    public TaskResultDTO startTask(StartTaskDTO dto) {
        log.info("学生 {} 开始任务 {}", dto.getStudentId(), dto.getTaskId());

        var claim = operations.claim(dto.getStudentId(), "TASK_START", dto.getTaskId().toString(), dto.getTaskId().toString(), false);
        PlanTask task = planTaskMapper.selectOwnedForUpdate(dto.getTaskId(), dto.getStudentId());
        if (task == null) throw new ResourceNotFoundException("任务不存在");

        if ("COMPLETED".equals(task.getStatus())) throw new demo16.backend.common.RequestConflictException("任务已完成，请查看学习记录");
        LearningPlan active = requireOwnedPlan(task.getPlanId(), dto.getStudentId());
        if (!Boolean.TRUE.equals(active.getIsActive()) || "SKIPPED".equals(task.getStatus()))
            throw new demo16.backend.common.RequestConflictException("计划已调整，请刷新学习中心");
        if (claim.replayed()) {
            TaskResultDTO saved = JSON.parseObject(claim.request().getResultJson(), TaskResultDTO.class);
            if ("VOCABULARY".equals(task.getTaskType())) {
                // 旧测验快照需重新发放单词；已有单词快照保持原词表并补齐发放账本。
                if (saved.getMaterial() instanceof List<?> words && !words.isEmpty()) {
                    issueVocabularyTask(task, saved);
                    operations.complete(claim.request(), JSON.toJSONString(saved));
                    return saved;
                }
            } else if (expressions.matchesTaskMode(task, saved)) return saved;
        }

        StudentProfile profile = null;
        try {
            profile = "GRAMMAR".equals(task.getTaskType())
                    ? studentProfileService.getForGeneration(task.getStudentId())
                    : studentProfileService.getLatestByStudentId(task.getStudentId());
        } catch (Exception e) {
            if ("GRAMMAR".equals(task.getTaskType())) throw e;
            log.warn("获取学生学情失败，使用通用难度出题: {}", e.getMessage());
        }
        if (java.util.Set.of("SPEAKING", "WRITING").contains(task.getTaskType())) {
            TaskResultDTO expression = expressions.prepareTask(task, profile);
            if (planTaskMapper.updateTaskStatusOwned(task.getId(), dto.getStudentId(), "IN_PROGRESS", null) != 1)
                throw new IllegalStateException("任务状态保存失败");
            operations.complete(claim.request(), JSON.toJSONString(expression));
            return expression;
        }
        TaskResultDTO prepared = functionDispatcher.dispatchPrepare(task, profile);
        if ("VOCABULARY".equals(task.getTaskType())) {
            issueVocabularyTask(task, prepared);
        } else if (java.util.Set.of("GRAMMAR", "LISTENING", "READING").contains(task.getTaskType())) {
            Map<String, Object> issued = freePractices.issue(dto.getStudentId(), task.getTaskType(), prepared.getQuestions(), prepared.getMaterial() == null ? Map.of() : JSON.parseObject(JSON.toJSONString(prepared.getMaterial())), task.getId());
            prepared.setPracticeId(issued.get("practiceId").toString());
            prepared.setQuestions(JSON.<Map<String, Object>>parseArray(JSON.toJSONString(issued.get("questions")), (java.lang.reflect.Type) Map.class));
        }

        if (planTaskMapper.updateTaskStatusOwned(task.getId(), dto.getStudentId(), "IN_PROGRESS", null) == 0)
            throw new ResourceNotFoundException("任务不存在");
        operations.complete(claim.request(), JSON.toJSONString(prepared));
        return prepared;
    }

    private void issueVocabularyTask(PlanTask task, TaskResultDTO prepared) {
        List<Word> words = JSON.parseArray(JSON.toJSONString(prepared.getMaterial()), Word.class);
        prepared.setMaterial(vocabularySubmissions.issueTask(task.getStudentId(), task.getId(), words));
        prepared.setQuestions(null);
        prepared.setPracticeId(null);
    }

    @Override
    public LearningRecord submitTask(SubmitTaskDTO dto) {
        log.info("学生 {} 提交任务 {}", dto.getStudentId(), dto.getTaskId());

        PlanTask task = planTaskMapper.selectByIdAndStudentId(dto.getTaskId(), dto.getStudentId());
        if (task == null) throw new ResourceNotFoundException("任务不存在");
        if (java.util.Set.of("GRAMMAR", "LISTENING", "READING", "VOCABULARY", "WRITING", "TRANSLATION", "SPEAKING").contains(task.getTaskType()))
            throw new IllegalArgumentException("请使用可信练习提交接口");
        if ("COMPLETED".equalsIgnoreCase(task.getStatus())) {
            LearningRecord existing = learningRecordMapper.selectLatestByTaskAndStudent(
                    dto.getTaskId(), dto.getStudentId());
            if (existing != null) return existing;
            throw new IllegalStateException("任务已完成但缺少学习记录，请执行数据修复");
        }

        Map<String, Object> evaluation = functionDispatcher.dispatchEvaluate(task, dto);

        LearningRecord record = new LearningRecord();
        record.setStudentId(dto.getStudentId());
        record.setTaskId(dto.getTaskId());
        record.setTaskType(task.getTaskType());
        record.setContent(task.getTaskTitle());
        record.setScore((Integer) evaluation.get("score"));
        record.setDuration(dto.getDuration());
        record.setCorrectCount((Integer) evaluation.get("correctCount"));
        record.setTotalCount((Integer) evaluation.get("totalCount"));
        record.setWeakPoints((String) evaluation.get("weakPoints"));
        record.setAiFeedback((String) evaluation.get("aiFeedback"));
        learningRecordMapper.insertRecord(record);
        recordTaskMemory(record);

        // 知识图谱掌握度更新：按评估返回的薄弱点文本匹配图谱节点
        try {
            String weakPointsJson = record.getWeakPoints();
            if (weakPointsJson != null && !weakPointsJson.isBlank() && !"[]".equals(weakPointsJson.trim())) {
                List<String> weakPoints = JSON.parseArray(weakPointsJson).toJavaList(String.class);
                int correct = record.getCorrectCount() != null ? record.getCorrectCount() : 0;
                int total = record.getTotalCount() != null ? record.getTotalCount() : 0;
                knowledgeMasteryService.updateByWeakPoints(dto.getStudentId(), weakPoints, correct, total);
            }
        } catch (Exception e) {
            log.warn("掌握度更新失败（不影响任务提交）: {}", e.getMessage());
        }

        if (planTaskMapper.updateTaskStatusOwned(
                task.getId(), dto.getStudentId(), "COMPLETED", record.getScore()) == 0) {
            throw new ResourceNotFoundException("任务不存在");
        }
        learningWorkflowStateService.markAfterTask(task.getPlanId(), dto.getStudentId());

        updateProfileAfterTask(record);

        // 反思闭环：若该计划全部任务已完成，自动基于学习表现重新诊断学情
        try {
            planReflectionService.checkAndReflect(task.getPlanId(), dto.getStudentId());
        } catch (Exception e) {
            log.warn("计划反思触发失败（不影响任务提交）: {}", e.getMessage());
        }
        return record;
    }

    //接受前端的语音并且记录
    @Override
    @Transactional
    public LearningRecord submitSpeech(SpeechSubmissionDTO dto) {
        throw new IllegalArgumentException("请通过服务端口语文本评价接口提交，客户端评分不作为学习依据");
    }

    private void updateProfileAfterTask(LearningRecord record) {
        if (record.getScore() == null) return;
        try {
            planReflectionService.updateFromTaskResult(
                    record.getStudentId(), record.getTaskType(), record.getScore());
        } catch (Exception e) {
            log.warn("任务完成后学情更新失败（不影响任务提交）: {}", e.getMessage());
        }
    }

    private void recordTaskMemory(LearningRecord record) {
        try {
            learningMemoryService.recordTaskSummary(record.getStudentId(), record.getTaskId(),
                    record.getTaskType(), record.getScore(), record.getAiFeedback(), record.getWeakPoints());
        } catch (Exception e) {
            log.warn("任务后长期记忆写入失败（不影响任务提交）: {}", e.getMessage());
        }
    }

    @Override
    public List<LearningRecord> getRecords(String studentId, Integer limit) {
        if (limit == null || limit <= 0) limit = 20;
        return learningRecordMapper.selectRecentByStudent(studentId, limit);
    }

    private LearningPlan requireOwnedPlan(Long planId, String studentId) {
        LearningPlan plan = learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) throw new ResourceNotFoundException("学习计划不存在");
        return plan;
    }

    @Override
    public List<Word> getRandomWords(String category, int count) {
        log.info("获取随机单词: category={}, count={}", category, count);
        if (category == null || category.trim().isEmpty()) {
            category = "CET4";
        }
        if (count <= 0) count = 80;
        if (count > 500) count = 500;
        return wordMapper.selectRandomByCategory(category, count);
    }

    @Override
    public List<LearningMaterial> getListeningMaterials(String category) {
        log.info("获取听力材料列表: category={}", category);
        List<LearningMaterial> all = learningMaterialMapper.selectByType("LISTENING");
        if (category != null && !category.trim().isEmpty() && !"ALL".equalsIgnoreCase(category)) {
            return all.stream()
                    .filter(m -> category.equals(m.getCategory()))
                    .collect(java.util.stream.Collectors.toList());
        }
        return all;
    }

    @Override
    public List<String> getListeningYears() {
        log.info("获取听力材料年份列表");
        List<LearningMaterial> all = learningMaterialMapper.selectByType("LISTENING");
        return all.stream()
                .map(m -> {
                    // 从标题中提取年份，如 "CET4 2023年12月 第1套 听力真题" -> "2023"
                    String title = m.getTitle();
                    java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{4})年").matcher(title);
                    return matcher.find() ? matcher.group(1) : null;
                })
                .filter(java.util.Objects::nonNull)
                .distinct()
                .sorted((a, b) -> b.compareTo(a)) // 降序，最新年份在前
                .collect(java.util.stream.Collectors.toList());
    }

    @Override
    public LearningMaterial getMaterialById(Long id) {
        log.info("获取听力材料详情: id={}", id);
        // 使用 selectBatchIds 查询单个
        List<LearningMaterial> list = learningMaterialMapper.selectBatchIds(java.util.List.of(id));
        return list.isEmpty() ? null : list.get(0);
    }

    private int toInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(o.toString()); } catch (Exception e) { return 0; }
    }
}
