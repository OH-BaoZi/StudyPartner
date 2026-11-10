package demo16.backend.ai.usage;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.core.publisher.SignalType;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Explicit, thread-scoped evaluation of outbound model attempts. Inactive in normal requests.
 * Never retains prompts, images, response content, credentials, URLs or exception messages.
 * A scope must be opened on the thread performing the blocking service operation; it is not
 * an application-wide billing ledger and does not propagate to background tasks.
 */
public final class AiUsageAudit implements AutoCloseable {
    private static final ThreadLocal<AiUsageAudit> CURRENT = new ThreadLocal<>();
    private static final List<String> TOKEN_FIELDS = List.of("prompt_tokens", "completion_tokens",
            "total_tokens", "prompt_cache_hit_tokens", "prompt_cache_miss_tokens");
    private final AiUsageAudit previous;
    private final Thread owner = Thread.currentThread();
    private final List<Map<String, Object>> attempts = new CopyOnWriteArrayList<>();
    private boolean closed;

    private AiUsageAudit() {
        previous = CURRENT.get();
        CURRENT.set(this);
    }

    public static AiUsageAudit open() { return new AiUsageAudit(); }

    public List<Map<String, Object>> snapshot() { return new ArrayList<>(attempts); }

    public static ExchangeFilterFunction filter(String provider, String requestedModel) {
        return (request, next) -> {
            AiUsageAudit scope = CURRENT.get();
            if (scope == null) return next.exchange(request);
            long started = System.nanoTime();
            String at = OffsetDateTime.now().toString();
            AtomicBoolean recorded = new AtomicBoolean();
            return next.exchange(request).flatMap(response -> {
                int code = response.statusCode().value();
                // Preserve streaming and never wait for the entire SSE response to measure it.
                if (response.headers().contentType().filter(MediaType.TEXT_EVENT_STREAM::isCompatibleWith).isPresent()) {
                    scope.record(recorded, provider, requestedModel, at, started, code,
                            "STREAM_UNMETERED", null, null);
                    return reactor.core.publisher.Mono.just(response);
                }
                return response.bodyToMono(String.class).defaultIfEmpty("").map(raw -> {
                    scope.record(recorded, provider, requestedModel, at, started, code,
                            code >= 400 ? "HTTP_ERROR" : "HTTP_OK", raw, null);
                    return response.mutate().body(raw).build();
                });
            }).doOnError(error -> scope.record(recorded, provider, requestedModel, at, started,
                    null, "TRANSPORT_ERROR", null, error.getClass().getSimpleName()))
              .doFinally(signal -> {
                  if (signal == SignalType.CANCEL) scope.record(recorded, provider, requestedModel,
                          at, started, null, "CANCELLED", null, null);
              });
        };
    }

    private void record(AtomicBoolean recorded, String provider, String model, String at, long started,
                        Integer httpStatus, String status, String raw, String errorType) {
        if (!recorded.compareAndSet(false, true)) return;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("startedAt", at);
        row.put("provider", provider);
        row.put("requestedModel", model);
        row.put("status", status);
        row.put("httpStatus", httpStatus);
        row.put("elapsedMs", (System.nanoTime() - started) / 1_000_000);
        row.put("errorType", errorType);
        Map<String, Object> usage = new LinkedHashMap<>();
        String source = null;
        try {
            JSONObject body = raw == null ? null : JSON.parseObject(raw);
            if (body != null) {
                String returnedModel = body.getString("model");
                if (returnedModel != null && returnedModel.matches("[a-zA-Z0-9_./:-]{1,100}")) {
                    row.put("responseModel", returnedModel);
                }
                JSONObject supplied = body.getJSONObject("usage");
                if (supplied != null) {
                    source = "provider_usage";
                    for (String key : TOKEN_FIELDS) copyCount(supplied, key, usage, key);
                    JSONObject promptDetails = supplied.getJSONObject("prompt_tokens_details");
                    if (promptDetails != null) copyCount(promptDetails, "cached_tokens", usage, "cached_tokens");
                    JSONObject outputDetails = supplied.getJSONObject("completion_tokens_details");
                    if (outputDetails != null) copyCount(outputDetails, "reasoning_tokens", usage, "reasoning_tokens");
                } else if (body.containsKey("prompt_eval_count")) {
                    source = "ollama_prompt_eval_count";
                    copyCount(body, "prompt_eval_count", usage, "prompt_tokens");
                }
            }
        } catch (RuntimeException ignored) { /* Metrics must not change business responses. */ }
        row.put("usageSource", source);
        row.put("usageState", usage.isEmpty() ? "MISSING" : "REPORTED");
        row.put("usage", usage.isEmpty() ? null : usage);
        attempts.add(row);
    }

    private static void copyCount(JSONObject source, String key, Map<String, Object> target, String name) {
        Object value = source.get(key);
        if (value instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() == n.longValue()) {
            target.put(name, n.longValue());
        }
    }

    @Override public void close() {
        if (closed) return;
        if (Thread.currentThread() != owner || CURRENT.get() != this) {
            throw new IllegalStateException("Usage scopes must close in order on their owner thread");
        }
        CURRENT.set(previous);
        closed = true;
    }
}
