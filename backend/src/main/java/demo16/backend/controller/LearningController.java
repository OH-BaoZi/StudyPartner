package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.*;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.Word;
import demo16.backend.entity.WrongQuestion;
import com.alibaba.fastjson2.JSON;
import demo16.backend.function.GrammarTool;
import demo16.backend.function.ListeningTool;
import demo16.backend.function.SpeakingTool;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.vo.learning.LearningRecordVO;
import demo16.backend.application.learning.LearningStatisticsService;
import demo16.backend.service.AI.AIService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
import demo16.backend.service.DiagnosisService;
import demo16.backend.service.IncentiveService;
import demo16.backend.service.LearningService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Component
@Tag(name = "学习模块管理", description = "计划-分区-任务三层调度")
public class LearningController {

    @Autowired
    private LearningService learningService;

    @Autowired
    private ListeningTool listeningTool;

    @Autowired
    private SpeakingTool speakingTool;

    @Autowired
    private GrammarTool grammarTool;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private LearningStatisticsService learningStatisticsService;

    @Autowired
    private IncentiveService incentiveService;

    @Autowired
    private AIService aiService;

    @Autowired
    private demo16.backend.ai.context.PromptContextService promptContextService;

    @Autowired
    private demo16.backend.service.word.WordReviewService wordReviewService;

    @Autowired
    private demo16.backend.service.wrong.WrongQuestionService wrongQuestionService;

    @Autowired
    private DiagnosisService diagnosisService;
    @Autowired
    private demo16.backend.application.student.StudentProfileService studentProfileService;

    @Autowired
    private PlanReflectionService planReflectionService;

    @Autowired
    private CurrentUser currentUser;
    @Autowired(required = false)
    private AiGenerationMetricsService generationMetrics;

    @Autowired
    private demo16.backend.service.learning.FreePracticeService freePractices;

    @Autowired
    private demo16.backend.service.learning.VocabularySubmissionService vocabularySubmissions;

    @Autowired private demo16.backend.service.learning.ExpressionSubmissionService expressions;
    @Autowired private demo16.backend.service.learning.ObjectiveContentService objectiveContent;
    @Autowired private demo16.backend.service.learning.ListeningContentService listeningContent;
    @Autowired private demo16.backend.service.plan.PlanTaskMaterializer taskMaterializer;

    @GetMapping("/tasks/today")
    public Result todayTasks() {
        return Result.success(taskMaterializer.today(currentUser.requiredStudentId()));
    }

    @GetMapping("/plan/{studentId}")
    public Result getPlanOverview(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        log.info("获取计划总览: {}", studentId);
        PlanOverviewDTO overview = learningService.getActivePlanOverview(studentId);
        if (overview == null) return Result.notFound("暂无活跃学习计划");
        return Result.success(overview);
    }

    @GetMapping("/plan/{planId}/sections")
    public Result getSections(@PathVariable Long planId) {
        log.info("获取分区列表: {}", planId);
        List<PlanSectionDTO> sections = learningService.getPlanSections(
                planId, currentUser.requiredStudentId());
        return Result.success(sections);
    }

    @GetMapping("/section/tasks")
    public Result getTasksBySection(TaskQueryDTO query) {
        log.info("查询分区任务: planId={}, type={}", query.getPlanId(), query.getTaskType());
        List<PlanTask> tasks = learningService.getTasksBySection(
                query, currentUser.requiredStudentId());
        return Result.success(tasks);
    }

    @GetMapping("/task/{taskId}")
    public Result getTaskDetail(@PathVariable Long taskId) {
        log.info("获取任务详情: {}", taskId);
        return Result.success(learningService.getTaskDetail(taskId, currentUser.requiredStudentId()));
    }

    @PostMapping("/start")
    public Result startTask(@RequestBody StartTaskDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        log.info("开始任务: {}", dto.getTaskId());
        TaskResultDTO result = learningService.startTask(dto);
        return Result.success(result);
    }

