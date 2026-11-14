package demo16.backend.service.AI;

import demo16.backend.ai.client.AiModelClient;
import demo16.backend.ai.context.PromptContextService;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.time.Duration;

/** 面向业务 AI 用例的统一门面：负责上下文注入和模型调用，不负责 HTTP 细节。 */
@Service
public class BusinessAiService {
    private final AiModelClient aiModelClient;
    private final PromptContextService promptContextService;

    public BusinessAiService(AiModelClient aiModelClient,
                             PromptContextService promptContextService) {
        this.aiModelClient = aiModelClient;
        this.promptContextService = promptContextService;
    }

    public Map<String, Object> chat(String studentId, String taskType,
                                    String systemPrompt, String userPrompt) {
        return chat(studentId, taskType, systemPrompt, userPrompt, null);
    }

    public Map<String, Object> chat(String studentId, String taskType,
                                    String systemPrompt, String userPrompt, Duration timeout) {
        String context = studentId == null ? "" : promptContextService.buildSummary(studentId);
        String system = systemPrompt == null || systemPrompt.isBlank()
                ? "你是一名专业的英语学习助手。"
                : systemPrompt;
        if (!context.isBlank()) {
            system += "\n\n" + context + "\n当前 AI 任务类型：" + taskType;
        }
        AiModelClient.AiModelResponse response = timeout == null
                ? aiModelClient.chatText(system, userPrompt)
                : aiModelClient.chat(List.of(Map.of("role", "system", "content", system),
                    Map.of("role", "user", "content", userPrompt)), null, null, timeout);
        Map<String, Object> result = new HashMap<>();
        result.put("success", response.success());
        result.put("content", response.success() ? response.content() : "抱歉，AI服务暂时不可用，请稍后重试。");
        if (!response.success()) result.put("error", response.error());
        return result;
    }

    public Map<String, Object> chat(String studentId, String taskType, String userPrompt) {
        return chat(studentId, taskType, "你是一名专业的英语学习助手。", userPrompt);
    }
}
