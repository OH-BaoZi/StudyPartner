package demo16.backend.controller;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.client.GlmVisionClient;
import demo16.backend.common.Result;
import demo16.backend.dto.MasteryDeltaDTO;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.wrong.WrongQuestionService;
import demo16.backend.util.JsonTolerance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 错题本接口：列表/计数/解决态/手动与拍照录入/同类题重练。
 * studentId 一律取自服务端令牌，不接受前端传值。
 */
@RestController
@Slf4j
@RequestMapping("/api/wrong-questions")
public class WrongQuestionController {

    @Autowired
    private WrongQuestionService wrongQuestionService;
    @Autowired
    private demo16.backend.service.word.WordReviewService wordReviewService;
    @Autowired
    private KnowledgeMasteryService knowledgeMasteryService;
    @Autowired
    private GlmVisionClient glmVisionClient;
    @Autowired
    private AIService aiService;
    @Autowired
    private CurrentUser currentUser;

    /** 错题列表（status/knowledgeId 可空不过滤），最新在前 */
    @GetMapping
    public Result list(@RequestParam(required = false) String status,
                       @RequestParam(required = false) String knowledgeId,
                       @RequestParam(defaultValue = "50") Integer limit) {
        String studentId = currentUser.requiredStudentId();
        return Result.success(wrongQuestionService.listByStudent(studentId, status, knowledgeId, limit));
    }

    /** 未解决错题数（角标/开场提醒用） */
    @GetMapping("/unresolved-count")
    public Result unresolvedCount() {
        return Result.success(Map.of("count", wrongQuestionService.countUnresolved(currentUser.requiredStudentId())));
    }

    /** 今日到期复习汇总：到期待复习单词数 + 到期待重练错题数（学习中心提醒卡/agent 注入用） */
    @GetMapping("/due-summary")
    public Result dueSummary() {
        String studentId = currentUser.requiredStudentId();
        return Result.success(Map.of(
                "dueWords", wordReviewService.countDue(studentId),
                "dueWrongQuestions", wrongQuestionService.countDue(studentId)));
    }

    /** 某知识点下的未解决错题（图谱节点详情用） */
    @GetMapping("/by-knowledge/{knowledgeId}")
    public Result byKnowledge(@PathVariable String knowledgeId,
                              @RequestParam(defaultValue = "10") Integer limit) {
        return Result.success(wrongQuestionService.unresolvedByKnowledge(
                currentUser.requiredStudentId(), knowledgeId, limit));
    }

    /** 手动/拍照确认后录入 */
    @PostMapping
    public Result add(@RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        String stem = str(body.get("stem"));
        if (stem == null || stem.isBlank()) {
            return Result.error("题目内容不能为空");
        }
        Object options = body.get("options");
        WrongQuestion saved = wrongQuestionService.recordWrong(
                studentId,
                strOrDefault(body.get("sourceType"), WrongQuestion.SOURCE_MANUAL),
                toLong(body.get("sourceQuestionId")),
                stem,
                options instanceof List ? JSON.toJSONString(options) : str(options),
                str(body.get("userAnswer")),
                str(body.get("correctAnswer")),
                str(body.get("analysis")),
                str(body.get("knowledgePoint")),
                toInteger(body.get("difficulty")));
        return Result.success(saved);
    }

    /** 标记已解决 */
    @PostMapping("/{id}/resolve")
    public Result resolve(@PathVariable Long id) {
        boolean ok = wrongQuestionService.markResolved(id);
        return ok ? Result.success(Map.of("resolved", true)) : Result.error("错题不存在");
    }

    /**
     * 拍照识别：上传错题图片 → 视觉模型抽取题目草稿（不入库）。
     * 用户在确认表单中核对/修改后走 POST /api/wrong-questions 落库。
     */
    @PostMapping("/recognize")
    public Result recognize(@RequestParam("file") MultipartFile file) {
        currentUser.requiredStudentId();
        if (file == null || file.isEmpty()) {
            return Result.error("请上传错题图片");
        }
        String mime = file.getContentType() == null ? "image/jpeg" : file.getContentType();
        if (!mime.startsWith("image/")) {
            return Result.error("仅支持图片文件（jpg/png）");
        }
        try {
            String base64 = Base64.getEncoder().encodeToString(file.getBytes());
            return Result.success(glmVisionClient.recognizeQuestion(base64, mime));
        } catch (Exception e) {
            log.warn("图片识别失败：{}", e.getMessage());
            return Result.error(e.getMessage() == null ? "识别失败，请重试" : e.getMessage());
        }
    }

    /**
     * 生成同类题（C2）：以错题为种子出 1 道同考点变体题。
     * 返回完整题目（含答案与解析）——批改在提交时由服务端完成。
     */
    @PostMapping("/{id}/similar")
    public Result similar(@PathVariable Long id) {
        String studentId = currentUser.requiredStudentId();
        WrongQuestion wq = wrongQuestionService.getById(id);
        if (wq == null || !studentId.equals(wq.getStudentId())) {
            return Result.notFound("错题不存在");
        }
        String prompt = buildSimilarPrompt(wq);
        Map<String, Object> aiResponse = aiService.callChatAPI(studentId, "similar_question", prompt);
        if (aiResponse == null || !Boolean.TRUE.equals(aiResponse.get("success"))) {
            return Result.error("同类题生成失败，请稍后重试");
        }
        Map<String, Object> question = toMap(JsonTolerance.tryParseObject(String.valueOf(aiResponse.get("content"))));
        if (question == null || question.get("stem") == null || String.valueOf(question.get("stem")).isBlank()) {
            return Result.error("同类题解析失败，请重试");
        }
        return Result.success(Map.of(
                "wrongQuestionId", id,
                "question", question
        ));
    }