    @PostMapping("/submit")
    public Result submitTask(@RequestBody SubmitTaskDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        log.info("提交任务: {}", dto.getTaskId());
        Object detail = learningService.getTaskDetail(dto.getTaskId(), dto.getStudentId());
        if (detail instanceof PlanTask task && Set.of("GRAMMAR", "LISTENING", "READING", "VOCABULARY").contains(task.getTaskType())) {
            var result = freePractices.submitTask(dto.getStudentId(), dto);
            return Result.success(result);
        }
        LearningRecord record = learningService.submitTask(dto);

        // 发放积分奖励
        int points = 0;
        try {
            String taskType = record.getTaskType() != null ? record.getTaskType() : "TASK";
            int score = record.getScore() != null ? record.getScore() : 0;
            points = incentiveService.awardTaskPoints(dto.getStudentId(), taskType, dto.getTaskId(), score);
        } catch (Exception e) {
            log.warn("积分发放失败: {}", e.getMessage());
        }

        return Result.success(Map.of("record", record, "points", points));
    }

    @GetMapping("/records/{studentId}")
    public Result<List<LearningRecordVO>> getRecords(@PathVariable String studentId,
                             @RequestParam(required = false) Integer limit) {
        studentId = currentUser.requiredStudentId();
        List<LearningRecord> records = learningService.getRecords(studentId, limit);
        return Result.success(records.stream().map(LearningRecordVO::from).toList());
    }

    @PostMapping("/speaking/submit")
    public Result submitSpeech(@RequestBody SpeechSubmissionDTO dto){
        throw new IllegalArgumentException("请通过口语文本评价接口提交，客户端评分不作为学习依据");
    }

    @GetMapping("/vocabulary/random")
    public Result getRandomWords(@RequestParam(defaultValue = "CET4") String category,
                                 @RequestParam(defaultValue = "80") int count) {
        log.info("获取随机单词: category={}, count={}", category, count);
        List<Word> words = learningService.getRandomWords(category, count);
        return Result.success(words);
    }

    /**
     * SM-2 复习队列：到期复习词优先 + 新词补位（Phase C3 接入词汇训练页）。
     */
    public Result getVocabularyReviewQueue(String category, Integer size) {
        String studentId = currentUser.requiredStudentId();
        log.info("构造单词复习队列: studentId={}, category={}, size={}", studentId, category, size);
        return Result.success(wordReviewService.buildReviewQueue(studentId, category,
                size == null || size <= 0 ? 20 : Math.min(size, 50)));
    }

    /**
     * 词训练结果回写：逐词记录 SM-2 调度；"不认识"的词同时进错题本（WORD_TRAIN 来源）。
     * body: { results: [{wordId, quality, word, meaning}] }，quality 1=不认识 3=模糊 5=认识
     */
    public Result submitVocabularyReviewResult(@RequestBody VocabularyReviewDTO body) {
        String studentId = currentUser.requiredStudentId();
        var result = vocabularySubmissions.submit(studentId, body);
        if (body.getTaskId() != null && !Boolean.TRUE.equals(result.get("replayed"))) {
            Object detail = learningService.getTaskDetail(body.getTaskId(), studentId);
            if (detail instanceof PlanTask task) planReflectionService.checkAndReflect(task.getPlanId(), studentId);
        }
        return Result.success(result);
    }

