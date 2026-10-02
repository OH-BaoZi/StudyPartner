package demo16.backend.agent;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.client.AiModelClient;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 带工具（Function Calling）的 LLM 客户端。
 *
 * <p>与 {@code AIService.callChatAPI} 的区别：本类返回**未加工的完整 assistant message**，
 * 包含 {@code tool_calls}，供 {@link AgentOrchestrator} 驱动多轮工具调用循环。
 *
 * <p>使用 DeepSeek 的 OpenAI 兼容端点 {@code POST /v1/chat/completions}。
 * 参考：<a href="https://api-docs.deepseek.com/zh-cn/guides/tool_calls">DeepSeek Tool Calls</a>
 */
@Slf4j
@Component
public class AgentLlmClient {

    private final AiModelClient aiModelClient;

    @Value("${ai.deepseek.model:deepseek-v4-flash}")
    private String model;

    /** 单次调用超时（秒）。工具循环会有多轮，单轮不宜过长。包级可见，便于单元测试注入。 */
    @Value("${ai.deepseek.tool-timeout-seconds:60}")
    long toolTimeoutSeconds;

    /** 是否启用思考模式。首版关闭：思维链块会让工具循环处理复杂化。 */
    @Value("${ai.deepseek.thinking-enabled:true}")
    private boolean thinkingEnabled;

    public AgentLlmClient(AiModelClient aiModelClient) {
        this.aiModelClient = aiModelClient;
    }

    /**
     * 发起一次带工具定义的对话请求。
     *
     * @param messages   消息列表（多轮循环时需包含历史的 assistant/tool 消息）
     * @param tools      OpenAI 格式的工具定义；为 null 或空时不传 tools 字段
     * @param toolChoice null 表示使用 "auto"；可传 "none"/"required"/函数名
     * @return 结构化结果，见 {@link LlmResult}
     */
    public LlmResult chat(List<Map<String, Object>> messages,
                          List<Map<String, Object>> tools,
                          String toolChoice) {
        AiModelClient.AiModelResponse response = aiModelClient.chat(messages, tools, toolChoice);
        return adapt(response);
    }
    /** 流式生成最终文本答案；工具决策仍由 AgentOrchestrator 的 ReAct 循环负责。 */
    public LlmResult chatStreaming(List<Map<String, Object>> messages, Consumer<String> tokenConsumer) {
        AiModelClient.AiModelResponse response = aiModelClient.chatStreaming(messages, tokenConsumer);
        return adapt(response);
    }

