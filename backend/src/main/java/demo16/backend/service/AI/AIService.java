package demo16.backend.service.AI;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.QuestionBank;
import demo16.backend.entity.StudentProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import jakarta.annotation.PostConstruct;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import demo16.backend.util.JsonArrayNormalizer;

@Slf4j
@Service
public class AIService {

    private static final String INTERNAL_REASONING_INSTRUCTION = "请先在内部进行分步分析、校验事实和输出格式，再给出最终结果；不要输出详细思维链、隐藏推理或内部草稿，只输出用户需要的结论或指定格式。";

    @Autowired
    @Qualifier("aiWebClient")
    private WebClient webClient;

    @Autowired
    @Qualifier("visionWebClient")
    private WebClient visionWebClient;

    @Autowired
    private BusinessAiService businessAiService;

    @Value("${ai.deepseek.model}")
    private String model;

    @Value("${ai.deepseek.api-key:}")
    private String apiKey;

    @Value("${ai.vision.model}")
    private String visionModel;

    @Autowired
    private demo16.backend.mapper.LearningPlanMapper learningPlanMapper;
    @Autowired
    private demo16.backend.service.cache.ProfileCacheService profileCacheService;
    @Autowired
    private demo16.backend.service.cache.LearningPlanCacheService learningPlanCacheService;

    @Autowired
    private demo16.backend.security.CurrentUser currentUser;

    @PostConstruct
    public void logConfigurationStatus() {
        log.info("DeepSeek 配置状态：model={}, apiKeyConfigured={}, apiKeyLength={}",
                model,
                apiKey != null && !apiKey.isBlank(),
                apiKey == null ? 0 : apiKey.length());
    }

    //文字/文件诊断分析
    public Map<String, Object> analyzeDiagnosis(String studentId, MultipartFile file, String description, String examType) {
        String prompt = buildDiagnosisPrompt(studentId, file, description, examType);
        Map<String, Object> result = callDSAPI(prompt);
        if (!Boolean.TRUE.equals(result.get("success"))) {
            log.warn("AI 诊断返回失败，使用默认评分");
            result.put("vocabularyScore", 0);
            result.put("grammarScore", 0);
            result.put("readingScore", 0);
            result.put("listeningScore", 0);
            result.put("writingScore", 0);
            result.put("speakingScore", 0);
            result.put("weaknesses", List.of("AI评估暂不可用"));
            result.put("strengths", List.of("AI评估暂不可用"));
            result.put("success", true);
        }
        return result;
    }

    //根据测试分析考试学情
    public Map<String, Object> analyzeDiagnosisByExam(List<QuestionBank> errorlist, List<QuestionBank> correctlist, double rate, String examType) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语考试诊断专家。根据学生的答题情况，分析其知识掌握程度和学习薄弱环节。\n\n");

        // ⭐ Few-shot 示例
        prompt.append("【示例输入】\n");
        prompt.append("考试类型：CET4\n");
        prompt.append("正确率：70%\n");
        prompt.append("错题详情：\n");
        prompt.append("- 题目：The teacher suggested that he _____ harder.\n");
        prompt.append("  知识点：虚拟语气\n");
        prompt.append("  难度：3\n");
        prompt.append("- 题目：He told me _____ he would come.\n");
        prompt.append("  知识点：宾语从句\n");
        prompt.append("  难度：2\n\n");

        prompt.append("【示例输出】\n");
        prompt.append("{\n");
        prompt.append("  \"success\": true,\n");
        prompt.append("  \"vocabularyScore\": 65,\n");
        prompt.append("  \"grammarScore\": 55,\n");
        prompt.append("  \"readingScore\": 70,\n");
        prompt.append("  \"listeningScore\": 60,\n");
        prompt.append("  \"writingScore\": 60,\n");
        prompt.append("  \"speakingScore\": 55,\n");
        prompt.append("  \"weaknesses\": [\"虚拟语气\", \"宾语从句\"],\n");
        prompt.append("  \"strengths\": [\"阅读理解\"],\n");
        prompt.append("  \"suggestions\": \"重点加强虚拟语法和宾语从句的专项训练；保持阅读优势；建议每天语法练习30分钟\"\n");
        prompt.append("}\n\n");

        // 实际数据
        prompt.append("【基本信息】\n");
        if (examType != null && !examType.isBlank()) {
            prompt.append("考试类型：").append(examType).append("（请根据该考试等级校准评分，同分在不同等级含义不同）\n");
        }
        prompt.append(String.format("正确率：%.2f%%\n", rate));
        prompt.append(String.format("正确题目数：%d\n", correctlist.size()));
        prompt.append(String.format("错误题目数：%d\n", errorlist.size()));