    private Long toLong(Object v) {
        if (v instanceof Number n) return n.longValue();
        try {
            return v == null ? null : Long.parseLong(String.valueOf(v));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer toInteger(Object v) {
        if (v instanceof Number n) return n.intValue();
        try {
            String s = v == null ? null : String.valueOf(v).trim();
            return s == null || s.isEmpty() ? null : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    // -------------------- 听力材料相关接口 --------------------

    @GetMapping("/listening/materials")
    public Result getListeningMaterials(@RequestParam(required = false, defaultValue = "CET4") String category) {
        log.info("获取听力材料列表: category={}", category);
        List<LearningMaterial> materials = learningService.getListeningMaterials(category);
        return Result.success(materials);
    }

    @GetMapping("/listening/years")
    public Result getListeningYears() {
        log.info("获取听力材料年份列表");
        List<String> years = learningService.getListeningYears();
        return Result.success(years);
    }

    @GetMapping("/listening/material/{id}")
    public Result getMaterialDetail(@PathVariable Long id) {
        log.info("获取听力材料详情: id={}", id);
        LearningMaterial material = learningService.getMaterialById(id);
        if (material == null) return Result.notFound("听力材料不存在");
        return Result.success(material);
    }

    // -------------------- AI 听力题目生成与评估 --------------------

    /**
     * AI 生成听力题目（供自由模式使用）
     */
    @PostMapping("/listening/generate-questions")
    public Result generateListeningQuestions(@RequestBody Map<String, Object> body) {
        String title = (String) body.getOrDefault("title", "英语听力练习");
        String category = (String) body.getOrDefault("category", "CET4");
        Map<String, Object> materialContext = Map.of();
        if (body.containsKey("materialId")) {
            Long materialId = toLong(body.get("materialId"));
            if (materialId == null || materialId <= 0) throw new IllegalArgumentException("听力材料编号无效");
            LearningMaterial material = learningService.getMaterialById(materialId);
            if (material == null || !Boolean.TRUE.equals(material.getIsPublished())
                    || !"LISTENING".equals(material.getMaterialType())) {
                return Result.notFound("听力材料不存在或已下架");
            }
            title = material.getTitle();
            category = material.getCategory();
            materialContext = Map.of("materialId", materialId);
        }
        String taskName = (String) body.getOrDefault("taskName", title);
        String mode = demo16.backend.util.LearningTaskMode.resolve("LISTENING", taskName);
        String studentId = currentUser.requiredStudentId();
        Long materialId = toLong(body.get("materialId"));
        if (materialId == null) throw new IllegalArgumentException("请选择有效听力材料");
        var prepared = new java.util.LinkedHashMap<>(listeningContent.prepare(learningService.getMaterialById(materialId), str(body.get("taskName"))));
        var questions = JSON.<Map<String, Object>>parseArray(JSON.toJSONString(prepared.remove("questions")), (java.lang.reflect.Type)Map.class);
        return Result.success(freePractices.issue(studentId, "LISTENING", questions, prepared));
    }

    /**
     * AI 评估听力答案（供自由模式使用）
     */
    @PostMapping("/listening/evaluate-answers")
    public Result evaluateListeningAnswers(@RequestBody FreePracticeSubmitDTO body) {
        return Result.success(freePractices.submit(currentUser.requiredStudentId(), "LISTENING", body));
    }

    /**
     * 自由模式听力提交（生成题目 + 评估 + 保存记录 + 积分）
     */
    @PostMapping("/listening/submit-free")
    public Result submitFreeListening(@RequestBody FreePracticeSubmitDTO body) {
        return Result.success(freePractices.submit(currentUser.requiredStudentId(), "LISTENING", body));
    }

    // -------------------- AI 口语评估 --------------------

    /**
     * AI 生成口语话题（结合学情 + 任务名称，供自由模式和换一题使用）
     */
    @GetMapping("/speaking/topic")
    public Result generateSpeakingTopic(
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String taskName) {
        studentId = currentUser.requiredStudentId();
        log.info("AI生成口语话题: studentId={}, taskName={}", studentId, taskName);
        StudentProfile profile = null;
        if (studentId != null && !studentId.isBlank()) {
            try {
                profile = diagnosisService.getStudentProfile(studentId);
            } catch (Exception e) {
                log.warn("获取学生学情失败，改用通用出题: {}", e.getMessage());
            }
        }
        Map<String, Object> topic = speakingTool.generateTopicWithProfile(
                taskName != null ? taskName : "口语练习",
                profile);
        return Result.success(expressions.issue(studentId, "SPEAKING", topic, null));
    }

    /**
     * AI 评估口语转写文本（供自由模式使用）
     */
    @PostMapping("/speaking/evaluate")
    public Result evaluateSpeaking(@RequestBody Map<String, Object> body) {
        String student = currentUser.requiredStudentId();
        return Result.success(expressions.speaking(student, str(body.get("practiceId")), toLong(body.get("taskId")),
                str(body.get("transcript")), toInteger(body.get("duration"))));
    }

    // -------------------- AI 写作题目生成 --------------------

    /**
     * AI 生成写作题目（结合学生学情与考试类型，供自由模式使用）
     */
    @GetMapping("/writing/generate-topic")
    public Result generateWritingTopic(@RequestParam(required = false) String studentId,
                                       @RequestParam(required = false) String taskName,
                                       @RequestParam(required = false) String previousDetail) {
        studentId = currentUser.requiredStudentId();
        log.info("AI生成写作题目: studentId={}", studentId);
        StudentProfile profile = null;
        if (studentId != null && !studentId.isBlank()) {
            try {
                profile = diagnosisService.getStudentProfile(studentId);
            } catch (Exception e) {
                log.warn("获取学生学情失败，改用通用出题: {}", e.getMessage());
            }
        }
        Map<String, Object> topic = aiService.generateWritingTopic(profile, taskName, previousDetail);
        return Result.success(expressions.issue(studentId, "WRITING", topic, null));
    }

    public Result generateWritingTopic(String studentId, String taskName) {
        return generateWritingTopic(studentId, taskName, null);
    }

    /** Compatibility overload used by the practice facade. */
    public Result generateWritingTopic(String studentId) {
        return generateWritingTopic(studentId, null);
    }

    // -------------------- AI 语法题目生成与评估 --------------------

    @PostMapping("/grammar/generate-questions")
    public Result generateGrammarQuestions(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        var trace = AiGenerationMetricsService.begin(generationMetrics, "practice.grammar_request");
        try {
            String topic = (String) body.getOrDefault("topic", "英语语法综合练习");
            String taskName = (String) body.getOrDefault("taskName", topic);
            StudentProfile profile = trace.phase("profile_cache_read",
                    () -> studentProfileService.getForGeneration(studentId));
            String mode = demo16.backend.util.LearningTaskMode.resolve("GRAMMAR", taskName);
            log.info("AI生成语法题目: topic={}, taskName={}, mode={}, examType={}", topic, taskName, mode, profile != null ? profile.getExamType() : null);
            String grammarContext = trace.phase("grammar_context_build",
                    () -> promptContextService.buildGrammarSummary(studentId, profile));
            var questions = trace.phase("generate_and_review", () ->
                    grammarTool.generateQuestions(topic, profile, taskName, studentId, grammarContext));
            var issued = trace.phase("practice_issue",
                    () -> freePractices.issue(studentId, "GRAMMAR", questions, Map.of()));
            trace.success();
            return Result.success(issued);
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    @PostMapping("/grammar/submit-free")
    public Result submitFreeGrammar(@RequestBody FreePracticeSubmitDTO body) {
        return Result.success(freePractices.submit(currentUser.requiredStudentId(), "GRAMMAR", body));
    }

    // -------------------- AI 阅读自由模式题目生成与评估 --------------------

    @PostMapping("/reading/generate-questions")
    public Result generateReadingQuestions(@RequestBody Map<String, Object> body) {
        String student = currentUser.requiredStudentId();
        String name = Objects.toString(body.get("taskName"), Objects.toString(body.get("title"), "英语阅读理解"));
        String source = Objects.toString(body.get("content"), "");
        var generated = objectiveContent.generate("READING", name, loadProfile(student), source.isBlank() ? null : source);
        var questions = JSON.<Map<String,Object>>parseArray(generated.getJSONArray("questions").toJSONString(), (java.lang.reflect.Type)Map.class);
        return Result.success(freePractices.issue(student, "READING", questions, Map.of("passage", generated.getString("passage"), "mode", generated.getString("mode"))));
    }

    @PostMapping("/vocabulary/generate-questions")
    public Result generateVocabularyQuestions(@RequestBody Map<String,Object> body) {
        String student = currentUser.requiredStudentId();
        var generated = objectiveContent.generate("VOCABULARY", Objects.toString(body.get("taskName"), "核心词汇"), loadProfile(student), null);
        var questions = JSON.<Map<String,Object>>parseArray(generated.getJSONArray("questions").toJSONString(), (java.lang.reflect.Type)Map.class);
        return Result.success(freePractices.issue(student, "VOCABULARY", questions, Map.of("mode", generated.getString("mode"))));
    }

    @PostMapping("/vocabulary/submit-free")
    public Result submitVocabularyQuestions(@RequestBody FreePracticeSubmitDTO body) {
        return Result.success(freePractices.submit(currentUser.requiredStudentId(), "VOCABULARY", body));
    }

    @PostMapping("/reading/submit-free")
    public Result submitFreeReading(@RequestBody FreePracticeSubmitDTO body) {
        return Result.success(freePractices.submit(currentUser.requiredStudentId(), "READING", body));
    }

    // -------------------- AI 翻译题目生成 --------------------

    @PostMapping("/translation/generate-source")
    public Result generateTranslationSource(@RequestBody Map<String, Object> body) {
        var trace = AiGenerationMetricsService.begin(generationMetrics, "practice.translation");
        try {
            String direction = (String) body.getOrDefault("direction", "en2zh");
            String studentId = currentUser.requiredStudentId();
            log.info("AI生成翻译题目: direction={}, requestId={}", direction, trace.requestId());

            String examType = "CET4";
            if (studentId != null && !studentId.isBlank()) {
                try {
                    StudentProfile profile = diagnosisService.getStudentProfile(studentId);
                    if (profile != null && profile.getExamType() != null) {
                        examType = profile.getExamType();
                    }
                } catch (Exception e) {
                    log.warn("获取学情失败，使用默认考试类型: {}", e.getMessage());
                }
            }

            String prompt = direction.equals("en2zh")
                    ? "请生成一段适合" + examType + "水平的英文段落（50-80词），用于英译中翻译练习。内容涉及教育、科技、文化或环保话题。只返回英文原文，不要任何其他文字。"
                    : "请生成一段适合" + examType + "水平的中文段落（50-80字），用于中译英翻译练习。内容涉及教育、科技、文化或环保话题。只返回中文原文，不要任何其他文字。";

            Map<String, Object> resp = trace.phase("ai_generate_source", () ->
                    aiService.callChatAPI(prompt));
            String sourceText = resp.get("content") != null ? resp.get("content").toString().trim() : "";
            String req = direction.equals("en2zh")
                    ? "将以下英文段落译为中文，保持原意，语言通顺自然。"
                    : "将以下中文段落译为英文，语法正确，表达地道。";
            if (!Boolean.TRUE.equals(resp.get("success")) || sourceText.isBlank()) {
                throw new IllegalStateException("翻译材料生成失败");
            }
            Map<String, Object> issued = trace.phase("issue_practice", () -> expressions.issue(studentId, "TRANSLATION",
                    Map.of("title", "翻译训练", "direction", direction, "sourceText", sourceText, "requirement", req),
                    toLong(body.get("taskId"))));
            trace.success();
            return Result.success(issued);
        } catch (Exception e) {
            trace.failure(e);
            log.error("AI生成翻译题目失败: {}", e.getMessage());
            return Result.error("翻译材料生成失败，请重试");
        } finally {
            trace.close();
        }
    }

    // -------------------- 学习统计 --------------------

    @GetMapping("/stats/{studentId}")
    public Result getLearningStats(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        return Result.success(learningStatisticsService.getStudentStats(studentId));
    }
    private StudentProfile loadProfile(String studentId) {
        if (studentId == null || studentId.isBlank()) return null;
        try {
            return diagnosisService.getStudentProfile(studentId);
        } catch (Exception e) {
            log.warn("获取学生学情失败，使用通用难度: {}", e.getMessage());
            return null;
        }
    }

    private String resolveExamType(String studentId, String fallback) {
        StudentProfile profile = loadProfile(studentId);
        return ExamTypeUtil.resolveExamType(profile != null ? profile.getExamType() : null, fallback);
    }

    private String resolveExamTypeDisplay(String studentId) {
        StudentProfile profile = loadProfile(studentId);
        return ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null);
    }

    private int calcStreak(List<String> dates) {
        if (dates == null || dates.isEmpty()) return 0;
        int streak = 1;
        LocalDate prev = LocalDate.parse(dates.get(0));
        for (int i = 1; i < dates.size(); i++) {
            LocalDate cur = LocalDate.parse(dates.get(i));
            if (prev.minusDays(1).equals(cur)) {
                streak++;
                prev = cur;
            } else break;
        }
        // 如果最近一天不是今天也不是昨天，streak 可能已断
        if (!dates.get(0).equals(LocalDate.now().toString())
                && !dates.get(0).equals(LocalDate.now().minusDays(1).toString())) {
            return 0;
        }
        return streak;
    }

    private int toInt(Object v) {
        if (v == null) return 0;
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(v.toString()); } catch (Exception e) { return 0; }
    }

    private String typeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "VOCABULARY" -> "词汇训练";
            case "LISTENING" -> "听力训练";
            case "SPEAKING" -> "口语训练";
            case "READING" -> "阅读训练";
            case "GRAMMAR" -> "语法训练";
            case "WRITING" -> "写作训练";
            case "TRANSLATION" -> "翻译训练";
            default -> type;
        };
    }
}