    private LlmResult adapt(AiModelClient.AiModelResponse response) {
        List<LlmResult.ToolCall> toolCalls = response.toolCalls().stream()
                .map(call -> new LlmResult.ToolCall(call.id(), call.name(), call.arguments()))
                .toList();
        return new LlmResult(response.success(), response.finishReason(), response.content(),
                response.assistantMessage(), toolCalls, response.wantsToolCalls(), response.error());
    }
    private void consumeStreamChunk(String chunk, StringBuilder buffer,
                                    StringBuilder content, Consumer<String> tokenConsumer) {
        if (chunk == null || chunk.isEmpty()) return;
        buffer.append(chunk);
        String[] lines = buffer.toString().split("\\r?\\n");
        boolean completeLine = buffer.toString().endsWith("\\n");
        int limit = completeLine ? lines.length : lines.length - 1;
        for (int index = 0; index < limit; index++) {
            String line = lines[index].trim();
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if ("[DONE]".equals(data) || data.isEmpty()) continue;
            try {
                JSONObject json = JSON.parseObject(data);
                JSONObject choice = json.getJSONArray("choices") == null
                        || json.getJSONArray("choices").isEmpty()
                        ? null : json.getJSONArray("choices").getJSONObject(0);
                JSONObject delta = choice == null ? null : choice.getJSONObject("delta");
                String token = delta == null ? null : delta.getString("content");
                if (token != null && !token.isEmpty()) {
                    content.append(token);
                    if (tokenConsumer != null) tokenConsumer.accept(token);
                }
            } catch (Exception parseError) {
                log.debug("忽略无法解析的流式片段：{}", data);
            }
        }
        if (completeLine) {
            buffer.setLength(0);
        } else if (limit > 0) {
            buffer.setLength(lines[lines.length - 1].length());
            String tail = lines[lines.length - 1];
            buffer.setLength(0);
            buffer.append(tail);
        }
    }
    /** 解析 OpenAI 兼容响应：choices[0].message 与 finish_reason */
    @SuppressWarnings("unchecked")
    LlmResult parseResponse(String raw) {
        if (raw == null || raw.isBlank()) {
            return LlmResult.failure("AI 返回为空");
        }

        JSONObject json;
        try {
            json = JSON.parseObject(raw);
        } catch (Exception e) {
            log.error("解析 LLM 响应失败，原始内容前 300 字符：{}", raw.substring(0, Math.min(300, raw.length())));
            return LlmResult.failure("AI 响应格式无法解析");
        }

        // 某些错误以 {"error": {...}} 返回
        if (json.containsKey("error")) {
            JSONObject err = json.getJSONObject("error");
            String msg = err == null ? "未知错误" : err.getString("message");
            return LlmResult.failure("AI 返回错误：" + msg);
        }

        List<JSONObject> choices = new ArrayList<>();
        if (json.getJSONArray("choices") != null) {
            for (Object o : json.getJSONArray("choices")) {
                if (o instanceof JSONObject) {
                    choices.add((JSONObject) o);
                } else {
                    choices.add(JSON.parseObject(JSON.toJSONString(o)));
                }
            }
        }

        if (choices.isEmpty()) {
            return LlmResult.failure("AI 返回内容为空");
        }

        JSONObject choice = choices.get(0);
        String finishReason = choice.getString("finish_reason");

        JSONObject messageJson = choice.getJSONObject("message");
        if (messageJson == null) {
            return LlmResult.failure("AI 返回缺少 message 字段");
        }

        // 转成 Map，便于后续原样回传给 API（fastjson2 的 JSONObject 即 Map）
        Map<String, Object> assistantMessage = new HashMap<>(messageJson);

        String content = messageJson.getString("content");

        List<LlmResult.ToolCall> toolCalls = new ArrayList<>();
        Object rawToolCalls = messageJson.get("tool_calls");
        if (rawToolCalls != null) {
            for (Object o : JSON.parseArray(JSON.toJSONString(rawToolCalls))) {
                JSONObject tc = JSON.parseObject(JSON.toJSONString(o));
                JSONObject fn = tc.getJSONObject("function");
                toolCalls.add(new LlmResult.ToolCall(
                        tc.getString("id"),
                        fn == null ? null : fn.getString("name"),
                        fn == null ? null : fn.getString("arguments")
                ));
            }
        }

        boolean wantsTools = "tool_calls".equals(finishReason) && !toolCalls.isEmpty();

        return new LlmResult(true, finishReason, content, assistantMessage, toolCalls, wantsTools, null);
    }

    /** 构造一条 user 消息 */
    public static Map<String, Object> userMessage(String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", "user");
        m.put("content", content);
        return m;
    }

    /** 构造一条 system 消息 */
    public static Map<String, Object> systemMessage(String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", "system");
        m.put("content", content);
        return m;
    }

    /** 构造工具执行结果消息。toolCallId 必须与请求中的 id 一致。 */
    public static Map<String, Object> toolResultMessage(String toolCallId, String content) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", "tool");
        m.put("tool_call_id", toolCallId);
        m.put("content", content);
        return m;
    }

    /** LLM 单次调用结果 */
    public static class LlmResult {
        private final boolean success;
        private final String finishReason;
        private final String content;
        private final Map<String, Object> assistantMessage;
        private final List<ToolCall> toolCalls;
        private final boolean wantsToolCalls;
        private final String error;

        public LlmResult(boolean success, String finishReason, String content,
                         Map<String, Object> assistantMessage, List<ToolCall> toolCalls,
                         boolean wantsToolCalls, String error) {
            this.success = success;
            this.finishReason = finishReason;
            this.content = content;
            this.assistantMessage = assistantMessage;
            this.toolCalls = toolCalls == null ? new ArrayList<>() : toolCalls;
            this.wantsToolCalls = wantsToolCalls;
            this.error = error;
        }

        public static LlmResult failure(String error) {
            return new LlmResult(false, null, null, null, new ArrayList<>(), false, error);
        }

        public boolean isSuccess() { return success; }
        public String getFinishReason() { return finishReason; }
        public String getContent() { return content; }
        public Map<String, Object> getAssistantMessage() { return assistantMessage; }
        public List<ToolCall> getToolCalls() { return toolCalls; }
        public boolean isWantsToolCalls() { return wantsToolCalls; }
        public String getError() { return error; }

        /** 模型请求调用的一次函数 */
        public static class ToolCall {
            private final String id;
            private final String name;
            private final String arguments;

            public ToolCall(String id, String name, String arguments) {
                this.id = id;
                this.name = name;
                this.arguments = arguments;
            }

            public String getId() { return id; }
            public String getName() { return name; }
            public String getArguments() { return arguments; }
        }
    }
}
