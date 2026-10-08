package demo16.backend.agent;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AgentMetricsServiceTest {

    @Test
    void aggregatesRoundsLatencyAndLabeledToolAccuracy() {
        AgentMetricsService metrics = new AgentMetricsService();
        AgentContext context = new AgentContext("S001", "session-1");
        context.record("search_materials", 12, true, "ok");
        AgentOrchestrator.AgentResult result = AgentOrchestrator.AgentResult.success("ok", context, 2);

        metrics.recordRun(result, 120);
        metrics.recordRun(result, 80);
        metrics.recordToolSelection("search_materials", result);
        metrics.recordToolSelection("get_student_profile", result);

        Map<String, Object> snapshot = metrics.snapshot();
        assertEquals(2L, snapshot.get("runCount"));
        assertEquals(100.0, snapshot.get("successRate"));
        assertEquals(2.0, snapshot.get("averageRounds"));
        assertEquals(100.0, snapshot.get("averageLatencyMs"));
        assertEquals(2L, snapshot.get("labeledToolCases"));
        assertEquals(50.0, snapshot.get("toolSelectionAccuracy"));
    }

    @Test
    void leavesAccuracyEmptyUntilAProbeHasAnExpectedTool() {
        AgentMetricsService metrics = new AgentMetricsService();
        assertNull(metrics.snapshot().get("toolSelectionAccuracy"));
    }
}