    /**
     * 重练提交（C2）：服务端判分 → 更新错题状态 + 难度加权掌握度。
     * 判分规则：单选（字母）精确比较；其他题型归一化文本比较。
     */
    @PostMapping("/{id}/repractice")
    public Result repractice(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String studentId = currentUser.requiredStudentId();
        WrongQuestion wq = wrongQuestionService.getById(id);
        if (wq == null || !studentId.equals(wq.getStudentId())) {
            return Result.notFound("错题不存在");
        }
        String stem = str(body.get("stem"));
        String userAnswer = str(body.get("userAnswer"));
        String correctAnswer = str(body.get("correctAnswer"));
        String analysis = str(body.get("analysis"));
        Integer difficulty = toInteger(body.get("difficulty"));
        String knowledgeHint = str(body.get("knowledgePoint"));
        if (knowledgeHint == null || knowledgeHint.isBlank()) {
            knowledgeHint = wq.getKnowledgeName() != null ? wq.getKnowledgeName()
                    : (wq.getKnowledgeId() != null ? wq.getKnowledgeId() : null);
        }
        if (userAnswer == null || userAnswer.isBlank() || correctAnswer == null || correctAnswer.isBlank()) {
            return Result.error("缺少作答或答案");
        }

        boolean correct = isAnswerCorrect(userAnswer, correctAnswer);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("correct", correct);

        // 错题状态与计数
        if (correct) {
            wrongQuestionService.markResolved(id);
        } else {
            // 再错一次：wrong_count 累加，并刷新最新作答
            wrongQuestionService.recordWrong(studentId, WrongQuestion.SOURCE_AGENT_EVAL,
                    wq.getSourceQuestionId(), stem != null ? stem : wq.getStem(),
                    null, userAnswer, correctAnswer, analysis, knowledgeHint, difficulty);
        }

        // 掌握度按难度加权回写（走统一出口，匹配不到知识点时静默跳过）
        List<MasteryDeltaDTO> deltas = knowledgeMasteryService.updateByWeakPointsWithDelta(
                studentId, List.of(knowledgeHint == null ? "综合" : knowledgeHint),
                correct ? 1 : 0, 1, difficulty);
        if (!deltas.isEmpty()) {
            resp.put("masteryDelta", deltas);
        }
        resp.put("analysis", analysis);
        return Result.success(resp);
    }

    // ==================== 内部辅助 ====================

    /** 同类题生成 prompt：带错题上下文，输出与 generate_questions 相同的 JSON 结构 */
    private String buildSimilarPrompt(WrongQuestion wq) {
        StringBuilder p = new StringBuilder();
        p.append("你是一名四六级英语命题老师。学生做错了下面这道题，请出 1 道**同考点、同题型、难度相近**的变体题帮助他重练。\n\n");
        p.append("【原错题】\n").append(wq.getStem()).append("\n");
        if (wq.getOptions() != null && !wq.getOptions().isBlank()) {
            p.append("选项：").append(wq.getOptions()).append("\n");
        }
        if (wq.getUserAnswer() != null) {
            p.append("学生的错误作答：").append(wq.getUserAnswer()).append("\n");
        }
        if (wq.getCorrectAnswer() != null) {
            p.append("正确答案：").append(wq.getCorrectAnswer()).append("\n");
        }
        if (wq.getKnowledgeName() != null) {
            p.append("考查知识点：").append(wq.getKnowledgeName()).append("\n");
        }
        p.append("\n【出题要求】\n")
                .append("- 必须考查同一个知识点，但情境/句子/干扰项都要与原题不同\n")
                .append("- 针对学生之前的错因设置干扰项\n\n")
                .append("【输出要求】严格返回 JSON 对象，不要任何解释文字：\n")
                .append("{\"stem\":\"题干\",\"options\":[\"A. ...\",\"B. ...\",\"C. ...\",\"D. ...\"],")
                .append("\"answer\":\"正确答案字母\",\"analysis\":\"简要解析\",\"knowledgePoint\":\"")
                .append(wq.getKnowledgeName() == null ? "考查的知识点" : wq.getKnowledgeName())
                .append("\",\"difficulty\":")
                .append(wq.getDifficulty() == null ? 3 : wq.getDifficulty()).append("}\n");
        return p.toString();
    }

    /** 判分：单选字母精确比较；其他题型归一化文本比较 */
    private boolean isAnswerCorrect(String userAnswer, String correctAnswer) {
        String userLetter = extractLetter(userAnswer);
        String correctLetter = extractLetter(correctAnswer);
        if (userLetter != null && correctLetter != null) {
            return userLetter.equals(correctLetter);
        }
        return normalizeText(userAnswer).equals(normalizeText(correctAnswer))
                || normalizeText(userAnswer).contains(normalizeText(correctAnswer))
                || normalizeText(correctAnswer).contains(normalizeText(userAnswer));
    }

    /** 从作答中提取选项字母（支持 "C"、"C. xxx"、"答案是C"） */
    private String extractLetter(String answer) {
        if (answer == null) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^\\s*[:：是的]?(?:答案是|我选|选)?\\s*([A-Da-d])\\b")
                .matcher(answer.trim());
        if (m.find()) {
            return m.group(1).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    private String normalizeText(String text) {
        if (text == null) return "";
        return text.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Punct}\\u3000-\\u303F\\uFF00-\\uFFEF]+", "");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(Object obj) {
        return JSON.parseObject(JSON.toJSONString(obj), Map.class);
    }

    private String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private String strOrDefault(Object v, String def) {
        String s = str(v);
        return s == null || s.isBlank() ? def : s;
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
}
