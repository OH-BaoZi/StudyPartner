package demo16.backend.ai.metrics;

import demo16.backend.util.RequestIdContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * AI 生成链路的进程内观测器。
 *
 * <p>它只保存聚合计数和阶段耗时。请求 ID、操作名和阶段名会进入日志，
 * 不保存学生标识、提示词、模型输出或异常消息。</p>
 */
@Slf4j
@Service
public class AiGenerationMetricsService {
    private static final ThreadLocal<Observation> CURRENT = new ThreadLocal<>();

    private final OperationStats overall = new OperationStats();
    private final ConcurrentHashMap<String, OperationStats> operations = new ConcurrentHashMap<>();

    public Observation start(String operation) {
        if (operation == null || operation.isBlank()) {
            throw new IllegalArgumentException("AI 观测操作名不能为空");
        }
        return new Observation(this, operation.trim(), false);
    }

    /** 兼容手动 new 服务的单元测试，未注入指标服务时保持业务行为不变。 */
    public static Observation begin(AiGenerationMetricsService service, String operation) {
        return service == null ? Observation.noop() : service.start(operation);
    }

    public static Observation current() {
        return CURRENT.get();
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scope", "当前应用进程，重启后清零");
        result.put("overall", overall.snapshot());

        Map<String, Object> byOperation = new LinkedHashMap<>();
        operations.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> byOperation.put(entry.getKey(), entry.getValue().snapshot()));
        result.put("operations", byOperation);
        return result;
    }

    private void record(Observation observation) {
        OperationStats stats = operations.computeIfAbsent(observation.operation, key -> new OperationStats());
        stats.record(observation);
        if (observation.previous == null) {
            overall.record(observation);
        }

        if (observation.success) {
            log.info("AI生成完成 operation={} requestId={} success=true degraded={} totalMs={} modelCalls={} phases={}",
                    observation.operation, observation.requestId, observation.degraded,
                    elapsedMs(observation.startedNanos), observation.modelCalls, observation.phases);
        } else {
            log.warn("AI生成失败 operation={} requestId={} success=false degraded={} totalMs={} modelCalls={} failureType={} phases={}",
                    observation.operation, observation.requestId, observation.degraded,
                    elapsedMs(observation.startedNanos), observation.modelCalls,
                    observation.failureType, observation.phases);
        }
    }

    private static long elapsedMs(long startedNanos) {
        return Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    private static double percentage(long numerator, long denominator) {
        return denominator == 0 ? 0.0 : Math.round(numerator * 10000.0 / denominator) / 100.0;
    }

    private static Double average(long total, long count) {
        return count == 0 ? null : Math.round(total * 100.0 / count) / 100.0;
    }

    private static final class OperationStats {
        private final LongAdder requestCount = new LongAdder();
        private final LongAdder successCount = new LongAdder();
        private final LongAdder failureCount = new LongAdder();
        private final LongAdder degradedCount = new LongAdder();
        private final LongAdder totalLatencyMs = new LongAdder();
        private final LongAdder totalModelCalls = new LongAdder();
        private final ConcurrentHashMap<String, PhaseStats> phases = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, LongAdder> failureTypes = new ConcurrentHashMap<>();

        private void record(Observation observation) {
            requestCount.increment();
            totalLatencyMs.add(elapsedMs(observation.startedNanos));
            totalModelCalls.add(observation.modelCalls);
            if (observation.success) {
                successCount.increment();
            } else {
                failureCount.increment();
                failureTypes.computeIfAbsent(observation.failureType, key -> new LongAdder()).increment();
            }
            if (observation.degraded) {
                degradedCount.increment();
            }
            observation.phases.forEach((name, timing) ->
                    phases.computeIfAbsent(name, key -> new PhaseStats()).record(timing));
        }

        private Map<String, Object> snapshot() {
            long requests = requestCount.sum();
            long successes = successCount.sum();
            long failures = failureCount.sum();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("requestCount", requests);
            result.put("successCount", successes);
            result.put("failureCount", failures);
            result.put("successRate", percentage(successes, requests));
            result.put("failureRate", percentage(failures, requests));
            result.put("degradedCount", degradedCount.sum());
            result.put("averageLatencyMs", average(totalLatencyMs.sum(), requests));
            result.put("averageModelCalls", average(totalModelCalls.sum(), requests));

            Map<String, Object> phaseSnapshot = new LinkedHashMap<>();
            phases.entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> phaseSnapshot.put(entry.getKey(), entry.getValue().snapshot()));
            result.put("phases", phaseSnapshot);

            Map<String, Object> failuresByType = new LinkedHashMap<>();
            failureTypes.entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> failuresByType.put(entry.getKey(), entry.getValue().sum()));
            result.put("failureTypes", failuresByType);
            return result;
        }
    }

    private static final class PhaseStats {
        private final LongAdder count = new LongAdder();
        private final LongAdder totalMs = new LongAdder();

        private void record(PhaseTiming timing) {
            count.add(timing.count);
            totalMs.add(timing.totalMs);
        }

        private Map<String, Object> snapshot() {
            long calls = count.sum();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("count", calls);
            result.put("averageMs", average(totalMs.sum(), calls));
            return result;
        }
    }

    public static final class Observation implements AutoCloseable {
        private final AiGenerationMetricsService owner;
        private final String operation;
        private final String requestId;
        private final long startedNanos;
        private final Observation previous;
        private final RequestIdContext.Scope requestScope;
        private final Map<String, PhaseTiming> phases = new LinkedHashMap<>();
        private final AtomicBoolean closed = new AtomicBoolean();
        private boolean success;
        private boolean completed;
        private boolean degraded;
        private int modelCalls;
        private String failureType = "UNCOMPLETED";

        private Observation(AiGenerationMetricsService owner, String operation, boolean noop) {
            this.owner = noop ? null : owner;
            this.operation = operation;
            this.startedNanos = System.nanoTime();
            this.previous = noop ? null : CURRENT.get();
            if (noop) {
                this.requestId = RequestIdContext.current();
                this.requestScope = null;
                return;
            }
            String currentRequestId = RequestIdContext.current();
            if (currentRequestId == null || currentRequestId.isBlank()) {
                currentRequestId = java.util.UUID.randomUUID().toString();
                this.requestScope = RequestIdContext.bind(currentRequestId);
            } else {
                this.requestScope = null;
            }
            this.requestId = currentRequestId;
            CURRENT.set(this);
        }

        private static Observation noop() {
            return new Observation(null, "disabled", true);
        }

        public String requestId() {
            return requestId;
        }

        public String operation() {
            return operation;
        }

        public <T> T phase(String name, Supplier<T> action) {
            if (action == null) {
                throw new IllegalArgumentException("AI 观测阶段操作不能为空");
            }
            if (owner == null) {
                return action.get();
            }
            long started = System.nanoTime();
            try {
                return action.get();
            } finally {
                recordPhase(name, (System.nanoTime() - started) / 1_000_000);
            }
        }

        public void phase(String name, Runnable action) {
            phase(name, () -> {
                action.run();
                return null;
            });
        }

        public void recordPhase(String name, long elapsedMs) {
            if (owner == null) {
                return;
            }
            PhaseTiming timing = phases.computeIfAbsent(normalizePhase(name), key -> new PhaseTiming());
            timing.count++;
            timing.totalMs += Math.max(0, elapsedMs);
        }

        public void recordModelCall(String phase, long elapsedMs) {
            if (owner != null) {
                modelCalls++;
                recordPhase(phase, elapsedMs);
            }
        }

        public void markElapsed(String name) {
            if (owner != null) {
                recordPhase(name, (System.nanoTime() - startedNanos) / 1_000_000);
            }
        }

        public <T> T modelCall(String phase, Supplier<T> action) {
            if (owner != null) {
                modelCalls++;
            }
            return phase(phase, action);
        }

        public void markDegraded() {
            if (owner != null) {
                degraded = true;
            }
        }

        public void success() {
            if (owner == null || completed) {
                return;
            }
            completed = true;
            success = true;
        }

        public void failure(Throwable error) {
            if (owner == null || completed) {
                return;
            }
            completed = true;
            success = false;
            failureType = error == null ? "UNKNOWN" : error.getClass().getSimpleName();
        }

        @Override
        public void close() {
            if (owner == null || !closed.compareAndSet(false, true)) {
                return;
            }
            if (!completed) {
                failure(null);
            }
            if (previous != null) {
                previous.modelCalls += modelCalls;
                previous.degraded |= degraded;
            }
            try {
                owner.record(this);
            } finally {
                CURRENT.set(previous);
                if (requestScope != null) {
                    requestScope.close();
                }
            }
        }

        private static String normalizePhase(String phase) {
            return phase == null || phase.isBlank() ? "unnamed" : phase.trim();
        }
    }

    private static final class PhaseTiming {
        private long count;
        private long totalMs;

        @Override
        public String toString() {
            return "{count=" + count + ", totalMs=" + totalMs + "}";
        }
    }
}
