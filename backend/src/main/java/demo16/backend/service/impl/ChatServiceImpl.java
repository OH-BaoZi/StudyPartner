package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.agent.AgentMetricsService;
import demo16.backend.dto.*;
import demo16.backend.dto.RagCitationDTO;
import demo16.backend.entity.ChatHistory;
import demo16.backend.entity.ProfileUpdate;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.ChatHistoryMapper;
import demo16.backend.service.*;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.RAG.RAGService;
import demo16.backend.service.RAG.RetrievalResult;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.chat.ChatHistoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class ChatServiceImpl implements ChatService {

    @Autowired
    private AIService aIService;

    @Autowired
    private RAGService ragService;

    @Autowired
    private DiagnosisService diagnosisService;

    @Autowired
    private DiagnosisFlowService diagnosisFlowService;

    @Autowired
    private ChatHistoryMapper chatHistoryMapper;

    @Autowired
    private ChatHistoryService chatHistoryService;

    @Autowired
    private AgentOrchestrator agentOrchestrator;

    @Autowired
    private AgentMetricsService agentMetricsService;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private demo16.backend.common.ContentSafetyService contentSafetyService;

    @Autowired
    private demo16.backend.ai.context.PromptContextService promptContextService;

    @Autowired
    private PlanReflectionService planReflectionService;

    @Autowired
    private LearningMemoryService learningMemoryService;

    /**
     * 是否启用 Agent（Function Calling）路径处理对话。
     *
     * <p>关闭时回退到原有的「意图识别 + 固定分支」逻辑，保证可随时降级。
     */
    @Value("${agent.chat-enabled:true}")
    private boolean agentChatEnabled;

    /**
     * 仍由旧流程处理的意图（逗号分隔）。
     *
     * <p>{@code diagnose} 必须留在旧流程：引导式诊断是**有状态的多轮会话**
     * （由 DiagnosisFlowService 维护出题进度），交给无状态的 Agent 会导致流程中断。
     */
    @Value("${agent.chat-legacy-intents:}")
    private String agentLegacyIntents;

    @Autowired
    private demo16.backend.service.chat.OperationRequestService operationRequests;

    @Override
    public ChatResponseDTO handleMessage(ChatRequestDTO dto) {
        return coordinateTurn(dto, null, false);
    }

    @Override
    public ChatResponseDTO handleMessageStream(ChatRequestDTO dto, AgentOrchestrator.StreamListener listener, boolean writeConfirmed) {
        return coordinateTurn(dto, listener, writeConfirmed);
    }

    private ChatResponseDTO coordinateTurn(ChatRequestDTO dto, AgentOrchestrator.StreamListener listener, boolean writeConfirmed) {
        var claim = operationRequests.claimChat(dto);
        if (claim.replayed()) {
            ChatResponseDTO response = JSON.parseObject(claim.request().getResultJson(), ChatResponseDTO.class);
            response.setReplayed(true);
            if (listener != null) { listener.checkActive(); listener.onPhase("正在恢复已完成的回答…"); }
            return response;
        }
        try (var scope = demo16.backend.ai.client.AiCancellation.with(listener == null ? demo16.backend.ai.client.AiCancellation.currentCheck() : listener::checkActive)) {
            ChatResponseDTO response = listener == null ? handleMessageInternal(dto) : handleMessageStreamInternal(dto, listener, writeConfirmed);
            response.setRequestId(dto.getRequestId()); response.setReplayed(false);
            var checked = contentSafetyService.sanitizeOutput(response.getContent());
            if (!checked.isAllowed()) response.setContent(checked.getReply());
            operationRequests.completeChat(claim.request(), response);
            return response;
        } catch (RuntimeException e) {
            operationRequests.fail(claim.request());
            throw e;
        }
    }

    private ChatResponseDTO handleMessageInternal(ChatRequestDTO dto) {
        if (dto.getSessionId() == null || dto.getSessionId().isEmpty()) {
            dto.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        }

        // 普通聊天统一交给 Agent 自主判断，避免“先意图识别、再固定分支”截断工具链。
        // 诊断页仍通过 /api/chat/upload 或 DiagnosisController 的状态接口处理有状态诊断。
        String intent = "agent";


        ChatResponseDTO agentResponse = tryAgentPath(dto, null);
        if (agentResponse != null) {

            maybeCompactSession(dto.getStudentId(), dto.getSessionId());
            // 交互统计与学情重估由 handleByAgent 内部完成（那里持有 AgentContext 的出题/批改标记）
            return agentResponse;
        }

        // 用户是否明确要求直接给答案（跳过引导式，转自由问答）
        boolean directAnswer = requestsDirectAnswer(dto.getContent());

        ChatResponseDTO response;
        switch (intent) {
            case "diagnose":
                response = handleDiagnosisIntent(dto);
                break;
            case "quiz":
                response = handleQuizIntent(dto);
                break;
            case "question":
                response = directAnswer ? handleChatIntent(dto) : handleQuestionIntent(dto);
                break;
            case "tutor":
                response = directAnswer ? handleChatIntent(dto) : handleTutorIntent(dto);
                break;
            case "plan":
                response = handlePlanIntent(dto);
                break;
            case "feedback":
                response = handleFeedbackIntent(dto);
                break;
            default:
                response = directAnswer ? handleChatIntent(dto) : handleGuidedAnswer(dto);
        }


        maybeCompactSession(dto.getStudentId(), dto.getSessionId());

        // 旧分支无出题/批改上下文（context=null），只累计交互、不触发动机重估
        updateProfileAfterInteraction(dto.getStudentId(), dto.getSessionId(), null);

        return response;
    }

    private ChatResponseDTO handleDiagnosisIntent(ChatRequestDTO dto) {
        log.info("进入引导式诊断流程, studentId={}, sessionId={}",
                 dto.getStudentId(), dto.getSessionId());
        return diagnosisFlowService.processDiagnosisStep(dto);
    }

    private ChatResponseDTO handleQuizIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);

        StringBuilder prompt = new StringBuilder();
        prompt.append("学生想进行小测练习。");
        prompt.append("\n历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        prompt.append("\n请引导学生选择考试类型（CET4/CET6/IELTS/TOEFL）。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content", "好的，请问您想做哪种类型的题目？CET4、CET6、IELTS 还是 TOEFL？");

        return buildResponse(dto.getSessionId(), replyContent, null);
    }

    private ChatResponseDTO handleQuestionIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);
        RetrievalResult retrieval = ragService.retrieveWithTrace(dto.getContent(), null);

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名经验丰富的英语教师，擅长苏格拉底式教学法。学生提出了一个学习问题，请你不要直接给出答案，而是通过提问和引导，帮助学生自己推导出正确答案。\n\n");
        prompt.append("【脚手架式辅导原则】\n");
        prompt.append("1. 先确认学生当前的理解程度，问一个简单的问题切入\n");
        prompt.append("2. 逐步给提示，引导学生自己发现关键点，每次只给一个提示\n");
        prompt.append("3. 如果学生仍然困惑，给出更具体的类比或例子\n");
        prompt.append("4. 只有当学生明确表示理解后，才给出总结性解答\n");
        prompt.append("5. 全程使用鼓励性语言，保持耐心\n\n");
        prompt.append("学生问题：").append(dto.getContent()).append("\n\n");
        prompt.append("历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        appendKnowledgeBlock(prompt, retrieval);
        prompt.append("\n请以引导式提问的方式回复学生，不要直接给出答案。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content",
                "这是一个很好的问题！在回答之前，我想先问问你：对这个问题你目前的理解是什么？有没有什么思路？");

        return buildResponse(dto.getSessionId(), replyContent, null, toCitationItems(retrieval));
    }

    /**
     * 脚手架式辅导意图：学生遇到困难需要引导式教学，而非直接给答案。
     * 采用苏格拉底教学法：提问 → 引导 → 提示 → 类比 → 总结。
     */
    private ChatResponseDTO handleTutorIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);
        RetrievalResult retrieval = ragService.retrieveWithTrace(dto.getContent(), null);

        StringBuilder prompt = new StringBuilder();

        // 学情画像由 callChatAPI 统一注入（PromptContextService 唯一出口），此处不再手工拼接
        prompt.append("你是一名经验丰富的英语辅导教师，采用苏格拉底式教学法。学生遇到了学习困难，请你通过逐步引导帮助学生自己解决问题。\n\n");
        prompt.append("【苏格拉底教学法四步走】\n");
        prompt.append("第一步「确认理解」：先问学生目前对这个问题的理解程度，了解卡在哪里\n");
        prompt.append("第二步「拆解问题」：把复杂问题拆成小步骤，每次只引导一个步骤\n");
        prompt.append("第三步「提示引导」：给出类比、例子或排除法，让学生自己发现规律\n");
        prompt.append("第四步「验证总结」：学生答对后，用一句话总结原理，并鼓励学生\n\n");
        prompt.append("【核心原则】\n");
        prompt.append("- 永远不要直接给答案，哪怕学生说\"我不会\"\n");
        prompt.append("- 用\"你觉得呢？\"\"试试看？\"\"再想想？\"鼓励学生自己思考\n");
        prompt.append("- 如果学生连续3次尝试仍不对，给出最关键的提示，但依然不直接给答案\n");
        prompt.append("- 使用鼓励性语言：\"很好！\"\"接近了！\"\"思路是对的！\"\n\n");
        prompt.append("学生遇到的困难：").append(dto.getContent()).append("\n\n");
        prompt.append("历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        appendKnowledgeBlock(prompt, retrieval);
        prompt.append("\n请按照苏格拉底教学法，以引导式提问开始辅导学生。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content",
                "没关系，我们一起来分析。先告诉我，你对这道题目前的理解是什么？哪一步让你觉得困难？");

        return buildResponse(dto.getSessionId(), replyContent, null, toCitationItems(retrieval));
    }

    private ChatResponseDTO handlePlanIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);

        StringBuilder prompt = new StringBuilder();
        prompt.append("学生想制定学习计划。");
        prompt.append("\n历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        prompt.append("\n请根据学生的学情画像，制定个性化学习计划。");

        // 学情画像由 callChatAPI 统一注入（PromptContextService 唯一出口）

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content", "根据您的学情分析，我为您制定了以下学习计划...");

        return buildResponse(dto.getSessionId(), replyContent, null);
    }

    private ChatResponseDTO handleFeedbackIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);

        StringBuilder prompt = new StringBuilder();
        prompt.append("学生反馈学习情况。");
        prompt.append("\n学生反馈：").append(dto.getContent()).append("\n");
        prompt.append("\n历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        prompt.append("\n请对学生的反馈给予鼓励和指导。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content", "很好！继续保持，您的学习进度很棒！");

        return buildResponse(dto.getSessionId(), replyContent, null);
    }

    private ChatResponseDTO handleChatIntent(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);
        RetrievalResult retrieval = ragService.retrieveWithTrace(dto.getContent(), null);

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个友好的英语学习助手。");
        // 学情记忆由 callChatAPI 统一注入（PromptContextService 唯一出口），此处不再追加，避免双注入
        prompt.append("\n学生消息：").append(dto.getContent()).append("\n");
        prompt.append("\n历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        appendKnowledgeBlock(prompt, retrieval);
        prompt.append("\n请自然地回复学生。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content", "您好！有什么我可以帮助您的吗？");

        return buildResponse(dto.getSessionId(), replyContent, null, toCitationItems(retrieval));
    }

    // 引导式回复：chat 意图默认也引导式，不直接给答案
    private ChatResponseDTO handleGuidedAnswer(ChatRequestDTO dto) {
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);
        RetrievalResult retrieval = ragService.retrieveWithTrace(dto.getContent(), null);

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名经验丰富的英语教师，擅长苏格拉底式教学法。请你通过提问和引导帮助学生，不要直接给出答案。\n\n");
        prompt.append("【引导式回复原则】\n");
        prompt.append("1. 不要直接给出答案，通过提问引导学生自己思考\n");
        prompt.append("2. 先确认学生当前的理解程度\n");
        prompt.append("3. 每一步只给一个提示，逐步引导\n");
        prompt.append("4. 使用鼓励性语言，保持耐心\n\n");
        // 学情记忆由 callChatAPI 统一注入（PromptContextService 唯一出口），此处不再追加，避免双注入
        prompt.append("用户消息：").append(dto.getContent()).append("\n\n");
        prompt.append("历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        appendKnowledgeBlock(prompt, retrieval);
        prompt.append("\n请以引导式提问的方式回复用户，不要直接给出答案。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content",
                "好的，在回答之前，我想先了解一下你自己的想法。你目前对这个问题是怎么理解的？");

        return buildResponse(dto.getSessionId(), replyContent, null, toCitationItems(retrieval));
    }

    // 判断用户是否明确要求直接给答案（跳过引导式转自由问答）
    private boolean requestsDirectAnswer(String content) {
        if (content == null) return false;
        return content.contains("直接给答案") || content.contains("直接给结果")
                || content.contains("直接说答案") || content.contains("直接回答")
                || content.contains("直接告诉我") || content.contains("直接讲")
                || content.contains("直接解释") || content.contains("不要引导")
                || content.contains("不用引导") || content.contains("别再引导")
                || content.contains("别引导") || content.contains("别绕")
                || content.contains("别卖关子");
    }

    @Override
    public ChatResponseDTO handleFileDiagnosis(UploadDiagnoseDTO dto) {
        if (dto.getSessionId() == null || dto.getSessionId().isEmpty()) {
            dto.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        }

        log.info("开始处理文件诊断，学生ID: {}", dto.getStudentId());

        DiagnosisRequestDTO diagnosisDTO = new DiagnosisRequestDTO();
        diagnosisDTO.setStudentId(dto.getStudentId());
        diagnosisDTO.setFile(dto.getFile());
        diagnosisDTO.setDescription(dto.getDescription());

        StudentProfile profile = diagnosisService.diagnoseByFile(diagnosisDTO);

        String replyContent;
        ProfileUpdate profileUpdate = null;
        if (profile != null) {
            replyContent = String.format(
                    "诊断完成！您的英语水平分析如下：\n" +
                            "- 词汇：%d分\n- 语法：%d分\n- 阅读：%d分\n- 听力：%d分\n- 写作：%d分\n- 口语：%d分\n\n" +
                            "薄弱项：%s\n优势项：%s\n\n建议：%s",
                    profile.getVocabularyScore(), profile.getGrammarScore(), profile.getReadingScore(),
                    profile.getListeningScore(), profile.getWritingScore(), profile.getSpeakingScore(),
                    profile.getWeaknesses(), profile.getStrengths(),
                    "建议针对性加强薄弱项训练。"
            );

            profileUpdate = new ProfileUpdate(
                    true,
                    parseJsonList(profile.getWeaknesses()),
                    parseJsonList(profile.getStrengths())
            );
        } else {
            replyContent = "诊断失败，请检查上传内容是否有效。";
        }

        saveMessage(dto.getStudentId(), dto.getSessionId(), "user",
                "[上传文件]" + (dto.getDescription() != null ? dto.getDescription() : ""), "diagnose");
        saveMessage(dto.getStudentId(), dto.getSessionId(), "assistant", replyContent, "diagnose");

        return buildResponse(dto.getSessionId(), replyContent, profileUpdate);
    }

    @Override
    public ChatResponseDTO handleFileUpload(UploadDiagnoseDTO dto) {
        if (dto.getSessionId() == null || dto.getSessionId().isEmpty()) {
            dto.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        }

        log.info("聊天文件上传，学生ID: {}, 文件名: {}", dto.getStudentId(),
                dto.getFile() != null ? dto.getFile().getOriginalFilename() : "无");

        // 图片与诊断共用视觉客户端；读取失败时不生成无依据的回答或保存成功消息。
        String fileContent = "";
        if (dto.getFile() != null && !dto.getFile().isEmpty()) {
            fileContent = aIService.extractFileContent(dto.getFile());
            if (fileContent.isBlank()) {
                throw new IllegalArgumentException("未能读取上传文件内容，请检查文件或稍后重试");
            }
        }

        // 保存用户消息（含文件信息）
        String userMsg = "[上传文件 " + (dto.getFile() != null ? dto.getFile().getOriginalFilename() : "") + "]"
                + (dto.getDescription() != null && !dto.getDescription().isEmpty() ? " " + dto.getDescription() : "");
        saveMessage(dto.getStudentId(), dto.getSessionId(), "user", userMsg, "chat");

        // 获取上下文
        List<ChatHistory> context = getRecentContext(dto.getStudentId(), dto.getSessionId(), 10);
        RetrievalResult retrieval = ragService.retrieveWithTrace(
                dto.getDescription() != null ? dto.getDescription() : "", null);

        // 构建聊天 prompt（不做诊断，只做普通聊天）
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个友好的英语学习助手。");

        // 已验证并提取的可见文件内容。
        if (dto.getFile() != null && !dto.getFile().isEmpty()) {
            prompt.append("用户上传了文件（").append(dto.getFile().getOriginalFilename()).append("）");
            if (!fileContent.isBlank()) {
                prompt.append("，文件内容如下：\n").append(fileContent);
            }
            prompt.append("\n");
        }
        if (dto.getDescription() != null && !dto.getDescription().isEmpty()) {
            prompt.append("用户说：").append(dto.getDescription());
        }
        prompt.append("\n\n历史对话：\n");
        for (ChatHistory h : context) {
            prompt.append(h.getRole()).append(": ").append(h.getContent()).append("\n");
        }
        appendKnowledgeBlock(prompt, retrieval);
        prompt.append("\n请根据文件内容和用户的问题，自然地回复。");

        Map<String, Object> aiResponse = aIService.callChatAPI(prompt.toString());
        String replyContent = (String) aiResponse.getOrDefault("content",
                "已收到您的文件，请告诉我具体想了解什么内容？");

        saveMessage(dto.getStudentId(), dto.getSessionId(), "assistant", replyContent, "chat");

        return buildResponse(dto.getSessionId(), replyContent, null, toCitationItems(retrieval));
    }

    @Override
    public ChatResponseDTO handleQuizSubmit(QuizSubmitDTO dto) {
        if (dto.getSessionId() == null || dto.getSessionId().isEmpty()) {
            dto.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        }

        log.info("开始处理小测提交，学生ID: {}", dto.getStudentId());

        SubmitTestDTO submitDTO = new SubmitTestDTO();
        submitDTO.setStudentId(dto.getStudentId());
        submitDTO.setAnswers(dto.getAnswers());

        StudentProfile profile = diagnosisService.getExamResult(submitDTO);

        String replyContent;
        ProfileUpdate profileUpdate = null;
        if (profile != null) {
            replyContent = String.format(
                    "小测分析完成！您的表现如下：\n" +
                            "- 词汇：%d分\n- 语法：%d分\n- 阅读：%d分\n- 听力：%d分\n- 写作：%d分\n- 口语：%d分\n\n" +
                            "薄弱项：%s\n优势项：%s\n\n建议针对性加强训练。",
                    profile.getVocabularyScore(), profile.getGrammarScore(), profile.getReadingScore(),
                    profile.getListeningScore(), profile.getWritingScore(), profile.getSpeakingScore(),
                    profile.getWeaknesses(), profile.getStrengths()
            );

            profileUpdate = new ProfileUpdate(
                    true,
                    parseJsonList(profile.getWeaknesses()),
                    parseJsonList(profile.getStrengths())
            );
        } else {
            replyContent = "小测分析失败，请稍后重试。";
        }

        saveMessage(dto.getStudentId(), dto.getSessionId(), "user", "[提交小测]", "quiz");
        saveMessage(dto.getStudentId(), dto.getSessionId(), "assistant", replyContent, "quiz");

        return buildResponse(dto.getSessionId(), replyContent, profileUpdate);
    }

    @Override
    public List<ChatHistory> getHistory(String studentId, String sessionId) {
        if (studentId == null || studentId.isBlank() || sessionId == null || sessionId.isBlank()) {
            return Collections.emptyList();
        }
        return chatHistoryService.getByStudentAndSession(studentId, sessionId);
    }

    @Override
    public List<SessionSummaryDTO> getSessionList(String studentId) {
        if (studentId == null || studentId.isEmpty()) {
            return Collections.emptyList();
        }
        return chatHistoryService.getSessionList(studentId);
    }

    private List<ChatHistory> getRecentContext(String studentId, String sessionId, int limit) {
        if (studentId == null || studentId.isBlank() || sessionId == null || sessionId.isBlank()) {
            return Collections.emptyList();
        }
        if (limit <= 0) {
            return Collections.emptyList();
        }
        List<ChatHistory> history = chatHistoryService.getByStudentAndSession(studentId, sessionId);
        if (history == null || history.size() <= limit) {
            return history;
        }
        return history.subList(history.size() - limit, history.size());
    }

    @Override
    public void savePartialAssistant(String studentId, String sessionId, String content) {
        if (studentId == null || sessionId == null || sessionId.isBlank()
                || content == null || content.isBlank()) {
            return;
        }
        saveMessage(studentId, sessionId, "assistant", content, "agent");
    }

    /**
     * 用户消息幂等落库：前端自动重试/降级会带 retry=true 重发同一内容，
     * 此时若本会话最近已保存过相同用户消息（10 分钟内），跳过以免历史出现重复气泡；
     * 首次发送（无标记）或内容不同则正常保存。
     */
    private void saveUserMessageOnce(ChatRequestDTO dto, String intent) {
        if (Boolean.TRUE.equals(dto.getRetry())
                && isDuplicateRecentUserMessage(dto.getStudentId(), dto.getSessionId(), dto.getContent())) {
            log.info("重试请求命中去重，跳过用户消息落库：sessionId={}", dto.getSessionId());
            return;
        }
        saveMessage(dto.getStudentId(), dto.getSessionId(), "user", dto.getContent(), intent);
    }

    /** 会话最近一条【用户】消息与本次内容相同且在 10 分钟内 → 视为重试产生的重复
     *（不能只看最后一行：上次尝试的 assistant 回复可能已落库） */
    private boolean isDuplicateRecentUserMessage(String studentId, String sessionId, String content) {
        try {
            List<ChatHistory> history = chatHistoryService.getByStudentAndSession(studentId, sessionId);
            if (history == null || history.isEmpty()) {
                return false;
            }
            for (int i = history.size() - 1; i >= 0; i--) {
                ChatHistory h = history.get(i);
                if (!"user".equals(h.getRole())) {
                    continue;
                }
                return Objects.equals(h.getContent(), content)
                        && h.getCreatedAt() != null
                        && h.getCreatedAt().isAfter(LocalDateTime.now().minusMinutes(10));
            }
            return false;
        } catch (Exception e) {
            log.warn("用户消息去重检查失败，按非重复处理：{}", e.getMessage());
            return false;
        }
    }

    private void saveMessage(String studentId, String sessionId, String role, String content, String intent) {
        if ("assistant".equals(role)) {
            var check = contentSafetyService.sanitizeOutput(content);
            if (!check.isAllowed()) content = check.getReply();
        }
        chatHistoryService.save(studentId, sessionId, role, content, intent);
    }

    // ==================== 记忆闭环：交互后学情重估（防抖） ====================

    /** 触发一次学情重估所需的最小交互次数（距上次重估），避免每条消息都跑重估 LLM 调用 */
    @Value("${learning.reflection-min-interactions:2}")
    private int reflectionMinInteractions;

    /** 会话级交互状态：交互计数 + 是否有确认后的真实掌握度写入（内存态，重启清零） */
    private final Map<String, SessionReflectionState> sessionReflectionStates = new ConcurrentHashMap<>();

    private static class SessionReflectionState {
        volatile int interactionsSinceReflection;
        volatile boolean quizActivity;
    }

    /**
     * 每轮对话结束后调用：统计交互并按防抖规则触发学情重估。
     *
     * <p>触发条件：经用户确认的写工具产生实际掌握度变化，且距上次重估 ≥ {@code reflectionMinInteractions} 次交互。
     * 对话出题和参考批改本身不是学习证据，不触发画像写入。
     * 普通问答只累计交互数、不触发。重估为一次 LLM 调用，异步执行，不阻塞对话响应；
     * 失败只记日志。画像经 save 链路更新后缓存同步刷新。
     */
    private void updateProfileAfterInteraction(String studentId, String sessionId, AgentContext context) {
        if (studentId == null || studentId.isBlank() || sessionId == null || sessionId.isBlank()) {
            return;
        }
        SessionReflectionState state =
                sessionReflectionStates.computeIfAbsent(sessionId, k -> new SessionReflectionState());
        state.interactionsSinceReflection++;
        if (context != null && context.isWriteAuthorized() && !context.getMasteryDeltas().isEmpty()) {
            state.quizActivity = true;
        }
        if (!state.quizActivity) {
            log.debug("本会话无确认后的掌握度写入，不触发学情重估：sessionId={}", sessionId);
            return;
        }
        if (state.interactionsSinceReflection < Math.max(1, reflectionMinInteractions)) {
            log.info("学情重估防抖中：sessionId={} 距上次重估已 {} 次交互（需 {}）",
                    sessionId, state.interactionsSinceReflection, reflectionMinInteractions);
            return;
        }
        state.interactionsSinceReflection = 0;
        state.quizActivity = false;
        log.info("触发学情重估：studentId={} sessionId={}", studentId, sessionId);
        CompletableFuture.runAsync(() -> {
            try {
                boolean ok = planReflectionService.reestimateFromInteraction(studentId);
                log.info("学情重估结束：studentId={} result={}", studentId, ok);
            } catch (Exception e) {
                log.warn("学情重估执行失败 studentId={}: {}", studentId, e.getMessage());
            }
        });
    }

    private ChatResponseDTO buildResponse(String sessionId, String content, ProfileUpdate profileUpdate) {
        return buildResponse(sessionId, content, profileUpdate, null);
    }

    /** 带 RAG 引用来源的响应构建；citations 为空时与旧版行为一致 */
    private ChatResponseDTO buildResponse(String sessionId, String content, ProfileUpdate profileUpdate,
                                          List<ChatResponseDTO.CitationItem> citations) {
        ChatResponseDTO response = new ChatResponseDTO();
        response.setSessionId(sessionId);
        response.setContent(content);
        response.setProfileUpdate(profileUpdate);
        if (citations != null && !citations.isEmpty()) {
            response.setCitations(citations);
        }
        return response;
    }

    /**
     * 把检索结果以「[编号] 标题（来源）+ 摘录」格式写入 prompt，并要求模型引用时标注编号。
     * 与响应中的 citations 编号一一对应，前端据此把 [n] 渲染成可追溯的来源卡片。
     */
    private void appendKnowledgeBlock(StringBuilder prompt, RetrievalResult retrieval) {
        if (retrieval == null || retrieval.isEmpty() || retrieval.getCitations().isEmpty()) {
            return;
        }
        prompt.append("\n相关知识（编号在本次回答内唯一）：\n");
        int index = 1;
        for (RagCitationDTO c : retrieval.getCitations()) {
            prompt.append("[").append(index++).append("] 【")
                    .append(c.getTitle() == null || c.getTitle().isBlank() ? "未命名资料" : c.getTitle()).append("】");
            if (c.getSource() != null && !c.getSource().isBlank()) {
                prompt.append("（来源：").append(c.getSource()).append("）");
            }
            prompt.append("\n").append(c.getSnippet() == null ? "" : c.getSnippet()).append("\n");
        }
        prompt.append("引用以上资料时，请在对应句末标注 [编号]（如 [1]）；未列出的资料不得编造来源或编号。\n");
    }

    /** 旧路径引用转换：检索结果 → 对外引用条目（编号从 1 连续递增） */
    private List<ChatResponseDTO.CitationItem> toCitationItems(RetrievalResult retrieval) {
        List<ChatResponseDTO.CitationItem> items = new ArrayList<>();
        if (retrieval == null || retrieval.getCitations() == null) {
            return items;
        }
        for (RagCitationDTO c : retrieval.getCitations()) {
            items.add(new ChatResponseDTO.CitationItem(
                    items.size() + 1, c.getId(), c.getTitle(), c.getMaterialType(),
                    c.getTopic(), c.getDifficulty(), c.getSource(), c.getSourceUrl(), c.getSnippet()));
        }
        return items;
    }

    /**
     * 聚合一次 Agent 运行中所有 search_materials 调用命中的资料。
     * 保留工具层分配的全局编号；同一资料在不同调用中可以对应不同编号，不能去重后重排。
     */
    private List<ChatResponseDTO.CitationItem> aggregateCitations(AgentOrchestrator.AgentResult result) {
        List<ChatResponseDTO.CitationItem> items = new ArrayList<>();
        if (result == null || result.getInvocations() == null) {
            return items;
        }
        Set<Integer> seenIndexes = new HashSet<>();
        for (AgentContext.ToolInvocation inv : result.getInvocations()) {
            if (inv.getDetail() == null || inv.getDetail().get("citations") == null) {
                continue;
            }
            Object raw = inv.getDetail().get("citations");
            if (!(raw instanceof List)) {
                continue;
            }
            for (Object o : (List<?>) raw) {
                if (!(o instanceof Map)) {
                    continue;
                }
                Map<?, ?> m = (Map<?, ?>) o;
                Long id = toLong(m.get("id"));
                Integer index = toInteger(m.get("index"));
                if (index == null || index < 1 || !seenIndexes.add(index)) {
                    continue;
                }
                items.add(new ChatResponseDTO.CitationItem(
                        index,
                        id,
                        asString(m.get("title")),
                        asString(m.get("type")),
                        asString(m.get("topic")),
                        toInteger(m.get("difficulty")),
                        asString(m.get("source")),
                        asString(m.get("sourceUrl")),
                        asString(m.get("snippet"))));
            }
        }
        return items;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String && !((String) value).isBlank()) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return null;
    }

    /**
     * 尝试用 Agent（Function Calling）路径处理本次对话。
     *
     * @return 处理成功返回响应；不适用或失败返回 {@code null}，由调用方回退到旧流程
     */
    private ChatResponseDTO tryAgentPath(ChatRequestDTO dto, String intent) {
        if (!agentChatEnabled) {
            return null;
        }
        if (isLegacyIntent(intent)) {
            log.debug("意图 {} 由旧流程处理（有状态多轮流程），跳过 Agent", intent);
            return null;
        }
        try {
            return handleByAgent(dto);
        } catch (Exception e) {
            // 同一请求的异常交由恢复链处理；不能在已发生写入后另起旧流程。
            throw e;
        }
    }

    /** 判断该意图是否必须留在旧流程（有状态的多轮流程） */
    private boolean isLegacyIntent(String intent) {
        if (intent == null || agentLegacyIntents == null || agentLegacyIntents.isBlank()) {
            return false;
        }
        for (String legacy : agentLegacyIntents.split(",")) {
            if (intent.equalsIgnoreCase(legacy.trim())) {
                return true;
            }
        }
        return false;
    }

    private ChatResponseDTO handleMessageStreamInternal(ChatRequestDTO dto, AgentOrchestrator.StreamListener listener,
                                               boolean writeConfirmed) {
        if (dto.getSessionId() == null || dto.getSessionId().isBlank()) {
            dto.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        }
        String intent = "agent";

        AgentContext context = new AgentContext(dto.getStudentId(), dto.getSessionId());
        context.setRequestId(dto.getRequestId());
        // 写确认标志由 Controller 在请求线程解析后传入；异步线程没有请求上下文，不能再读 Header
        context.setWriteAuthorized(writeConfirmed);
        enrichAgentContext(context);
        long startedAt = System.nanoTime();
        AgentOrchestrator.AgentResult result;
        try (var metrics = demo16.backend.ai.client.AiCancellation.observe(context::recordModelCall)) {
            result = agentOrchestrator.runStreaming(dto.getContent(), context,
                    historyWithoutCurrent(dto.getStudentId(), dto.getSessionId(), dto.getContent()), listener);
        }
        agentMetricsService.recordRun(result, elapsedMillis(startedAt));
        ChatResponseDTO response = new ChatResponseDTO();
        response.setSessionId(dto.getSessionId());
        response.setAgentUsed(true);
        response.setTimings(context.timings());
        response.setAgentTrace(toTrace(result));
        response.setCitations(aggregateCitations(result));
        response.setMemoryInjected(hasStudentMemory(dto.getStudentId()));
        response.setContextSummary(promptContextService.buildContextSummary(dto.getStudentId()));
        if (!context.getMasteryDeltas().isEmpty()) {
            response.setMasteryDelta(context.getMasteryDeltas());
        }
        if (!result.isSuccess()) throw new IllegalStateException("模型暂时不可用，请重试");
        response.setContent(result.getContent());
        updateProfileAfterInteraction(dto.getStudentId(), dto.getSessionId(), context);
        return response;
    }
    /** 调用 AgentOrchestrator 并组装响应 */
    private ChatResponseDTO handleByAgent(ChatRequestDTO dto) {
        AgentContext context = new AgentContext(dto.getStudentId(), dto.getSessionId());
        context.setRequestId(dto.getRequestId());
        context.setWriteAuthorized(currentUser.agentWriteConfirmed());
        enrichAgentContext(context);
        long startedAt = System.nanoTime();
        AgentOrchestrator.AgentResult result;
        try (var metrics = demo16.backend.ai.client.AiCancellation.observe(context::recordModelCall)) {
            result = agentOrchestrator.run(dto.getContent(), context,
                    historyWithoutCurrent(dto.getStudentId(), dto.getSessionId(), dto.getContent()));
        }
        agentMetricsService.recordRun(result, elapsedMillis(startedAt));

        ChatResponseDTO response = new ChatResponseDTO();
        response.setSessionId(dto.getSessionId());
        response.setAgentUsed(true);
        response.setTimings(context.timings());
        response.setAgentTrace(toTrace(result));
        response.setCitations(aggregateCitations(result));
        response.setMemoryInjected(hasStudentMemory(dto.getStudentId()));
        response.setContextSummary(promptContextService.buildContextSummary(dto.getStudentId()));
        if (!context.getMasteryDeltas().isEmpty()) {
            response.setMasteryDelta(context.getMasteryDeltas());
        }

        if (result.isSuccess() && result.getContent() != null) {
            response.setContent(result.getContent());
        } else {
            // Agent 未能产出答复时给出友好兜底，而不是抛异常
            throw new IllegalStateException("模型暂时不可用，请重试");
        }
        updateProfileAfterInteraction(dto.getStudentId(), dto.getSessionId(), context);
        return response;
    }

    /**
     * 为所有 Agent 对话统一准备学情记忆，避免只有某几个工具调用时才拥有画像信息。
     * 摘要由服务端从画像和掌握度表生成（PromptContextService 唯一出口），
     * 模型不能通过参数伪造或越权替换。
     */
    private void enrichAgentContext(AgentContext context) {
        if (context == null || context.getStudentId() == null || context.getStudentId().isBlank()) {
            return;
        }
        try {
            context.setLearningMemory(promptContextService.buildSummary(context.getStudentId()));
        } catch (Exception e) {
            log.warn("构建 Agent 学情记忆失败，继续使用工具查询：{}", e.getMessage());
        }
    }

    private List<Map<String, Object>> historyWithoutCurrent(String studentId, String sessionId,
                                                            String currentContent) {
        List<Map<String, Object>> history = buildAgentHistory(studentId, sessionId);
        if (!history.isEmpty()) {
            Map<String, Object> last = history.get(history.size() - 1);
            if ("user".equals(last.get("role")) && Objects.equals(currentContent, last.get("content"))) {
                history.remove(history.size() - 1);
            }
        }
        return history;
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000L;
    }
    /** 把历史对话转成 Agent 需要的消息格式（只取最近若干轮，控制 token） */
    private List<Map<String, Object>> buildAgentHistory(String studentId, String sessionId) {
        List<Map<String, Object>> history = new ArrayList<>();
        try {
            String summary = learningMemoryService.buildSessionPromptMemory(studentId, sessionId, 2);
            if (!summary.isBlank()) {
                Map<String, Object> summaryMessage = new LinkedHashMap<>();
                summaryMessage.put("role", "system");
                summaryMessage.put("content", summary);
                history.add(summaryMessage);
            }
            List<ChatHistory> recent = getRecentContext(studentId, sessionId, 6);
            for (ChatHistory h : recent) {
                if (h == null || h.getContent() == null) {
                    continue;
                }
                String role = "assistant".equals(h.getRole()) ? "assistant" : "user";
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("role", role);
                m.put("content", h.getContent());
                history.add(m);
            }
        } catch (Exception e) {
            log.warn("构建 Agent 历史对话失败，按无历史处理：{}", e.getMessage());
        }
        return history;
    }

    /** Summarize messages outside the short-term window and persist the summary. */
    private void maybeCompactSession(String studentId, String sessionId) {
        try {
            List<ChatHistory> all = chatHistoryService.getByStudentAndSession(studentId, sessionId);
            if (all == null || all.size() < 8 || all.size() % 4 != 0) return;
            int cutoff = Math.max(0, all.size() - 6);
            StringBuilder transcript = new StringBuilder();
            for (int i = 0; i < cutoff; i++) {
                ChatHistory item = all.get(i);
                if (item == null || item.getContent() == null || item.getContent().isBlank()) continue;
                String content = item.getContent().replaceAll("\\s+", " " ).trim();
                if (content.length() > 500) content = content.substring(0, 500);
                transcript.append("assistant".equals(item.getRole()) ? "助手" : "学生")
                        .append(": ").append(content).append("\n");
            }
            if (transcript.isEmpty()) return;
            String prompt = "将下面较早的学习对话压缩为不超过120个汉字的中文摘要。仅保留用户目标、已确认的学习情况、已解决/未解决问题和后续约定；区分事实与推测，不要新增信息。只输出摘要。\n\n"
                    + transcript;
            Map<String, Object> result = aIService.callChatAPI(studentId, "session_memory_summary", prompt);
            String summary = Boolean.TRUE.equals(result.get("success"))
                    ? Objects.toString(result.get("content"), "").trim() : "";
            if (summary.isBlank()) {
                summary = transcript.length() > 1200 ? transcript.substring(0, 1200) : transcript.toString();
            }
            if (summary.length() > 1000) summary = summary.substring(0, 1000);
            learningMemoryService.recordSessionSummary(studentId, sessionId, summary, cutoff);
        } catch (Exception e) {
            log.warn("会话摘要压缩失败：{}", e.getMessage());
        }
    }

    /** 工具调用轨迹转为对外结构，并附带面向用户的可读描述与过程详情 */
    private List<ChatResponseDTO.ToolTraceItem> toTrace(AgentOrchestrator.AgentResult result) {
        List<ChatResponseDTO.ToolTraceItem> items = new ArrayList<>();
        if (result == null || result.getInvocations() == null) {
            return items;
        }
        for (AgentContext.ToolInvocation inv : result.getInvocations()) {
            ChatResponseDTO.ToolTraceItem item = new ChatResponseDTO.ToolTraceItem(
                    inv.getTool(), inv.getCostMs(), inv.isSuccess(), toolLabel(inv.getTool()), inv.getDetail());
            items.add(item);
        }
        return items;
    }

    /**
     * 工具名 → 用户可读描述。
     * 前端据此展示「AI 正在查你的学情…」，让 Agent 的决策过程可见。
     */
    private String toolLabel(String tool) {
        if (tool == null) {
            return "处理中";
        }
        switch (tool) {
            case "get_student_profile":
                return "查询你的学情画像";
            case "get_knowledge_mastery":
                return "查询知识点掌握度";
            case "search_materials":
                return "检索学习资料";
            case "get_today_tasks":
                return "查询今日学习任务";
            case "generate_questions":
                return "生成练习题";
            case "evaluate_answer":
                return "批改作答";
            case "generate_learning_plan":
                return "生成学习计划";
            case "get_wrong_questions":
                return "查询你的错题本";
            case "tutor_guide":
                return "生成引导式讲解";
            case "get_current_time":
                return "获取当前时间";
            default:
                return "调用能力：" + tool;
        }
    }

    /** 是否成功构建了学生记忆（用于前端提示「我记得你」） */
    private boolean hasStudentMemory(String studentId) {
        try {
            return !buildStudentMemory(studentId).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private ChatResponseDTO buildResponseWithFlow(String sessionId, String content, DiagnosisFlowDTO diagnosisFlow) {
        ChatResponseDTO response = new ChatResponseDTO();
        response.setSessionId(sessionId);
        response.setContent(content);
        response.setDiagnosisFlow(diagnosisFlow);
        return response;
    }

    private List<String> parseJsonList(String json) {
        if (json == null || json.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return JSON.parseArray(json, String.class);
        } catch (Exception e) {
            log.warn("解析JSON列表失败: {}", json);
            return Collections.emptyList();
        }
    }

    /**
     * 构建学生长期记忆块（PromptContextService 唯一出口），用于判断是否成功注入学情。
     *
     * @param studentId 学生ID（由服务端会话提供，不接受客户端传入）
     */
    private String buildStudentMemory(String studentId) {
        return promptContextService.buildSummary(studentId);
    }
}
