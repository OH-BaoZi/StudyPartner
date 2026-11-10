package demo16.backend.service.impl;

import demo16.backend.dto.*;
import demo16.backend.entity.QuestionBank;
import demo16.backend.entity.StudentDiagnosisHistory;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.QuestionBankMapper;
import demo16.backend.mapper.StudentDiagnosisHistoryMapper;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.DiagnosisService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.util.JsonArrayNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

import java.util.*;
import java.util.stream.Collectors;
import java.util.List;
import com.alibaba.fastjson2.JSON;
import java.util.UUID;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.ModelAttribute;

@Service
@Slf4j
public class DiagnosisServiceImpl implements DiagnosisService {

    @Autowired
    private AIService aiService;
    @Autowired
    private QuestionBankMapper questionBankMapper;
    @Autowired
    private StudentProfileService studentProfileService;
    @Autowired
    private DiagnosisHistoryService diagnosisHistoryService;

    //思路 1、调用aiservice让ai分析文件和文字描述后获取分析结果，最后用分析结果构建StudentProfile(学生资料)对象
    @Override
    public StudentProfile diagnoseByFile(@ModelAttribute DiagnosisRequestDTO dto) {
        //获取分析结果 使用Map类型存储结果 传入id,文件,文字描述等参数 返回给result
        Map<String, Object> analysisResult = aiService.analyzeDiagnosis(dto.getStudentId(), dto.getFile(), dto.getDescription(), dto.getExamType());
        //构建StudentProfile对象
        return buildStudentProfile(dto.getStudentId(), analysisResult, "FILE", dto.getExamType(), dto.getTargetScore());
    }

    //传入studentId和分析结果，返回StudentProfile对象
    private StudentProfile buildStudentProfile(String studentId, Map<String, Object> analysisResult, String source) {
        return buildStudentProfile(studentId, analysisResult, source, null, null);
    }

    private StudentProfile buildStudentProfile(String studentId, Map<String, Object> analysisResult,
                                                String source, String examType, Integer targetScore) {
        validateDiagnosis(analysisResult);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId(studentId);

        //保留已有档案中本次诊断未涉及的字段（考试类型/目标/截止日期等），避免整行覆盖时被置 null
        StudentProfile existing = studentProfileService.getByStudentId(studentId);
        if (existing != null) {
            profile.setLearningStyle(existing.getLearningStyle());
            profile.setVocabularyCount(existing.getVocabularyCount());
            profile.setDailyMinutes(existing.getDailyMinutes());
            profile.setWeeklyDays(existing.getWeeklyDays());
            profile.setProfileJson(existing.getProfileJson());
        }

        // 考试类型：本次诊断明确指定则覆盖，否则沿用旧值
        if (examType != null && !examType.isBlank()) {
            profile.setExamType(examType);
        } else if (existing != null) {
            profile.setExamType(existing.getExamType());
        }
        // 目标分数同理
        if (targetScore != null) {
            profile.setTargetScore(targetScore);
        } else if (existing != null) {
            profile.setTargetScore(existing.getTargetScore());
        }
        // 截止日期沿用旧值
        if (existing != null) {
            profile.setDeadline(existing.getDeadline());
        }

        //如果分析成功，则设置各个属性（AI 未给出的维度沿用旧值，null 表示该能力无法从材料中评估）
        if (analysisResult.containsKey("success") && Boolean.TRUE.equals(analysisResult.get("success"))) {
            profile.setVocabularyScore(firstNonNull(toInteger(analysisResult.get("vocabularyScore")),
                    existing == null ? null : existing.getVocabularyScore()));
            profile.setGrammarScore(firstNonNull(toInteger(analysisResult.get("grammarScore")),
                    existing == null ? null : existing.getGrammarScore()));
            profile.setReadingScore(firstNonNull(toInteger(analysisResult.get("readingScore")),
                    existing == null ? null : existing.getReadingScore()));
            profile.setListeningScore(firstNonNull(toInteger(analysisResult.get("listeningScore")),
                    existing == null ? null : existing.getListeningScore()));
            profile.setWritingScore(firstNonNull(toInteger(analysisResult.get("writingScore")),
                    existing == null ? null : existing.getWritingScore()));
            profile.setSpeakingScore(firstNonNull(toInteger(analysisResult.get("speakingScore")),
                    existing == null ? null : existing.getSpeakingScore()));

            //AI 明确给出弱点/优势时才覆盖，否则沿用旧值
            if (analysisResult.get("weaknesses") != null) {
                profile.setWeaknesses(JsonArrayNormalizer.normalize(analysisResult.get("weaknesses")));
            } else if (existing != null) {
                profile.setWeaknesses(existing.getWeaknesses());
            }
            if (analysisResult.get("strengths") != null) {
                profile.setStrengths(JsonArrayNormalizer.normalize(analysisResult.get("strengths")));
            } else if (existing != null) {
                profile.setStrengths(existing.getStrengths());
            }
        }
        //设置诊断时间
        profile.setDiagnosedAt(LocalDateTime.now());
        profile.setIsActive(true);
        saveStudentProfile(profile, source);
        return profile;
    }

