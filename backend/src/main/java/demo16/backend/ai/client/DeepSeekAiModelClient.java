package demo16.backend.ai.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.StreamCancelledException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.concurrent.*;

@Slf4j
@Component
public class DeepSeekAiModelClient implements AiModelClient {

    private final WebClient webClient;

    @Value("${ai.deepseek.model:deepseek-flash}")
    private String model;

    @Value("${ai.deepseek.tool-timeout-seconds:60}")
    private long timeoutSeconds;

    @Value("${ai.deepseek.thinking-enabled:true}")
    private boolean thinkingEnabled;

    public DeepSeekAiModelClient(@Qualifier("aiWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public AiModelResponse chat(List<Map<String, Object>> messages,
                                List<Map<String, Object>> tools,
                                String toolChoice) {
        return chat(messages, tools, toolChoice, Duration.ofSeconds(timeoutSeconds));
    }

    @Override
    public AiModelResponse chat(List<Map<String, Object>> messages,
                                List<Map<String, Object>> tools,
                                String toolChoice,
                                Duration timeout) {
        if (timeout == null || timeout.isNegative() || timeout.isZero())
            throw new IllegalArgumentException("模型等待时间必须为正数");
        Map<String, Object> body = baseBody(messages);
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools);
            body.put("tool_choice", toolChoice == null ? "auto" : toolChoice);
        }
        try {
            String raw = webClient.post().uri("/v1/chat/completions")
                    .bodyValue(body).retrieve().bodyToMono(String.class)
                    .timeout(timeout).transform(this::awaitCancelable).block();
            return parseResponse(raw);
        } catch (StreamCancelledException e) {
            throw e;
        } catch (Exception e) {
            log.error("统一模型客户端调用失败：{}", e.getMessage(), e);
            return AiModelResponse.failure("AI 服务暂时不可用：" + e.getMessage());
        }
    }

    @Override
    public AiModelResponse chat(List<Map<String, Object>> messages,
                                List<Map<String, Object>> tools,
                                String toolChoice,
                                double temperature,
                                boolean jsonMode) {
        return chat(messages, tools, toolChoice, temperature, jsonMode, thinkingEnabled);
    }

    @Override
    public AiModelResponse chat(List<Map<String, Object>> messages,
                                List<Map<String, Object>> tools,
                                String toolChoice,
                                double temperature,
                                boolean jsonMode,
                                boolean requestThinkingEnabled) {
        return chat(messages, tools, toolChoice, Duration.ofSeconds(timeoutSeconds),
                temperature, jsonMode, requestThinkingEnabled);
    }

    @Override
    public AiModelResponse chat(List<Map<String, Object>> messages,
                                List<Map<String, Object>> tools,
                                String toolChoice,
                                Duration timeout,
                                double temperature,
                                boolean jsonMode,
                                boolean requestThinkingEnabled) {
        if (timeout == null || timeout.isNegative() || timeout.isZero())
            throw new IllegalArgumentException("模型等待时间必须为正数");
        Map<String, Object> body = baseBody(messages);
        body.put("temperature", temperature);
        body.put("thinking", Map.of("type", requestThinkingEnabled ? "enabled" : "disabled"));
        if (jsonMode) body.put("response_format", Map.of("type", "json_object"));
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools);
            body.put("tool_choice", toolChoice == null ? "auto" : toolChoice);
        }
        try {
            String raw = webClient.post().uri("/v1/chat/completions")
                    .bodyValue(body).retrieve().bodyToMono(String.class)
                    .timeout(timeout).transform(this::awaitCancelable).block();
            return parseResponse(raw);
        } catch (StreamCancelledException e) {
            throw e;
        } catch (Exception e) {
            log.error("统一模型客户端结构化调用失败：{}", e.getMessage(), e);
            return AiModelResponse.failure("AI 服务暂时不可用：" + e.getMessage());
        }
    }
    @Override
    public AiModelResponse chatStreaming(List<Map<String, Object>> messages,
                                         Consumer<String> tokenConsumer) {
        Map<String, Object> body = baseBody(messages);
        body.put("stream", true);
        StringBuilder content = new StringBuilder();
        StringBuilder buffer = new StringBuilder();
        try {
            webClient.post().uri("/v1/chat/completions").bodyValue(body)
                    .retrieve().bodyToFlux(String.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .doOnNext(chunk -> consumeChunk(chunk, buffer, content, tokenConsumer))
                    .blockLast();
            // 冲刷缓冲区中残留的最后一个事件（无换行结尾时不会被行解析处理）
            String residual = buffer.toString().trim();
            buffer.setLength(0);
            extractToken(residual, content, tokenConsumer);
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("role", "assistant");
            message.put("content", content.toString());
            return new AiModelResponse(true, "stop", content.toString(), message,
                    List.of(), false, null);
        } catch (StreamCancelledException e) {
            // doOnNext 中抛出取消异常时，Reactor 已 cancel 上游订阅并释放连接；
            // 这里必须透传，让上层知道是"用户停止"而不是"上游故障"
            log.info("流式生成被取消，已接收 {} 字符", content.length());
            throw e;
        } catch (Exception e) {
            log.error("统一模型客户端流式调用失败：{}", e.getMessage(), e);
            return AiModelResponse.failure("AI 服务暂时不可用：" + e.getMessage());
        }
    }

    private reactor.core.publisher.Mono<String> awaitCancelable(reactor.core.publisher.Mono<String> mono) {
        AiCancellation.check();
        CompletableFuture<String> pending = mono.toFuture();
        long started = System.nanoTime();
        try {
            while (true) {
                AiCancellation.check();
                try { return reactor.core.publisher.Mono.justOrEmpty(pending.get(100, TimeUnit.MILLISECONDS)); }
                catch (TimeoutException waiting) { /* Continue checking request cancellation. */ }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StreamCancelledException();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } finally {
            if (!pending.isDone()) pending.cancel(true);
            AiCancellation.record((System.nanoTime() - started) / 1_000_000);
        }
    }

    private Map<String, Object> baseBody(List<Map<String, Object>> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.7);
        body.put("thinking", Map.of("type", thinkingEnabled ? "enabled" : "disabled"));
        return body;
    }

    private void consumeChunk(String chunk, StringBuilder buffer, StringBuilder content,
                              Consumer<String> tokenConsumer) {
        if (chunk == null || chunk.isEmpty()) return;
        buffer.append(chunk);
        String text = buffer.toString();

        if (text.contains("data:")) {
            // 原始字节流模式：chunk 是任意切分的 SSE 文本，按行解析，末行可能是半行
            String[] lines = text.split("\r?\n", -1);
            int limit = text.endsWith("\n") ? lines.length : lines.length - 1;
            for (int i = 0; i < limit; i++) {
                extractToken(lines[i], content, tokenConsumer);
            }
            buffer.setLength(0);
            if (limit < lines.length) {
                buffer.append(lines[lines.length - 1]);
            }
        } else {
            // Spring bodyToFlux 对 text/event-stream 自动解码：每个 chunk 就是一条事件的数据
            // （无 data: 前缀）。直接解析；失败说明 JSON 未收完整，继续缓冲。
            try {
                JSONObject json = JSON.parseObject(text);
                buffer.setLength(0);
                extractDelta(json, content, tokenConsumer);
            } catch (com.alibaba.fastjson2.JSONException ignored) {
                log.debug("忽略无法解析的模型流片段");
            }
        }
    }

    /** 解析单行：兼容 "data: {...}" 与裸 JSON 两种格式 */
    private void extractToken(String line, StringBuilder content, Consumer<String> tokenConsumer) {
        String data = line.trim();
        if (data.isEmpty()) return;
        if (data.startsWith("data:")) data = data.substring(5).trim();
        if (data.isEmpty() || "[DONE]".equals(data)) return;
        try {
            extractDelta(JSON.parseObject(data), content, tokenConsumer);
        } catch (com.alibaba.fastjson2.JSONException ignored) {
            log.debug("忽略无法解析的模型流片段");
        }
    }

    /** 从一条 OpenAI 风格的流式响应里提取增量 token（thinking 阶段的 reasoning_content 不下发） */
    private void extractDelta(JSONObject json, StringBuilder content, Consumer<String> tokenConsumer) {
        if (json == null) return;
        JSONArray choices = json.getJSONArray("choices");
        JSONObject choice = choices == null || choices.isEmpty() ? null : choices.getJSONObject(0);
        JSONObject delta = choice == null ? null : choice.getJSONObject("delta");
        String token = delta == null ? null : delta.getString("content");
        if (token != null && !token.isEmpty()) {
            content.append(token);
            if (tokenConsumer != null) tokenConsumer.accept(token);
        }
    }

    private AiModelResponse parseResponse(String raw) {
        if (raw == null || raw.isBlank()) return AiModelResponse.failure("AI 返回为空");
        try {
            JSONObject json = JSON.parseObject(raw);
            if (json.containsKey("error")) {
                JSONObject error = json.getJSONObject("error");
                return AiModelResponse.failure(error == null ? "AI 返回错误" : error.getString("message"));
            }
            if (json.getJSONArray("choices") == null || json.getJSONArray("choices").isEmpty()) {
                return AiModelResponse.failure("AI 返回内容为空");
            }
            JSONObject choice = json.getJSONArray("choices").getJSONObject(0);
            JSONObject message = choice.getJSONObject("message");
            if (message == null) return AiModelResponse.failure("AI 返回缺少 message 字段");
            List<AiToolCall> calls = new ArrayList<>();
            Object rawCalls = message.get("tool_calls");
            if (rawCalls != null) {
                for (Object item : JSON.parseArray(JSON.toJSONString(rawCalls))) {
                    JSONObject call = JSON.parseObject(JSON.toJSONString(item));
                    JSONObject function = call.getJSONObject("function");
                    calls.add(new AiToolCall(call.getString("id"),
                            function == null ? null : function.getString("name"),
                            function == null ? null : function.getString("arguments")));
                }
            }
            String finishReason = choice.getString("finish_reason");
            return new AiModelResponse(true, finishReason, message.getString("content"),
                    new LinkedHashMap<>(message), calls,
                    "tool_calls".equals(finishReason) && !calls.isEmpty(), null);
        } catch (Exception e) {
            return AiModelResponse.failure("AI 响应格式无法解析");
        }
    }
}
