package demo16.backend.agent;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

/** 进程内 Agent 运行指标；重启后清零，适合演示和轻量观测。 */
@Service
public class AgentMetricsService {

    private final LongAdder runs = new LongAdder();
    private final LongAdder successfulRuns = new LongAdder();
    private final LongAdder totalRounds = new LongAdder();
    private final LongAdder totalLatencyMs = new LongAdder();
    private final LongAdder labeledToolCases = new LongAdder();
    private final LongAdder correctToolSelections = new LongAdder();

    public void recordRun(AgentOrchestrator.AgentResult result, long latencyMs) {
        runs.increment();
        totalLatencyMs.add(Math.max(0, latencyMs));
        if (result != null) {
            totalRounds.add(Math.max(0, result.getRounds()));
            if (result.isSuccess()) {
                successfulRuns.increment();
            }
        }
    }

    /**
     * 记录带人工期望标签的工具选择样本。只有探针明确传入 expectedTool 时才计入准确率。
     */
    public boolean recordToolSelection(String expectedTool, AgentOrchestrator.AgentResult result) {
        if (expectedTool == null || expectedTool.isBlank()) {
            return false;
        }
        labeledToolCases.increment();
        boolean correct = result != null && result.getInvocations() != null
                && !result.getInvocations().isEmpty()
                && expectedTool.trim().equals(result.getInvocations().get(0).getTool());
        if (correct) {
            correctToolSelections.increment();
        }
        return correct;
    }

    public Map<String, Object> snapshot() {
        long runCount = runs.sum();
        long successCount = successfulRuns.sum();
        long labeledCount = labeledToolCases.sum();
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("runCount", runCount);
        metrics.put("successRate", percentage(successCount, runCount));
        metrics.put("averageRounds", average(totalRounds.sum(), runCount));
        metrics.put("averageLatencyMs", average(totalLatencyMs.sum(), runCount));
        metrics.put("labeledToolCases", labeledCount);
        metrics.put("toolSelectionAccuracy", percentage(correctToolSelections.sum(), labeledCount));
        metrics.put("scope", "当前应用进程；工具准确率仅统计带 expectedTool 的标注探针，并以首个工具为准");
        return metrics;
    }

    private Double average(long total, long count) {
        return count == 0 ? null : Math.round(total * 100.0 / count) / 100.0;
    }

    private Double percentage(long numerator, long denominator) {
        return denominator == 0 ? null : Math.round(numerator * 10000.0 / denominator) / 100.0;
    }
}