    private void validateDiagnosis(Map<String, Object> result) {
        if (result == null || !Boolean.TRUE.equals(result.get("success"))) {
            throw new IllegalStateException("诊断服务暂不可用，原有画像已保留，请稍后重试");
        }
        boolean assessed = false;
        for (String field : List.of("vocabularyScore", "grammarScore", "readingScore",
                "listeningScore", "writingScore", "speakingScore")) {
            Object value = result.get(field);
            if (value == null) continue;
            try {
                int score = new java.math.BigDecimal(value.toString()).intValueExact();
                if (score < 0 || score > 100) throw new ArithmeticException("out of range");
                assessed = true;
            } catch (NumberFormatException | ArithmeticException e) {
                throw new IllegalStateException("诊断结果无效，原有画像已保留，请重新诊断");
            }
        }
        if (!assessed) {
            throw new IllegalStateException("材料不足以评估能力，原有画像已保留，请补充资料");
        }
    }

    private <T> T firstNonNull(T a, T b) {
        return a != null ? a : b;
    }

    /** 将 Object 转为 Integer，null 保持 null */
    private Integer toInteger(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).intValue();
        try { return Integer.parseInt(value.toString()); } catch (Exception e) { return null; }
    }


    //上传试卷
   @Override
    public List<QuestionDTO> SubmitExam(TestRequestDTO request) {
        int totalCount = request.getQuestionCount() != null ? request.getQuestionCount() : 10;

        int easyCount = (int) Math.ceil(totalCount * 0.3);
        int mediumCount = (int) Math.ceil(totalCount * 0.5);
        int hardCount = totalCount - easyCount - mediumCount;

        log.info("按难度比例抽取：简单{}道，中等{}道，难{}道", easyCount, mediumCount, hardCount);

        List<QuestionBank> questions = questionBankMapper.selectByRatio(
                request.getExamType(),
                easyCount, mediumCount, hardCount
        );

        log.info("生成题目数: {}", questions.size());

        return questions.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    //提交答案判断对错
    @Override
    public StudentProfile getExamResult(SubmitTestDTO dto) {
        //定义变量
        int totalCount = dto.getAnswers() != null ? dto.getAnswers().size() : 0;
        List<QuestionBank> correctlist = new ArrayList<>();
        List<QuestionBank> errorlist = new ArrayList<>();

        //循环遍历判断正确和错误 计算正确率
        if (dto.getAnswers() != null) {
            for (SubmitTestDTO.AnswerItem answer : dto.getAnswers()) {
                QuestionBank correct = questionBankMapper.selectCorrect(answer.getQuestionId());
                if (correct == null) {
                    log.warn("题目不存在，跳过: questionId={}", answer.getQuestionId());
                    totalCount--;
                    continue;
                }
                String expected = correct.getCorrectAnswer() == null ? "" : correct.getCorrectAnswer().trim();
                String actual = answer.getStudentAnswer() == null ? "" : answer.getStudentAnswer().trim();
                if (!actual.isEmpty() && expected.equalsIgnoreCase(actual)) {
                    correctlist.add(correct);
                } else {
                    errorlist.add(correct);
                }
            }
        }
        if (totalCount == 0) totalCount = dto.getAnswers() != null ? dto.getAnswers().size() : 0;
        double rate = totalCount > 0 ? (correctlist.size() * 100.0) / totalCount : 0;

        //调用ai分析结果
        Map<String, Object> analysisResult = aiService.analyzeDiagnosisByExam(errorlist, correctlist, rate, dto.getExamType());

        // 处理听力结果
        if (dto.getListeningAnswers() != null && !dto.getListeningAnswers().isEmpty()) {
            Map<String, Object> listeningResult = evaluateListeningAnswers(dto.getListeningAnswers(), dto.getExamType());
            if (listeningResult != null) {
                analysisResult.put("listeningScore", listeningResult.get("score"));
                // 合并听力薄弱点
                if (listeningResult.get("weakPoints") != null) {
                    mergeWeaknesses(analysisResult, listeningResult.get("weakPoints").toString());
                }
            }
        }

        // 处理口语结果
        if (dto.getSpeakingResults() != null && !dto.getSpeakingResults().isEmpty()) {
            Map<String, Object> speakingResult = evaluateSpeakingFromSubmit(dto.getSpeakingResults(), dto.getExamType());
            if (speakingResult != null) {
                analysisResult.put("speakingScore", speakingResult.get("score"));
                if (speakingResult.get("weakPoints") != null) {
                    mergeWeaknesses(analysisResult, speakingResult.get("weakPoints").toString());
                }
            }
        }

        return buildStudentProfile(dto.getStudentId(), analysisResult, "EXAM", dto.getExamType(), null);
    }

    private void mergeWeaknesses(Map<String, Object> analysisResult, String newWeaknesses) {
        try {
            Object existing = analysisResult.get("weaknesses");
            List<String> merged = new ArrayList<>();
            if (existing != null && !existing.toString().isEmpty() && !"[]".equals(existing.toString())) {
                String str = existing.toString();
                if (str.startsWith("[")) {
                    merged.addAll(JSON.parseArray(str, String.class));
                } else {
                    merged.add(str);
                }
            }
            if (newWeaknesses.startsWith("[")) {
                merged.addAll(JSON.parseArray(newWeaknesses, String.class));
            } else {
                merged.add(newWeaknesses);
            }
            analysisResult.put("weaknesses", JSON.toJSONString(merged));
        } catch (Exception e) {
            log.warn("合并薄弱点失败: {}", e.getMessage());
        }
    }

    private Map<String, Object> evaluateListeningAnswers(List<Map<String, Object>> listeningAnswers, String examType) {
        // listeningAnswers 格式: [{questionId, stem, options, answer, studentAnswer}, ...]
        int correct = 0;
        int total = listeningAnswers.size();
        for (Map<String, Object> ans : listeningAnswers) {
            String correctAns = (String) ans.get("answer");
            String studentAns = (String) ans.get("studentAnswer");
            if (correctAns != null && correctAns.equalsIgnoreCase(studentAns != null ? studentAns.trim() : "")) {
                correct++;
            }
        }
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;
        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", "[]");
        return result;
    }

    private Map<String, Object> evaluateSpeakingFromSubmit(List<Map<String, Object>> speakingResults, String examType) {
        // speakingResults 格式: [{promptId, promptText, recognizedText, aiScore, aiFeedback}, ...]
        int totalScore = 0;
        int count = 0;
        for (Map<String, Object> sr : speakingResults) {
            Object scoreObj = sr.get("score");
            if (scoreObj != null) {
                totalScore += ((Number) scoreObj).intValue();
                count++;
            }
        }
        int avgScore = count > 0 ? totalScore / count : 50;
        Map<String, Object> result = new HashMap<>();
        result.put("score", avgScore);
        result.put("weakPoints", "[]");
        return result;
    }

    //保存记录
    @Override
    public void saveStudentProfile(StudentProfile profile) {
        saveStudentProfile(profile, "CHAT");
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void saveStudentProfile(StudentProfile profile, String source) {
        try {
            // MySQL JSON columns reject Java collection toString() values such as [听力, 语法].
            // Normalize at the persistence boundary so every diagnosis path is protected.
            profile.setWeaknesses(JsonArrayNormalizer.normalize(profile.getWeaknesses()));
            profile.setStrengths(JsonArrayNormalizer.normalize(profile.getStrengths()));
            studentProfileService.save(profile);
            StudentDiagnosisHistory history = new StudentDiagnosisHistory();
            history.setStudentId(profile.getStudentId());
            history.setSource(source);
            history.setExamType(profile.getExamType());
            history.setTargetScore(profile.getTargetScore());
            history.setVocabularyScore(profile.getVocabularyScore());
            history.setGrammarScore(profile.getGrammarScore());
            history.setReadingScore(profile.getReadingScore());
            history.setListeningScore(profile.getListeningScore());
            history.setWritingScore(profile.getWritingScore());
            history.setSpeakingScore(profile.getSpeakingScore());
            history.setWeaknesses(profile.getWeaknesses());
            history.setStrengths(profile.getStrengths());
            history.setDiagnosedAt(profile.getDiagnosedAt() != null ? profile.getDiagnosedAt() : LocalDateTime.now());
            diagnosisHistoryService.save(history);
        } catch (Exception e) {
            log.error("保存学生画像失败，学生ID：{}，错误：{}", profile.getStudentId(), e.getMessage(), e);
            throw new RuntimeException("保存学情画像失败：" + e.getMessage(), e);
        }
    }

    @Override
    public StudentProfile getStudentProfile(String studentId) {
        return studentProfileService.getByStudentId(studentId);
    }

    private QuestionDTO convertToDTO(QuestionBank question) {
        QuestionDTO dto = new QuestionDTO();
        BeanUtils.copyProperties(question, dto);
        dto.setQuestionId(question.getId());
        
        if (question.getOptions() != null && !question.getOptions().isEmpty()) {
            try {
                dto.setOptions(JSON.parseArray(question.getOptions(), String.class));
            } catch (Exception e) {
                log.warn("解析题目选项失败,题目ID: {}", question.getId());
                dto.setOptions(new ArrayList<>());
            }
        }
        
        dto.setTestId(UUID.randomUUID().toString());
        return dto;
    }

    // ==================== 听力诊断 ====================

    @Override
    public ListeningTestDTO generateListeningTest(String examType) {
        ListeningTestDTO result = new ListeningTestDTO();

        // 扫描音频文件
        String audioUrl = pickAudioFile(examType);
        String audioTitle = audioUrl != null ? extractTitleFromPath(audioUrl) : (examType + " 听力测试");

        result.setAudioUrl(audioUrl);
        result.setAudioTitle(audioTitle);

        // 使用 AI 生成听力题目
        List<Map<String, Object>> questions = generateListeningQuestionsByAI(examType, audioTitle);
        result.setQuestions(questions);

        return result;
    }

    @Override
    public SpeakingTestDTO generateSpeakingTest(String examType) {
        SpeakingTestDTO result = new SpeakingTestDTO();
        List<Map<String, Object>> prompts = generateSpeakingPromptsByAI(examType);
        result.setPrompts(prompts);
        return result;
    }

    @Override
    public Map<String, Object> evaluateSpeaking(SpeakingSubmitDTO dto) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语评分专家。请根据学生的朗读情况给出评分。\n\n");
        prompt.append("【考试类型】").append(dto.getExamType() != null ? dto.getExamType() : "未指定").append("\n\n");
        prompt.append("【朗读内容与识别结果】\n");
        if (dto.getAnswers() != null) {
            for (SpeakingSubmitDTO.SpeakingAnswer ans : dto.getAnswers()) {
                prompt.append("- 原文：").append(ans.getPromptText()).append("\n");
                prompt.append("  识别：").append(ans.getRecognizedText() != null ? ans.getRecognizedText() : "未识别").append("\n\n");
            }
        }
        prompt.append("【输出格式（严格JSON）】\n");
        prompt.append("{\n");
        prompt.append("  \"score\": 0-100整数,\n");
        prompt.append("  \"accuracy\": 0-100整数（发音准确度）,\n");
        prompt.append("  \"fluency\": 0-100整数（流利度）,\n");
        prompt.append("  \"feedback\": \"中文反馈（50-150字），指出发音问题和改进建议\"\n");
        prompt.append("}\n");

        Map<String, Object> aiResult = aiService.callChatAPIStraight(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            try {
                String content = aiResult.get("content").toString()
                        .replace("```json", "").replace("```", "").trim();
                return JSON.parseObject(content, Map.class);
            } catch (Exception e) {
                log.error("解析口语评估结果失败: {}", e.getMessage());
            }
        }
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("score", 50);
        fallback.put("accuracy", 50);
        fallback.put("fluency", 50);
        fallback.put("feedback", "AI评估暂不可用，请重试");
        return fallback;
    }

    // ==================== 私有辅助方法 ====================

    private String pickAudioFile(String examType) {
        try {
            String folder = examType != null ? examType.toLowerCase() : "cet4";
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources("classpath:static/audio/" + folder + "/*.mp3");
            boolean fallback = false;
            if (resources.length == 0 && !"cet4".equals(folder)) {
                // 回退到 CET4 音频
                resources = resolver.getResources("classpath:static/audio/cet4/*.mp3");
                fallback = true;
            }
            if (resources.length > 0) {
                Resource picked = resources[new Random().nextInt(resources.length)];
                String path = picked.getURL().getPath();
                String name = path.substring(path.lastIndexOf('/') + 1);
                String actualFolder = fallback ? "cet4" : folder;
                return "/audio/" + actualFolder + "/" + name;
            }
        } catch (Exception e) {
            log.warn("扫描音频文件失败: {}", e.getMessage());
        }
        return null;
    }

    private String extractTitleFromPath(String audioUrl) {
        if (audioUrl == null) return "听力测试";
        String name = audioUrl.substring(audioUrl.lastIndexOf('/') + 1);
        return name.replace(".mp3", "").replace(".MP3", "");
    }

    private List<Map<String, Object>> generateListeningQuestionsByAI(String examType, String title) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语听力出题专家。请根据以下信息生成4道听力选择题。\n\n");
        prompt.append("【材料信息】\n");
        prompt.append("- 标题：").append(title != null ? title : "英语听力").append("\n");
        prompt.append("- 考试类型：").append(examType != null ? examType : "CET4").append("\n\n");
        prompt.append("【要求】\n");
        prompt.append("1. 每道题4个选项（A/B/C/D），标注正确答案\n");
        prompt.append("2. 题型：主旨题、细节题、推断题、态度题各1道\n");
        prompt.append("3. 难度与考试类型匹配\n");
        prompt.append("4. 输出严格JSON数组，不要任何额外文字\n\n");
        prompt.append("【输出格式】\n");
        prompt.append("[\n");
        prompt.append("  {\"questionId\": 1, \"stem\": \"...\", \"options\": [\"A. xxx\", \"B. xxx\", \"C. xxx\", \"D. xxx\"], \"answer\": \"A\"},\n");
        prompt.append("  ...\n");
        prompt.append("]\n");

        Map<String, Object> aiResult = aiService.callChatAPIStraight(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            try {
                String content = aiResult.get("content").toString()
                        .replace("```json", "").replace("```", "").trim();
                com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(content);
                List<Map<String, Object>> questions = new ArrayList<>();
                for (int i = 0; i < arr.size(); i++) {
                    com.alibaba.fastjson2.JSONObject obj = arr.getJSONObject(i);
                    Map<String, Object> q = new HashMap<>();
                    q.put("questionId", obj.getInteger("questionId"));
                    q.put("stem", obj.getString("stem"));
                    q.put("options", obj.getList("options", String.class));
                    q.put("answer", obj.getString("answer"));
                    questions.add(q);
                }
                if (!questions.isEmpty()) return questions;
            } catch (Exception e) {
                log.error("解析AI听力题目失败: {}", e.getMessage());
            }
        }
        return getFallbackListeningQuestions();
    }

    private List<Map<String, Object>> getFallbackListeningQuestions() {
        List<Map<String, Object>> list = new ArrayList<>();
        String[][] data = {
            {"What is the main topic of the conversation?", "A. Education", "B. Technology", "C. Environment", "D. Health", "A"},
            {"What does the speaker suggest about the situation?", "A. It is improving", "B. It is getting worse", "C. It remains unchanged", "D. It is unpredictable", "B"},
            {"What can be inferred from the passage?", "A. The problem is solved", "B. More effort is needed", "C. Everyone agrees", "D. No action required", "B"},
            {"What is the speaker's attitude?", "A. Optimistic", "B. Pessimistic", "C. Neutral", "D. Concerned", "D"},
        };
        for (int i = 0; i < data.length; i++) {
            Map<String, Object> q = new HashMap<>();
            q.put("questionId", i + 1);
            q.put("stem", data[i][0]);
            q.put("options", Arrays.asList(data[i][1], data[i][2], data[i][3], data[i][4]));
            q.put("answer", data[i][5]);
            list.add(q);
        }
        return list;
    }

    private List<Map<String, Object>> generateSpeakingPromptsByAI(String examType) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语出题专家。请生成3道口语朗读题。\n\n");
        prompt.append("【考试类型】").append(examType != null ? examType : "CET4").append("\n\n");
        prompt.append("【要求】\n");
        prompt.append("1. 每道题是一句英文句子，长度适中（10-25词）\n");
        prompt.append("2. 难度与考试类型匹配\n");
        prompt.append("3. 涵盖不同语音现象（连读、重音、语调等）\n");
        prompt.append("4. 输出严格JSON数组，不要任何额外文字\n\n");
        prompt.append("【输出格式】\n");
        prompt.append("[\n");
        prompt.append("  {\"promptId\": 1, \"text\": \"英文句子\"},\n");
        prompt.append("  ...\n");
        prompt.append("]\n");

        Map<String, Object> aiResult = aiService.callChatAPIStraight(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            try {
                String content = aiResult.get("content").toString()
                        .replace("```json", "").replace("```", "").trim();
                com.alibaba.fastjson2.JSONArray arr = JSON.parseArray(content);
                List<Map<String, Object>> prompts = new ArrayList<>();
                for (int i = 0; i < arr.size(); i++) {
                    com.alibaba.fastjson2.JSONObject obj = arr.getJSONObject(i);
                    Map<String, Object> p = new HashMap<>();
                    p.put("promptId", obj.getInteger("promptId"));
                    p.put("text", obj.getString("text"));
                    prompts.add(p);
                }
                if (!prompts.isEmpty()) return prompts;
            } catch (Exception e) {
                log.error("解析AI口语题目失败: {}", e.getMessage());
            }
        }
        return getFallbackSpeakingPrompts();
    }

    private List<Map<String, Object>> getFallbackSpeakingPrompts() {
        List<Map<String, Object>> list = new ArrayList<>();
        String[] texts = {
            "The quick brown fox jumps over the lazy dog near the river bank.",
            "I believe that education is the most powerful weapon which you can use to change the world.",
            "Technology has dramatically changed the way we communicate with each other in modern society."
        };
        for (int i = 0; i < texts.length; i++) {
            Map<String, Object> p = new HashMap<>();
            p.put("promptId", i + 1);
            p.put("text", texts[i]);
            list.add(p);
        }
        return list;
    }
}
