package demo16.backend.ai.client;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.time.Duration;

/** 统一的模型访问抽象。业务层不直接依赖 WebClient 或具体模型厂商。 */
public interface AiModelClient {

    AiModelResponse chat(List<Map<String, Object>> messages,
                         List<Map<String, Object>> tools,
                         String toolChoice);

    AiModelResponse chatStreaming(List<Map<String, Object>> messages,
                                  Consumer<String> tokenConsumer);

    /** 业务专用等待上限；不改变普通聊天和 Agent 的默认超时。 */
    default AiModelResponse chat(List<Map<String, Object>> messages,
                                 List<Map<String, Object>> tools,
                                 String toolChoice,
                                 Duration timeout) {
        return chat(messages, tools, toolChoice);
    }

    default AiModelResponse chat(List<Map<String, Object>> messages,
                                 List<Map<String, Object>> tools,
                                 String toolChoice,
                                 double temperature,
                                 boolean jsonMode) {
        return chat(messages, tools, toolChoice);
    }

    /** Per-request thinking override for structured business calls. */
    default AiModelResponse chat(List<Map<String, Object>> messages,
                                 List<Map<String, Object>> tools,
                                 String toolChoice,
                                 double temperature,
                                 boolean jsonMode,
                                 boolean thinkingEnabled) {
        return chat(messages, tools, toolChoice, temperature, jsonMode);
    }

    default AiModelResponse chat(List<Map<String, Object>> messages,
                                 List<Map<String, Object>> tools,
                                 String toolChoice,
                                 Duration timeout,
                                 double temperature,
                                 boolean jsonMode,
                                 boolean thinkingEnabled) {
        return timeout == null
                ? chat(messages, tools, toolChoice, temperature, jsonMode, thinkingEnabled)
                : chat(messages, tools, toolChoice, timeout);
    }

    default AiModelResponse chatText(String systemPrompt, String userPrompt) {
        return chat(List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        ), null, null);
    }

    record AiToolCall(String id, String name, String arguments) {}

    record AiModelResponse(boolean success,
                           String finishReason,
                           String content,
                           Map<String, Object> assistantMessage,
                           List<AiToolCall> toolCalls,
                           boolean wantsToolCalls,
                           String error) {
        public static AiModelResponse failure(String error) {
            return new AiModelResponse(false, null, null, Map.of(), List.of(), false, error);
        }
    }
}
