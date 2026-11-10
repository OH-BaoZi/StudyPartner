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
    private PlanReflectionService planReflectionService;

    @Autowired
    private CurrentUser currentUser;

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
        dto.setStudentId(currentUser.requiredStudentId());
        log.info("提交口语测评，taskId={}", dto.getTaskId());
        LearningRecord record = learningService.submitSpeech(dto);

        // 发放积分奖励
        int points = 0;
        try {
            int score = record.getScore() != null ? record.getScore() : 0;
            points = incentiveService.awardTaskPoints(dto.getStudentId(), "SPEAKING", dto.getTaskId(), score);
        } catch (Exception e) {
            log.warn("积分发放失败: {}", e.getMessage());
        }

        return Result.success(Map.of("record", record, "points", points));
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
    public Result submitVocabularyReviewResult(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        Object raw = body.get("results");
        if (!(raw instanceof List<?> results) || results.isEmpty()) {
            return Result.error("缺少训练结果");
        }
        int recorded = 0;
        int wrongCount = 0;
        for (Object o : results) {
            if (!(o instanceof Map<?, ?> item)) {
                continue;
            }
            Long wordId = toLong(item.get("wordId"));
            Integer quality = toInteger(item.get("quality"));
            if (wordId == null || quality == null) {
                continue;
            }
            int q = Math.max(0, Math.min(5, quality));
            wordReviewService.recordResult(studentId, wordId, q);
            recorded++;
            if (q < 3) {
                String word = str(item.get("word"));
                String meaning = str(item.get("meaning"));
                wrongQuestionService.recordWrong(studentId,
                        demo16.backend.entity.WrongQuestion.SOURCE_WORD_TRAIN,
                        wordId,
                        "【单词】" + (word == null ? String.valueOf(wordId) : word),
                        null, "不认识", meaning, null, null, null);
                wrongCount++;
            }
        }
        log.info("词训练结果回写：studentId={} recorded={} wrong={}", studentId, recorded, wrongCount);
        if (Boolean.TRUE.equals(body.get("completed"))) {
            int knownCount = Math.max(0, toInteger(body.get("knownCount")) == null
                    ? 0 : toInteger(body.get("knownCount")));
            int totalCount = Math.max(0, toInteger(body.get("totalCount")) == null
                    ? recorded : toInteger(body.get("totalCount")));
            int score = totalCount > 0 ? (int) Math.round(knownCount * 100.0 / totalCount) : 0;

            LearningRecord record = new LearningRecord();
            record.setStudentId(studentId);
            record.setTaskType("VOCABULARY");
            record.setContent("自由词汇训练");
            record.setScore(score);
            record.setDuration(Math.max(1, (int) Math.ceil(totalCount / 10.0) * 5));
            record.setCorrectCount(knownCount);
            record.setTotalCount(totalCount);
            learningRecordService.insert(record);
            updateProfileAfterTask(record);
        }
        return Result.success(Map.of("processed", recorded, "wrongRecorded", wrongCount));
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
        String taskName = (String) body.getOrDefault("taskName", title);
        String mode = demo16.backend.util.LearningTaskMode.resolve("LISTENING", taskName);
        String studentId = currentUser.requiredStudentId();
        String examType = resolveExamType(studentId, category);
        log.info("AI生成听力题目: title={}, taskName={}, mode={}, category={}, examType={}", title, taskName, mode, category, examType);
        var questions = listeningTool.generateQuestionsForMaterial(title, category, examType, taskName);
        return Result.success(Map.of("questions", questions));
    }

    /**
     * AI 评估听力答案（供自由模式使用）
     */
    @PostMapping("/listening/evaluate-answers")
    public Result evaluateListeningAnswers(@RequestBody Map<String, Object> body) {
        log.info("AI评估听力答案");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
        @SuppressWarnings("unchecked")
        List<String> answers = (List<String>) body.get("answers");
        Map<String, Object> evaluation = listeningTool.evaluateAnswers(questions, answers);
        return Result.success(evaluation);
    }

    /**
     * 自由模式听力提交（生成题目 + 评估 + 保存记录 + 积分）
     */
    @PostMapping("/listening/submit-free")
    public Result submitFreeListening(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        Long materialId = body.get("materialId") != null
                ? ((Number) body.get("materialId")).longValue() : null;
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
        @SuppressWarnings("unchecked")
        List<String> answers = (List<String>) body.get("answers");
        Integer duration = body.get("duration") != null
                ? ((Number) body.get("duration")).intValue() : null;

        log.info("自由模式听力提交: studentId={}, materialId={}, 答题数={}", studentId, materialId,
                answers != null ? answers.size() : 0);

        // AI 评估
        Map<String, Object> evaluation = listeningTool.evaluateAnswers(questions, answers);

        // 保存学习记录
        LearningRecord record = new LearningRecord();
        record.setStudentId(studentId);
        record.setTaskType("LISTENING");
        record.setContent(materialId != null ? "自由听力练习 #" + materialId : "自由听力练习");
        record.setScore((Integer) evaluation.get("score"));
        record.setDuration(duration);
        record.setCorrectCount((Integer) evaluation.get("correctCount"));
        record.setTotalCount((Integer) evaluation.get("totalCount"));
        record.setWeakPoints((String) evaluation.get("weakPoints"));
        record.setAiFeedback((String) evaluation.get("aiFeedback"));
        learningRecordService.insert(record);
        updateProfileAfterTask(record);
        recordWrongFromQuestions(studentId, WrongQuestion.SOURCE_TASK_SUBMIT, questions, answers);

        // 积分奖励
        int points = 0;
        try {
            int score = record.getScore() != null ? record.getScore() : 0;
            points = incentiveService.awardTaskPoints(studentId, "LISTENING", null, score);
        } catch (Exception e) {
            log.warn("积分发放失败: {}", e.getMessage());
        }

        return Result.success(Map.of(
                "evaluation", evaluation,
                "record", record,
                "points", points
        ));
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
        return Result.success(topic);
    }

    /**
     * AI 评估口语转写文本（供自由模式使用）
     */
    @PostMapping("/speaking/evaluate")
    public Result evaluateSpeaking(@RequestBody Map<String, Object> body) {
        log.info("AI评估口语");
        String studentId = currentUser.requiredStudentId();
        String transcript = (String) body.getOrDefault("transcript", "");
        String topic = (String) body.getOrDefault("topic", "英语口语练习");
        Integer durationSeconds = body.get("durationSeconds") != null
                ? ((Number) body.get("durationSeconds")).intValue() : null;
        Map<String, Object> evaluation = speakingTool.evaluateTranscript(transcript, topic, durationSeconds);
        if (Boolean.TRUE.equals(evaluation.get("degraded"))) {
            evaluation.put("recordSaved", false);
            return Result.success(evaluation);
        }
        // 同时保存学习记录
        SpeechSubmissionDTO speechDto = new SpeechSubmissionDTO();
        speechDto.setStudentId(studentId);
        Object taskIdObj = body.get("taskId");
        if (taskIdObj != null) {
            speechDto.setTaskId(taskIdObj instanceof Number ? ((Number) taskIdObj).longValue() : null);
        }
        speechDto.setTranscript(transcript);
        speechDto.setDurationSeconds(durationSeconds);
        if (body.get("wordCount") != null) {
            speechDto.setWordCount(((Number) body.get("wordCount")).intValue());
        }
        if (evaluation.get("overallScore") != null) {
            speechDto.setTranscriptScore(((Number) evaluation.get("overallScore")).intValue());
        }
        speechDto.setSuggestion((String) evaluation.get("suggestion"));
        try {
            LearningRecord record = learningService.submitSpeech(speechDto);
            evaluation.put("recordSaved", true);
            evaluation.put("learningRecordId", record.getId());
        } catch (Exception e) {
            log.warn("保存口语记录失败: {}", e.getMessage());
            evaluation.put("recordSaved", false);
            evaluation.put("saveMessage", "文本评价已完成，但学习记录未保存，请稍后重试");
        }
        return Result.success(evaluation);
    }

    // -------------------- AI 写作题目生成 --------------------

    /**
     * AI 生成写作题目（结合学生学情与考试类型，供自由模式使用）
     */
    @GetMapping("/writing/generate-topic")
    public Result generateWritingTopic(@RequestParam(required = false) String studentId,
                                       @RequestParam(required = false) String taskName) {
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
        Map<String, Object> topic = aiService.generateWritingTopic(profile, taskName);
        return Result.success(topic);
    }

    /** Compatibility overload used by the practice facade. */
    public Result generateWritingTopic(String studentId) {
        return generateWritingTopic(studentId, null);
    }

    // -------------------- AI 语法题目生成与评估 --------------------

    @PostMapping("/grammar/generate-questions")
    public Result generateGrammarQuestions(@RequestBody Map<String, Object> body) {
        String topic = (String) body.getOrDefault("topic", "英语语法综合练习");
        String taskName = (String) body.getOrDefault("taskName", topic);
        String studentId = currentUser.requiredStudentId();
        StudentProfile profile = loadProfile(studentId);
        String mode = demo16.backend.util.LearningTaskMode.resolve("GRAMMAR", taskName);
        log.info("AI生成语法题目: topic={}, taskName={}, mode={}, examType={}", topic, taskName, mode, profile != null ? profile.getExamType() : null);
        var questions = grammarTool.generateQuestions(topic, profile, taskName);
        return Result.success(Map.of("questions", questions));
    }

    @PostMapping("/grammar/submit-free")
    public Result submitFreeGrammar(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
        @SuppressWarnings("unchecked")
        List<String> answers = (List<String>) body.get("answers");

        log.info("自由模式语法提交: studentId={}, 答题数={}", studentId, answers != null ? answers.size() : 0);

        Map<String, Object> evaluation = grammarTool.evaluateAnswers(studentId, questions, answers);

        LearningRecord record = new LearningRecord();
        record.setStudentId(studentId);
        record.setTaskType("GRAMMAR");
        record.setContent("自由语法练习");
        record.setScore((Integer) evaluation.get("score"));
        record.setCorrectCount((Integer) evaluation.get("correctCount"));
        record.setTotalCount((Integer) evaluation.get("totalCount"));
        record.setWeakPoints((String) evaluation.get("weakPoints"));
        record.setAiFeedback((String) evaluation.get("aiFeedback"));
        learningRecordService.insert(record);
        updateProfileAfterTask(record);
        recordWrongFromQuestions(studentId, WrongQuestion.SOURCE_TASK_SUBMIT, questions, answers);

        int points = 0;
        try {
            int score = record.getScore() != null ? record.getScore() : 0;
            points = incentiveService.awardTaskPoints(studentId, "GRAMMAR", null, score);
        } catch (Exception e) {
            log.warn("积分发放失败: {}", e.getMessage());
        }

        return Result.success(Map.of("evaluation", evaluation, "record", record, "points", points));
    }

    /**
     * 按题逐个判分，答错的题自动进错题本（B1：自由练习口）。
     * questions 每项含 stem/options/answer/knowledgePoint（等），answers 为学生答案列表。
     * 失败只记日志，不影响提交主流程。
     */
    private void recordWrongFromQuestions(String studentId, String sourceType,
                                          List<Map<String, Object>> questions, List<String> answers) {
        if (studentId == null || questions == null || questions.isEmpty() || answers == null) {
            return;
        }
        int recorded = 0;
        for (int i = 0; i < Math.min(questions.size(), answers.size()); i++) {
            Map<String, Object> q = questions.get(i);
            String answer = String.valueOf(answers.get(i) == null ? "" : answers.get(i)).trim();
            String correct = String.valueOf(q.getOrDefault("answer", "")).trim();
            if (answer.isEmpty() || correct.isEmpty() || answer.equalsIgnoreCase(correct)) {
                continue;
            }
            String stem = str(q.get("stem"));
            if (stem == null || stem.isBlank()) {
                continue;
            }
            Object options = q.get("options");
            try {
                wrongQuestionService.recordWrong(studentId, sourceType, toLong(q.get("questionId")),
                        stem,
                        options == null ? null : JSON.toJSONString(options),
                        answer, correct,
                        str(q.get("explanation")),
                        str(q.get("knowledgePoint")),
                        toInteger(q.get("difficulty")));
                recorded++;
            } catch (Exception e) {
                log.warn("自由练习错题入库失败（跳过该题）：{}", e.getMessage());
            }
        }
        if (recorded > 0) {
            log.info("自由练习错题入库：studentId={} {} 道", studentId, recorded);
        }
    }

    // -------------------- AI 阅读自由模式题目生成与评估 --------------------

    @PostMapping("/reading/generate-questions")
    public Result generateReadingQuestions(@RequestBody Map<String, Object> body) {
        String title = (String) body.getOrDefault("title", "英语阅读理解");
        String taskName = (String) body.getOrDefault("taskName", title);
        String mode = demo16.backend.util.LearningTaskMode.resolve("READING", taskName);
        String content = (String) body.getOrDefault("content", "");
        String studentId = currentUser.requiredStudentId();
        String levelHint = resolveExamTypeDisplay(studentId);
        // 薄弱项来自 PromptContextService 唯一出口，出题贴近学生真实水平
        String brief = promptContextService.buildProfileBrief(studentId);
        String weaknessHint = brief.isBlank() ? "" : "；薄弱项见下方学情简报";
        log.info("AI生成阅读题目: title={}, taskName={}, mode={}, level={}", title, taskName, mode, levelHint);

        String prompt;
        if (content == null || content.isBlank()) {
            prompt = "你是一名专业的英语阅读出题老师。请根据以下任务主题生成一篇英语阅读材料和5道选择题。\n\n"
                    + "【任务主题】" + title + "\n"
                    + "【任务模式】" + mode + "（强制执行）\n"
                    + demo16.backend.util.LearningTaskMode.instructions("READING", mode) + "\n"
                    + "【学生水平】" + levelHint + weaknessHint + "\n"
                    + (brief.isBlank() ? "" : "【该学生学情】" + brief + "\n")
                    + "【难度要求】文章和题目必须严格匹配学生水平，小学阶段只使用简单句和基础词汇，禁止四六级难度。\n\n"
                    + "【输出格式（严格JSON）】\n"
                    + "{\"passage\":\"英文阅读材料全文\",\"questions\":[{\"questionId\":1,\"stem\":\"题干\",\"options\":[\"A. xx\",\"B. xx\",\"C. xx\",\"D. xx\"],\"answer\":\"A\",\"explanation\":\"中文解析\"}]}";
        } else {
            prompt = "请根据以下阅读材料生成5道选择题，严格返回JSON数组格式：\n" +
                    "[{\"questionId\":1,\"stem\":\"题干\",\"options\":[\"A. xx\",\"B. xx\",\"C. xx\",\"D. xx\"],\"answer\":\"A\",\"explanation\":\"解析\"}]\n\n" +
                    "学生水平：" + levelHint + "\n" +
                    "任务模式：" + mode + "（强制执行）\n" +
                    (brief.isBlank() ? "" : "该学生学情：" + brief + "\n") +
                    "题目难度必须严格匹配学生水平，小学阶段不要出现四六级难度表达。\n\n" +
                    "材料：" + content;
        }

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt);
            Object contentObj = resp.get("content");
            if (contentObj == null) return Result.success(Map.of("questions", List.of()));

            String text = contentObj.toString().replace("```json", "").replace("```", "").trim();
            if (content == null || content.isBlank()) {
                Map<String, Object> parsed = com.alibaba.fastjson2.JSON.parseObject(text, Map.class);
                return Result.success(Map.of(
                        "passage", parsed.getOrDefault("passage", ""),
                        "questions", parsed.getOrDefault("questions", List.of())
                ));
            }
            var questions = com.alibaba.fastjson2.JSON.parseArray(text, Map.class);
            return Result.success(Map.of("questions", questions));
        } catch (Exception e) {
            log.error("AI生成阅读题目失败: {}", e.getMessage());
            return Result.success(Map.of("passage", "", "questions", List.of()));
        }
    }

    @PostMapping("/reading/submit-free")
    public Result submitFreeReading(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
        @SuppressWarnings("unchecked")
        List<String> answers = (List<String>) body.get("answers");

        log.info("自由模式阅读提交: studentId={}, 答题数={}", studentId, answers != null ? answers.size() : 0);

        int correct = 0;
        int total = questions != null ? questions.size() : 0;
        if (answers != null && questions != null) {
            for (int i = 0; i < Math.min(questions.size(), answers.size()); i++) {
                String studentAnswer = String.valueOf(answers.get(i)).trim().toUpperCase();
                String correctAnswer = String.valueOf(questions.get(i).getOrDefault("answer", "")).trim().toUpperCase();
                if (studentAnswer.equals(correctAnswer)) correct++;
            }
        }
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;

        String aiFeedback = "阅读正确率 " + score + "%（" + correct + "/" + total + "），建议针对错题回读原文对应段落。";
        try {
            String brief = promptContextService.buildProfileBrief(studentId);
            Map<String, Object> resp = aiService.callChatAPI(
                    "你是一位英语阅读教练。学生阅读正确率 " + score + "%（" + correct + "/" + total + "）。"
                    + (brief.isBlank() ? "" : "该学生学情：" + brief + "。请把本次表现与学生平时水平对比。")
                    + "请给出简短评价、薄弱点分析和学习建议。直接输出，不要格式符号。");
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                aiFeedback = resp.get("content").toString();
            }
        } catch (Exception e) {
            log.warn("AI生成阅读反馈失败: {}", e.getMessage());
        }

        LearningRecord record = new LearningRecord();
        record.setStudentId(studentId);
        record.setTaskType("READING");
        record.setContent("自由阅读练习");
        record.setScore(score);
        record.setCorrectCount(correct);
        record.setTotalCount(total);
        record.setAiFeedback(aiFeedback);
        learningRecordService.insert(record);
        updateProfileAfterTask(record);
        recordWrongFromQuestions(studentId, WrongQuestion.SOURCE_TASK_SUBMIT, questions, answers);

        int points = 0;
        try {
            points = incentiveService.awardTaskPoints(studentId, "READING", null, score);
        } catch (Exception e) {
            log.warn("积分发放失败: {}", e.getMessage());
        }

        return Result.success(Map.of(
                "evaluation", Map.of("score", score, "correctCount", correct, "totalCount", total, "aiFeedback", aiFeedback),
                "record", record, "points", points
        ));
    }

    // -------------------- AI 翻译题目生成 --------------------

    @PostMapping("/translation/generate-source")
    public Result generateTranslationSource(@RequestBody Map<String, Object> body) {
        String direction = (String) body.getOrDefault("direction", "en2zh");
        String studentId = currentUser.requiredStudentId();
        log.info("AI生成翻译题目: direction={}, studentId={}", direction, studentId);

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

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt);
            String sourceText = resp.get("content") != null ? resp.get("content").toString().trim() : "";
            String req = direction.equals("en2zh")
                    ? "将以下英文段落译为中文，保持原意，语言通顺自然。"
                    : "将以下中文段落译为英文，语法正确，表达地道。";
            return Result.success(Map.of("sourceText", sourceText, "requirement", req));
        } catch (Exception e) {
            log.error("AI生成翻译题目失败: {}", e.getMessage());
            String fallback = direction.equals("en2zh")
                    ? "Education is not the filling of a pail, but the lighting of a fire."
                    : "读书不仅能开阔视野，还能丰富我们的精神世界。";
            return Result.success(Map.of("sourceText", fallback, "requirement", "请将原文翻译为目标语言。"));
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

    private void updateProfileAfterTask(LearningRecord record) {
        try {
            planReflectionService.updateFromTaskResult(
                    record.getStudentId(), record.getTaskType(), record.getScore());
        } catch (Exception e) {
            log.warn("自由训练完成后学情更新失败（不影响提交）: {}", e.getMessage());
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