        if (!errorlist.isEmpty()) {
            prompt.append("\n【错题详情】\n");
            for (QuestionBank question : errorlist) {
                prompt.append(String.format("- 题目：%s\n", question.getStem()));
                prompt.append(String.format("  知识点：%s\n", question.getKnowledgePoint()));
                prompt.append(String.format("  难度：%d\n", question.getDifficulty()));
            }
        }

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("未读取到 DeepSeek API Key（支持 DEEPSEEK_API_KEY/AI_DEEPSEEK_API_KEY 或 --ai.deepseek.api-key），试卷诊断使用本地评估");
            return buildExamFallbackResult(errorlist, correctlist, rate);
        }

        log.info("试卷诊断调用 DeepSeek：model={}, apiKeyConfigured={}, apiKeyLength={}",
                model, true, apiKey.length());

        Map<String, Object> result = callDSAPI(prompt.toString());
        if (!Boolean.TRUE.equals(result.get("success"))) {
            log.warn("AI 诊断返回失败，使用基于答题结果的本地评估");
            result = buildExamFallbackResult(errorlist, correctlist, rate);
            result.put("success", true);
        }
        return result;
    }

    /** Keeps exam diagnosis useful when the optional LLM service is unavailable. */
    private Map<String, Object> buildExamFallbackResult(List<QuestionBank> errors,
                                                         List<QuestionBank> correct,
                                                         double rate) {
        Map<String, Object> result = new HashMap<>();
        int score = (int) Math.round(Math.max(0, Math.min(100, rate)));
        result.put("vocabularyScore", score);
        result.put("grammarScore", score);
        result.put("readingScore", score);
        result.put("listeningScore", score);
        result.put("writingScore", score);
        result.put("speakingScore", score);

        LinkedHashSet<String> weaknesses = new LinkedHashSet<>();
        for (QuestionBank question : errors) {
            if (question.getKnowledgePoint() != null && !question.getKnowledgePoint().isBlank()) {
                weaknesses.add(question.getKnowledgePoint().trim());
            }
        }
        if (weaknesses.isEmpty() && score < 60) weaknesses.add("基础知识巩固");
        if (weaknesses.isEmpty() && score < 80) weaknesses.add("综合运用能力");
        if (weaknesses.isEmpty()) weaknesses.add("暂无明显薄弱项");

        LinkedHashSet<String> strengths = new LinkedHashSet<>();
        if (score >= 80) strengths.add("综合答题表现");
        if (correct != null && !correct.isEmpty()) strengths.add("已掌握部分题型");
        if (strengths.isEmpty()) strengths.add("学习基础待提升");
        result.put("weaknesses", JsonArrayNormalizer.normalize(weaknesses));
        result.put("strengths", JsonArrayNormalizer.normalize(strengths));
        return result;
    }

    //构建文字诊断的提示词
    private String buildDiagnosisPrompt(String studentId, MultipartFile file, String description, String examType) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语学习诊断专家，拥有10年的英语教学水平，桃李天下，请根据以下信息分析学生的学习情况：\n\n");
        prompt.append("【重要】你必须严格按照示例的格式和风格输出JSON结果。\n\n");
        prompt.append("【学生ID】").append(studentId).append("\n");
        if (examType != null && !examType.isBlank()) {
            prompt.append("【考试类型】").append(examType).append("（请根据该考试等级的标准来校准评分，\n");
            prompt.append("例如：小学英语60分已经是优秀，但CET6的60分属于薄弱；评分必须反映学生在目标考试中的真实水平）\n");
        }

        prompt.append("【任务要求】\n");
        prompt.append("1、根据上传的材料内容，评估相关的能力维度，**只评估材料能反映出的能力**\n");
        prompt.append("2、如果材料无法反映某项能力（例如翻译文件无法反映听力和口语），将该能力评分设为 null，不要随意猜测\n");
        prompt.append("3、识别学生的薄弱项和优势\n");
        prompt.append("4、给出针对性的学习建议\n\n");

        // ⭐ Few-shot 示例 1
        prompt.append("【示例输入 1】\n");
        prompt.append("我是一名大二学生，准备参加四级考试。词汇量约2500，听力很差，阅读还行，语法基础薄弱。\n\n");

        prompt.append("【示例输出 1】\n");
        prompt.append("{\n");
        prompt.append("  \"success\": true,\n");
        prompt.append("  \"vocabularyScore\": 45,\n");
        prompt.append("  \"grammarScore\": 50,\n");
        prompt.append("  \"readingScore\": 60,\n");
        prompt.append("  \"listeningScore\": 40,\n");
        prompt.append("  \"writingScore\": 50,\n");
        prompt.append("  \"speakingScore\": 45,\n");
        prompt.append("  \"weaknesses\": [\"听力理解\", \"语法基础\", \"词汇量不足\"],\n");
        prompt.append("  \"strengths\": [\"阅读基础\"],\n");
        prompt.append("  \"suggestions\": \"重点突破听力，每天练习30分钟；加强语法专项训练；制定词汇背诵计划，每天50个单词\"\n");
        prompt.append("}\n\n");

        // ⭐ Few-shot 示例 2：翻译文件
        prompt.append("【示例输入 2（翻译练习）】\n");
        prompt.append("学生上传了一份中译英翻译练习文件，内容为一段中文段落翻译成英文。\n\n");

        prompt.append("【示例输出 2】\n");
        prompt.append("{\n");
        prompt.append("  \"success\": true,\n");
        prompt.append("  \"vocabularyScore\": 70,\n");
        prompt.append("  \"grammarScore\": 65,\n");
        prompt.append("  \"readingScore\": null,\n");
        prompt.append("  \"listeningScore\": null,\n");
        prompt.append("  \"writingScore\": 68,\n");
        prompt.append("  \"speakingScore\": null,\n");
        prompt.append("  \"weaknesses\": [\"长难句翻译\", \"时态一致性\"],\n");
        prompt.append("  \"strengths\": [\"词汇运用\", \"句意传达\"],\n");
        prompt.append("  \"suggestions\": \"加强长难句翻译练习，注意中英文语序差异；强化时态一致性训练\"\n");
        prompt.append("}\n\n");

        // 添加文件内容
        if (file != null && !file.isEmpty()) {
            String fileContent = extractFileContent(file);
            prompt.append("【上传文件内容】\n").append(fileContent).append("\n\n");
        }

        // 添加学生自述
        if (description != null && !description.trim().isEmpty()) {
            prompt.append("【学生自述】\n").append(description).append("\n\n");
        }

        return prompt.toString();
    }

    //调用 DeepSeek API
    private Map<String, Object> callDSAPI(String prompt) {
        try {
            // 该链路的下游是 extractJSON()，说明期望结构化输出，
            // 因此显式开启 JSON 模式，而不是仅靠提示词要求
            String content = requestCompletion(
                    "你是一位专业的英语学习诊断专家", prompt, 0.7, true);

            if (content == null) {
                return getDefaultResult();
            }

            return extractJSON(content);

        } catch (Exception e) {
            log.error("DeepSeek API 调用失败：{}", e.getMessage(), e);
            return getDefaultResult();
        }
    }

    /**
     * 统一的 Chat Completions 调用。
     *
     * @param systemPrompt  系统提示词
     * @param userPrompt    用户提示词
     * @param temperature   采样温度
     * @param jsonMode      是否开启 JSON 模式（{@code response_format: json_object}）。
     *                      开启后模型被约束输出合法 JSON 对象，可显著降低解析失败率
     * @return 模型回复正文；失败返回 null
     */
    private String requestCompletion(String systemPrompt, String userPrompt,
                                     double temperature, boolean jsonMode) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt + "\n" + INTERNAL_REASONING_INSTRUCTION),
                Map.of("role", "user", "content", userPrompt)
        ));
        requestBody.put("temperature", temperature);
        requestBody.put("thinking", Map.of("type", "enabled"));
        if (jsonMode) {
            // OpenAI 兼容参数：强制模型输出 JSON 对象
            requestBody.put("response_format", Map.of("type", "json_object"));
        }

        try {
            String response = webClient.post()
                    .uri("/v1/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            JSONObject jsonResponse = JSON.parseObject(response);
            if (jsonResponse == null || jsonResponse.getJSONArray("choices") == null
                    || jsonResponse.getJSONArray("choices").isEmpty()) {
                log.error("AI 响应缺少 choices 字段");
                return null;
            }
            return jsonResponse.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");
        } catch (WebClientResponseException e) {
            log.error("调用 AI 接口失败：HTTP {}，model={}，响应={}",
                    e.getStatusCode().value(), model, e.getResponseBodyAsString());
            return null;
        } catch (Exception e) {
            log.error("调用 AI 接口失败（model={}）：{}", model, e.getMessage(), e);
            return null;
        }
    }

    //解析 JSON 响应
    private Map<String, Object> extractJSON(String content) {
        try {
            content = content.replace("```json", "").replace("```", "").trim();
            return JSON.parseObject(content, Map.class);
        } catch (Exception e) {
            log.error("JSON 解析失败：{}", e.getMessage());
            return getDefaultResult();
        }
    }

    //默认返回结果
    private Map<String, Object> getDefaultResult() {
        Map<String, Object> result = new HashMap<>();
        result.put("success", false);
        result.put("vocabularyScore", 0);
        result.put("grammarScore", 0);
        result.put("readingScore", 0);
        result.put("listeningScore", 0);
        result.put("writingScore", 0);
        result.put("speakingScore", 0);
        result.put("weaknesses", List.of("暂无分析结果"));
        result.put("strengths", List.of("暂无分析结果"));
        return result;
    }

    //提取文件内容
    public String extractFileContent(MultipartFile file) {
        try {
            String contentType = file.getContentType();
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
            //文本文件处理
            if (contentType != null && contentType.startsWith("text/")) {
                return new String(file.getBytes(), StandardCharsets.UTF_8);
            }
            //图片文件处理
            if (contentType != null && contentType.startsWith("image/")) {
                return extractTextFromImageByAI(file.getBytes(), contentType);
            }
            //docx 文件处理（Apache POI）
            if (filename.endsWith(".docx") || (contentType != null && contentType.contains("word"))) {
                return extractTextFromWord(file);
            }
            //pdf 文件处理（Apache PDFBox）
            if (filename.endsWith(".pdf") || (contentType != null && contentType.equals("application/pdf"))) {
                return extractTextFromPdf(file);
            }
            return "";
        } catch (Exception e) {
            log.error("文件读取失败：{}", e.getMessage());
            return "";
        }
    }

    //从 Word 文档提取文本（仅支持 .docx，POI 5.x 不再支持 .doc 老格式）
    private String extractTextFromWord(MultipartFile file) {
        try (java.io.InputStream is = file.getInputStream();
             org.apache.poi.xwpf.usermodel.XWPFDocument doc = new org.apache.poi.xwpf.usermodel.XWPFDocument(is)) {
            StringBuilder sb = new StringBuilder();
            for (org.apache.poi.xwpf.usermodel.XWPFParagraph p : doc.getParagraphs()) {
                sb.append(p.getText()).append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            log.error("Word 文件解析失败：{}", e.getMessage());
            return "";
        }
    }

    //从 PDF 文档提取文本（PDFBox 3.x）
    private String extractTextFromPdf(MultipartFile file) {
        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.Loader.loadPDF(file.getBytes())) {
            org.apache.pdfbox.text.PDFTextStripper stripper = new org.apache.pdfbox.text.PDFTextStripper();
            String text = stripper.getText(document);
            return text != null ? text : "";
        } catch (Exception e) {
            log.error("PDF 文件解析失败：{}", e.getMessage());
            return "";
        }
    }

    //使用 DeepSeek 识别图片
    private String extractTextFromImageByAI(byte[] imageBytes, String contentType) {
        try {
            //图片转成 base64 用于将图片翻译成文本
            String base64Image = Base64.getEncoder().encodeToString(imageBytes);
            //构建请求（GLM-4V 使用 OpenAI 兼容格式）
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", visionModel);
            requestBody.put("messages", List.of(
                    Map.of("role", "user", "content", List.of(
                            Map.of("type", "text", "text", "请先在内部逐步分析图片内容，再提取图片中的所有文字；不要输出思维链，只输出识别到的文字内容"),
                            Map.of("type", "image_url", "image_url", Map.of(
                                    "url", "data:" + contentType + ";base64," + base64Image
                            ))
                    ))
            ));

            //调用视觉模型 API
            String response = visionWebClient.post()
                    .uri("/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            //解析响应
            JSONObject jsonResponse = JSON.parseObject(response);
            return jsonResponse
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");
        } catch (Exception e) {
            log.error("GLM-4V 图片识别失败：{}", e.getMessage());
            return "";
        }
    }


    /**
     * 默认业务调用：自动解析当前登录学生并注入学情上下文。
     *
     * <p>在请求线程上运行（Controller/Service 链路）时自动注入；
     * 异步线程（如 SSE 的工具执行）没有请求上下文，自动跳过注入——
     * 这类场景请改用 {@link #callChatAPI(String, String, String)} 显式传 studentId。
     * 批处理/评分等不需要学情的场景请用 {@link #callChatAPIStraight(String)}。
     */
    public Map<String, Object> callChatAPI(String prompt) {
        return callChatAPI(resolveCurrentStudentId(), "general", prompt);
    }

    /** 显式豁免注入的调用：批处理（图谱维护）、客观评分、字段提取等不需要学情的场景 */
    public Map<String, Object> callChatAPIStraight(String prompt) {
        return callChatAPI(null, "general", prompt);
    }

    private String resolveCurrentStudentId() {
        try {
            return currentUser.requiredStudentId();
        } catch (Exception e) {
            // 无请求上下文（异步线程/批处理）时跳过注入，调用方需显式传 studentId
            return null;
        }
    }

    /** 显式传学生身份的业务调用：唯一由调用方控制注入的入口（异步线程场景必用） */
    public Map<String, Object> callChatAPI(String studentId, String taskType, String prompt) {
        try {
            return businessAiService.chat(studentId, taskType,
                    "你是一个专业的英语学习助手，同时是一名专业的英语学习诊断专家。"
                            + INTERNAL_REASONING_INSTRUCTION,
                    prompt);
        } catch (Exception e) {
            log.error("统一 AI 业务调用失败：{}", e.getMessage(), e);
            Map<String, Object> result = new HashMap<>();
            result.put("content", "抱歉，AI服务暂时不可用，请稍后重试。");
            result.put("success", false);
            return result;
        }
    }
    //根据学生学情生成学习计划
    public Map<String, Object> createLearningPlans(StudentProfile profile, GeneratePlanDTO dto) {
        StringBuilder prompt = new StringBuilder();
        //角色定义
        prompt.append("你是一名专业的英语学习规划师，擅长根据学生学情制定个性化学习计划\n");

        //示例输出
        String exampleExam = ExamTypeUtil.resolveExamType(profile.getExamType(), "通用");
        String exampleExamLabel = ExamTypeUtil.displayName(exampleExam);
        prompt.append("【输出示例】\n");
        prompt.append("{\n");
        prompt.append("  \"planName\": \"").append(exampleExamLabel).append("提升计划\",\n");
        prompt.append("  \"longTermGoal\": \"3个月后达到").append(exampleExamLabel).append("目标分数\",\n");
        prompt.append("  \"endDate\": \"2026-12-31\",\n");
        prompt.append("  \"milestones\": [\n");
        prompt.append("    {\"week\": 1, \"focus\": \"听力突破\", \"target\": \"听力正确率达60%\"},\n");
        prompt.append("    {\"week\": 2, \"focus\": \"语法强化\", \"target\": \"掌握虚拟语法和定语从句\"}\n");
        prompt.append("  ],\n");
        prompt.append("  \"weeklyPlans\": [\n");
        prompt.append("    {\n");
        prompt.append("      \"week\": 1,\n");
        prompt.append("      \"tasks\": [\n");
        prompt.append("        {\"day\": \"周一\", \"type\": \"LISTENING\", \"detail\": \"完成一篇听力训练（").append(exampleExam).append("短文精听）\", \"duration\": 15},\n");
        prompt.append("        {\"day\": \"周一\", \"type\": \"GRAMMAR\", \"detail\": \"完成语法训练（虚拟语气与时态）\", \"duration\": 10},\n");
        prompt.append("        {\"day\": \"周二\", \"type\": \"READING\", \"detail\": \"完成一篇阅读训练（").append(exampleExam).append("阅读）\", \"duration\": 15},\n");
        prompt.append("        {\"day\": \"周二\", \"type\": \"SPEAKING\", \"detail\": \"完成口语训练（朗读短文并录音）\", \"duration\": 10}\n");
        prompt.append("      ]\n");
        prompt.append("    }\n");
        prompt.append("  ]\n");
        prompt.append("}\n\n");

        // 输出要求
        prompt.append("【要求】\n");
        prompt.append("1. 根据薄弱项重点安排相关训练（如：听力差→多安排LISTENING）\n");
        prompt.append("2. 保持优势项的练习（每天10-15分钟）\n");
        prompt.append("3. 计划周期为 4 周（如果截止日期更近，请按比例压缩）\n");
        prompt.append("4. 严格返回 JSON 格式，不要任何额外说明文字\n");
        prompt.append("5. 不要生成任何图表、图片、可视化内容，只生成纯文本学习任务\n");
        prompt.append("6. detail 字段统一格式：\"完成XXX训练（具体内容）\"，括号内写明具体知识点/材料\n");
        prompt.append("7. detail 要包含足够信息，让后续出题 AI 能根据标题生成对应题目\n");
        prompt.append("   - 听力：\"完成一篇听力训练（").append(exampleExam).append("短文精听）\"\n");
        prompt.append("   - 阅读：\"完成一篇阅读训练（科技类文章）\"\n");
        prompt.append("   - 语法：\"完成语法训练（虚拟语气与时态）\"\n");
        prompt.append("   - 口语：\"完成口语训练（朗读短文并录音）\"不是\"完成口语训练（讨论爱好）\"\n");
        prompt.append("   - 写作：\"完成写作训练（议论文写作）\"\n");
        prompt.append("   - 词汇：\"完成词汇训练（").append(exampleExam).append("核心词汇）\"\n");

        //学生学情画像
        prompt.append("【学生学情画像】\n");
        if (profile.getExamType() != null && !profile.getExamType().isBlank()) {
            prompt.append("- 考试类型：").append(ExamTypeUtil.displayName(profile.getExamType())).append("\n");
        }
        String examType = profile.getExamType();
        String examLabel = ExamTypeUtil.displayName(examType);
        prompt.append(String.format("- 词汇：%d分（%s水平）\n", profile.getVocabularyScore() != null ? profile.getVocabularyScore() : 0, examLabel));
        prompt.append(String.format("- 语法：%d分\n", profile.getGrammarScore() != null ? profile.getGrammarScore() : 0));
        prompt.append(String.format("- 阅读：%d分\n", profile.getReadingScore() != null ? profile.getReadingScore() : 0));
        prompt.append(String.format("- 听力：%d分\n", profile.getListeningScore() != null ? profile.getListeningScore() : 0));
        prompt.append(String.format("- 写作：%d分\n", profile.getWritingScore() != null ? profile.getWritingScore() : 0));
        prompt.append(String.format("- 口语：%d分\n", profile.getSpeakingScore() != null ? profile.getSpeakingScore() : 0));
        prompt.append("- 薄弱项：").append(profile.getWeaknesses() != null && !profile.getWeaknesses().isEmpty() ? profile.getWeaknesses() : "未知").append("\n");
        prompt.append("- 优势项：").append(profile.getStrengths() != null && !profile.getStrengths().isEmpty() ? profile.getStrengths() : "未知").append("\n\n");

        //学生目标（优先使用学情画像中的考试类型，DTO 的 targetExam 仅作为补充参考）
        prompt.append("【学生目标】\n");
        if (dto.getTargetExam() != null && !dto.getTargetExam().isBlank()
                && (profile.getExamType() == null || profile.getExamType().isBlank())) {
            prompt.append("- 目标考试：").append(dto.getTargetExam()).append("\n");
        }
        Integer targetScore = profile.getTargetScore() != null ? profile.getTargetScore() : dto.getTargetScore();
        if (targetScore != null) {
            prompt.append("- 目标分数：").append(targetScore).append("\n");
        }
        if (dto.getDeadline() != null) {
            prompt.append("- 截止日期：").append(dto.getDeadline()).append("\n");
        }
        if (dto.getDescription() != null) {
            prompt.append("- 额外说明：").append(dto.getDescription()).append("\n");
        }
        prompt.append("\n");

        log.info("调用 AI 生成学习计划，学生ID: {}", profile.getStudentId());
        return callDSAPI(prompt.toString());
    }

    //根据当前学情，完成进度，调整计划
    public Map<String, Object> adjustLearningPlans(StudentProfile profile, Map<String, Object> oldPlan, AdjustPlanDTO dto) {
        StringBuilder prompt = new StringBuilder();

        // 角色定义
        prompt.append("你是一名专业的英语学习规划师，擅长根据学生反馈调整学习计划。\n\n");

        //最新学情画像
        prompt.append("【学生最新学情】\n");
        if (profile.getExamType() != null && !profile.getExamType().isBlank()) {
            prompt.append("- 考试类型：").append(profile.getExamType()).append("\n");
        }
        prompt.append(String.format("- 词汇：%d分\n", profile.getVocabularyScore() != null ? profile.getVocabularyScore() : 0));
        prompt.append(String.format("- 语法：%d分\n", profile.getGrammarScore() != null ? profile.getGrammarScore() : 0));
        prompt.append(String.format("- 阅读：%d分\n", profile.getReadingScore() != null ? profile.getReadingScore() : 0));
        prompt.append(String.format("- 听力：%d分\n", profile.getListeningScore() != null ? profile.getListeningScore() : 0));
        prompt.append("- 薄弱项：").append(profile.getWeaknesses() != null && !profile.getWeaknesses().isEmpty() ? profile.getWeaknesses() : "未知").append("\n");
        prompt.append("- 优势项：").append(profile.getStrengths() != null && !profile.getStrengths().isEmpty() ? profile.getStrengths() : "未知").append("\n\n");

        //旧计划
        prompt.append("【旧计划】\n");
        prompt.append(JSON.toJSONString(oldPlan));
        prompt.append("\n\n");

        //调整原因
        prompt.append("【调整原因】\n");
        if (dto.getReason() != null) {
            prompt.append("- 原因：").append(dto.getReason()).append("\n");
        }
        if (dto.getFeedback() != null) {
            prompt.append("- 学生反馈：").append(dto.getFeedback()).append("\n");
        }
        if (dto.getDifficulties() != null) {
            prompt.append("- 困难点：").append(dto.getDifficulties()).append("\n");
        }
        if (dto.getTimeAdjustment() != null) {
            prompt.append("- 时间调整：").append(dto.getTimeAdjustment()).append("\n");
        }
        prompt.append("\n");

        //输出要求
        prompt.append("【要求】\n");
        prompt.append("1. 保留原计划的核心结构（planName、longTermGoal、milestones、weeklyPlans）\n");
        prompt.append("2. 根据学生反馈调整任务内容和难度\n");
        prompt.append("3. 如果有困难点，加强相关训练\n");
        prompt.append("4. 如果有时间调整，重新分配任务时长\n");
        prompt.append("5. 严格返回 JSON 格式，不要其他说明\n");

        log.info("调用 AI 调整学习计划");
        return callDSAPI(prompt.toString());
    }

    /**
     * 重载方法：Controller 直接调用，只需要 planId + dto
     */
    public Map<String, Object> adjustLearningPlans(Long planId, String studentId,
                                                    demo16.backend.dto.AIAdjustPlanDTO dto) {
        // 1. 查询旧计划
        demo16.backend.entity.LearningPlan plan =
                learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) throw new demo16.backend.common.ResourceNotFoundException("学习计划不存在");

        // 2. 获取学情
        demo16.backend.entity.StudentProfile profile = profileCacheService.getProfileWithCache(plan.getStudentId());
        if (profile == null) throw new RuntimeException("学情不存在：" + plan.getStudentId());

        // 3. 解析旧计划
        Map<String, Object> oldPlanMap;
        try { oldPlanMap = JSON.parseObject(plan.getPlanJson(), Map.class); }
        catch (Exception e) { oldPlanMap = new java.util.HashMap<>(); }
        if (oldPlanMap == null) oldPlanMap = new java.util.HashMap<>();

        // 4. 转换为 AdjustPlanDTO
        demo16.backend.dto.AdjustPlanDTO adjustDto = new demo16.backend.dto.AdjustPlanDTO();
        adjustDto.setMode("AI");
        adjustDto.setReason(dto.getReason());
        adjustDto.setFeedback(dto.getFeedback());
        adjustDto.setDifficulties(dto.getDifficulties());
        adjustDto.setTimeAdjustment(dto.getTimeAdjustment());

        // 5. 调用 AI 调整
        Map<String, Object> adjustedPlan = adjustLearningPlans(profile, oldPlanMap, adjustDto);
        if (adjustedPlan == null) throw new RuntimeException("AI 调整失败");

        // 6. 更新数据库
        if (learningPlanMapper.updatePlanJsonOwned(planId, studentId, JSON.toJSONString(adjustedPlan)) == 0) {
            throw new demo16.backend.common.ResourceNotFoundException("学习计划不存在");
        }

        // 7. 清除缓存
        try { learningPlanCacheService.evictLearningPlan(plan.getStudentId()); }
        catch (Exception e) { log.warn("清除缓存失败：{}", e.getMessage()); }

        return adjustedPlan;
    }

    /**
     * 识别学生上传的作业文件是否完成任务
     * @param file 学生上传的作业文件（doc/docx/pdf/txt/jpg/png 等）
     * @param taskName 任务名称
     * @param taskType 任务类型（如 GRAMMAR/WRITING）
     * @param taskDetail 任务详细要求
     * @return { completed, score, feedback, completionRate }
     */
    public Map<String, Object> verifyTaskSubmission(MultipartFile file, String taskName, String taskType, String taskDetail) {
        Map<String, Object> result = new HashMap<>();
        result.put("completed", false);
        result.put("score", 0);
        result.put("completionRate", 0);
        result.put("feedback", "识别失败");

        // 1. 提取文件内容
        String fileContent = extractFileContent(file);
        if (fileContent == null || fileContent.trim().isEmpty()) {
            result.put("feedback", "无法识别文件内容，请确认文件非空且格式正确（支持 doc/docx/pdf/txt/jpg/png）");
            return result;
        }

        // 2. 限制内容长度，避免超长 prompt
        if (fileContent.length() > 6000) {
            fileContent = fileContent.substring(0, 6000) + "\n...(内容过长已截断)";
        }

        // 3. 构建 prompt
        StringBuilder prompt = new StringBuilder();

        // 翻译类任务采用专业翻译评估维度
        boolean isTranslation = taskType != null && "TRANSLATION".equalsIgnoreCase(taskType.trim());
        if (isTranslation) {
            prompt.append("你是一名资深的英语翻译考官，拥有丰富的考试翻译（如 CET 翻译题）评分经验。请根据以下任务要求，评估学生提交的译文质量。\n\n");
            prompt.append("【重要】必须严格按 JSON 格式返回，不要任何额外说明文字。\n\n");

            prompt.append("【翻译任务信息】\n");
            prompt.append("- 任务名称：").append(taskName != null ? taskName : "翻译训练").append("\n");
            prompt.append("- 任务类型：TRANSLATION（翻译训练）\n");
            prompt.append("- 翻译要求与原文：").append(taskDetail != null && !taskDetail.trim().isEmpty() ? taskDetail : "按任务名称判断翻译方向").append("\n\n");

            prompt.append("【学生提交的译文】\n").append(fileContent).append("\n\n");

            prompt.append("【示例输出】\n");
            prompt.append("{\n");
            prompt.append("  \"completed\": true,\n");
            prompt.append("  \"score\": 82,\n");
            prompt.append("  \"completionRate\": 85,\n");
            prompt.append("  \"feedback\": \"译文整体准确，关键词翻译到位。建议：个别长句可调整语序使其更符合目标语言表达习惯，注意时态一致。\"\n");
            prompt.append("}\n\n");

            prompt.append("【翻译评分规则】\n");
            prompt.append("1. completed: 布尔值，译文是否完成（completionRate >= 60 视为完成）\n");
            prompt.append("2. score: 0-100 整数，按准确性（40%）、流畅自然度（30%）、语法与用词（30%）综合评分\n");
            prompt.append("3. completionRate: 0-100 整数，翻译完成度（是否完整覆盖原文、是否跑题或漏译）\n");
            prompt.append("4. feedback: 中文反馈（50-150字），指出译文的忠实度、表达是否自然、具体改进建议\n");
            prompt.append("5. 严格返回 JSON，无多余文字\n");
        } else {
            prompt.append("你是一名严谨的英语学习作业批改老师。请根据以下任务要求，判断学生提交的作业是否完成。\n\n");
            prompt.append("【重要】必须严格按 JSON 格式返回，不要任何额外说明文字。\n\n");

            prompt.append("【任务信息】\n");
            prompt.append("- 任务名称：").append(taskName != null ? taskName : "未命名任务").append("\n");
            prompt.append("- 任务类型：").append(taskType != null ? taskType : "未指定").append("\n");
            prompt.append("- 任务要求：").append(taskDetail != null && !taskDetail.trim().isEmpty() ? taskDetail : "无明确要求，按任务名称判断").append("\n\n");

            prompt.append("【学生提交内容】\n").append(fileContent).append("\n\n");
        }

        prompt.append("【示例输出】\n");
        prompt.append("{\n");
        prompt.append("  \"completed\": true,\n");
        prompt.append("  \"score\": 85,\n");
        prompt.append("  \"completionRate\": 90,\n");
        prompt.append("  \"feedback\": \"作业完成度高，要点覆盖完整。建议优化...\"\n");
        prompt.append("}\n\n");

        prompt.append("【判定规则】\n");
        prompt.append("1. completed: 布尔值，是否完成（completionRate >= 60 视为完成）\n");
        prompt.append("2. score: 0-100 整数，综合得分\n");
        prompt.append("3. completionRate: 0-100 整数，任务完成度百分比\n");
        prompt.append("4. feedback: 中文反馈，说明优点、不足、改进建议（50-150字）\n");
        prompt.append("5. 严格返回 JSON，无多余文字\n");

        // 4. 调用 AI —— 该链路严格依赖 JSON 输出，显式开启 JSON 模式
        try {
            String content = requestCompletion(
                    "你是一名作业批改专家，只返回 JSON 格式结果。", prompt.toString(), 0.7, true);

            if (content == null) {
                result.put("feedback", "AI 识别服务暂时不可用，请稍后重试");
                return result;
            }

            // 5. 解析响应（JSON 模式下仍可能被 markdown 代码块包裹，做一次清洗）
            String cleaned = content.replaceAll("(?s)```json\\s*", "")
                    .replaceAll("(?s)```\\s*$", "").trim();
            JSONObject parsed = JSON.parseObject(cleaned);
            if (parsed == null) {
                result.put("feedback", "无法解析 AI 返回的批改结果，请稍后重试");
                return result;
            }

            result.put("completed", parsed.getBooleanValue("completed"));
            result.put("score", parsed.getIntValue("score"));
            result.put("completionRate", parsed.getIntValue("completionRate"));
            result.put("feedback", parsed.getString("feedback"));
            return result;
        } catch (Exception e) {
            log.error("AI 作业识别失败：{}", e.getMessage(), e);
            result.put("feedback", "AI 识别服务异常，请稍后重试");
            return result;
        }
    }

    /**
     * AI 生成写作训练题目（结合学生学情与考试类型）
     * @param profile 学生学情（可为 null，则生成通用难度题目）
     * @return { success, title, detail, requirements, message }
     */
    public Map<String, Object> generateWritingTopic(StudentProfile profile) {
        return generateWritingTopic(profile, null);
    }

    public Map<String, Object> generateWritingTopic(StudentProfile profile, String taskName) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", false);

        String mode = resolveWritingMode(taskName);
        result.put("mode", mode);

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名英语学习任务设计老师。必须严格按照指定任务模式生成练习，不能把所有模式都生成作文。\n");
        prompt.append("【任务模式】").append(mode).append("\n");
        prompt.append(modeInstructions(mode)).append("\n\n");

        prompt.append("【学生学情】\n");
        if (profile == null) {
            prompt.append("- 无学情数据，请出通用难度题目\n");
        } else {
            prompt.append("- 考试类型：").append(profile.getExamType() != null ? profile.getExamType() : "未指定").append("\n");
            prompt.append("- 目标分数：").append(profile.getTargetScore() != null ? profile.getTargetScore() : "未指定").append("\n");
            prompt.append("- 写作水平(0-100)：").append(profile.getWritingScore() != null ? profile.getWritingScore() : "未评估").append("\n");
            if (profile.getWeaknesses() != null && !profile.getWeaknesses().trim().isEmpty()) {
                prompt.append("- 薄弱点：").append(profile.getWeaknesses()).append("\n");
            }
            if (profile.getStrengths() != null && !profile.getStrengths().trim().isEmpty()) {
                prompt.append("- 优势：").append(profile.getStrengths()).append("\n");
            }
        }
        prompt.append("\n");

        prompt.append("【出题要求】\n");
        prompt.append("1. 严格根据考试类型选择对应难度；小学阶段只出简单内容，禁止四六级/雅思托福难度\n");
        prompt.append("2. 写作水平低于 60 分时出基础话题，60-80 出中等话题，80 以上出思辨性话题\n");
        prompt.append("3. 严格返回 JSON，不要任何额外文字\n");
        prompt.append("4. 输出格式：{\"mode\":\"" ).append(mode).append("\",\"title\":\"任务标题\",\"detail\":\"任务内容或材料\",\"requirements\":[\"要求1\",\"要求2\",\"要求3\"]}\n");
        prompt.append("5. requirements 给出 3-5 条具体写作要求（字数、结构、要点等）\n");

        try {
            Map<String, Object> resp = callChatAPI(prompt.toString());
            if (!Boolean.TRUE.equals(resp.get("success"))) {
                return buildWritingTopicFallback(mode, taskName, "AI 出题服务暂不可用，已使用本地任务模板");
            }
            Object contentObj = resp.get("content");
            if (contentObj == null) {
                return buildWritingTopicFallback(mode, taskName, "AI 未返回题目内容，已使用本地任务模板");
            }
            String content = contentObj.toString()
                    .replace("```json", "").replace("```", "").trim();
            JSONObject parsed = JSON.parseObject(content);
            Map<String, Object> normalized = normalizeWritingTopic(parsed, mode, taskName);
            if (normalized != null) return normalized;
            return buildWritingTopicFallback(mode, taskName, "AI 返回内容不符合任务模式，已使用本地任务模板");
        } catch (Exception e) {
            log.error("AI 生成写作题目失败：{}", e.getMessage(), e);
            return buildWritingTopicFallback(mode, taskName, "AI 出题异常，已使用本地任务模板");
        }
    }

    /**
     * 模型只能补充题面，不能改变计划要求的任务模式。
     * 对句式升级等强约束模式做轻量校验，防止模型误生成整篇作文。
     */
    private Map<String, Object> normalizeWritingTopic(JSONObject parsed, String mode, String taskName) {
        if (parsed == null) return null;
        String title = parsed.getString("title");
        String detail = parsed.getString("detail");
        if (title == null || title.isBlank() || detail == null || detail.isBlank()) return null;
        String requirementsText = parsed.getJSONArray("requirements") == null
                ? "" : parsed.getJSONArray("requirements").toJSONString();
        String combined = (title + " " + detail + " " + requirementsText).toLowerCase(Locale.ROOT);
        if ("SENTENCE_UPGRADE".equals(mode)
                && (combined.contains("写一篇") || combined.contains("作文")
                || combined.contains("短文") || combined.contains("essay")
                || combined.contains("paragraph") || combined.contains("write a")
                || combined.contains("字数") || combined.contains("词数")
                || combined.contains("words"))) {
            return null;
        }
        List<String> requirements = new ArrayList<>();
        if (parsed.getJSONArray("requirements") != null) {
            requirements.addAll(parsed.getJSONArray("requirements").toJavaList(String.class));
        }
        if (requirements.isEmpty()) return null;
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("mode", mode);
        result.put("title", title);
        result.put("detail", detail);
        result.put("requirements", requirements);
        return result;
    }

    /** Deterministic fallback keeps every task usable when the optional LLM is unavailable. */
    private Map<String, Object> buildWritingTopicFallback(String mode, String taskName, String message) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("mode", mode);
        result.put("source", "LOCAL_TEMPLATE");
        result.put("message", message);
        switch (mode) {
            case "SENTENCE_UPGRADE" -> {
                result.put("title", taskName == null || taskName.isBlank() ? "句式升级训练" : taskName);
                result.put("detail", "请逐条改写以下 5 个英文句子，在保留原意的前提下提升表达。原句：\n"
                        + "1. The book is very useful for students.\n"
                        + "2. Because it was raining, we stayed at home.\n"
                        + "3. I think learning English is important.\n"
                        + "4. He finished his homework and he went to bed.\n"
                        + "5. This is a problem that many people care about.");
                result.put("requirements", List.of("每题写出一个升级后的完整句子", "至少使用 2 种从句、非谓语或连接词结构", "保留原句含义，注意语法和标点"));
            }
            case "MODEL_READING" -> {
                result.put("title", taskName == null || taskName.isBlank() ? "范文精读训练" : taskName);
                result.put("detail", "阅读给出的英语范文，完成结构拆解、好句摘录和问题分析，不需要另写作文。");
                result.put("requirements", List.of("标出开头、主体和结尾结构", "摘录 3 个值得学习的句式", "用中文说明文章的论证或组织方式"));
            }
            case "SMALL_ESSAY" -> {
                result.put("title", taskName == null || taskName.isBlank() ? "小作文训练" : taskName);
                result.put("detail", "请完成一篇 80-150 词的短文，按照题目给出的体裁和要点组织内容。");
                result.put("requirements", List.of("完成 80-150 词", "覆盖题目列出的全部要点", "注意段落结构、时态和标点"));
            }
            default -> {
                result.put("title", taskName == null || taskName.isBlank() ? "英语写作训练" : taskName);
                result.put("detail", "请完成一篇 150-250 词的英语议论文或说明文，明确观点并提供理由。");
                result.put("requirements", List.of("完成 150-250 词", "结构包含引言、主体和结尾", "使用具体理由或例子支撑观点"));
            }
        }
        return result;
    }

    private String resolveWritingMode(String taskName) {
        String name = taskName == null ? "" : taskName;
        if (name.contains("句式") || name.contains("升级")) return "SENTENCE_UPGRADE";
        if (name.contains("范文") || name.contains("精读")) return "MODEL_READING";
        if (name.contains("小作文") || name.contains("Task 1") || name.contains("图表")) return "SMALL_ESSAY";
        return "FULL_ESSAY";
    }

    private String modeInstructions(String mode) {
        return switch (mode) {
            case "SENTENCE_UPGRADE" -> "生成 5 个需要升级的英文句子，并在 detail 中列出原句；学生任务是改写句子，不是写作文。要求覆盖连接词、从句、非谓语、词汇替换等。";
            case "MODEL_READING" -> "生成一篇 120-180 词范文及 3 个精读问题；学生任务是阅读分析范文、摘录结构和句式，不是另写作文。";
            case "SMALL_ESSAY" -> "生成图表/书信/通知等 80-150 词小作文任务，明确体裁、要点和字数。";
            default -> "生成 150-250 词议论文或说明文大作文任务，明确立场、结构、论据和字数。";
        };
    }

}
