package demo16.backend;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import demo16.backend.agent.*;
import demo16.backend.ai.client.*;
import demo16.backend.common.ContentSafetyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;

/** 固定输入的真实调用计数；显式启用，普通回归不调用外部模型。 */
@EnabledIfEnvironmentVariable(named = "P1_LIVE_TESTS", matches = "true")
@SpringBootTest(properties = {"jwt.secret=p1-live-only-32-byte-secret-value", "vector.local.auto-build=false",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"})
class P1PerformanceAcceptanceTest {
    @Autowired AiModelClient upstream;
    @Autowired ContentSafetyService safety;
    @Value("${ai.deepseek.model}") String model;

    @Test void fixedQuestions() throws Exception {
        String variant = System.getenv().getOrDefault("P1_VARIANT", "after");
        assertTrue(Set.of("before", "after").contains(variant));
        Path output = Path.of(System.getenv().getOrDefault("ACCEPTANCE_OUTPUT_DIR", "../docs/evidence/p1-2026-11-10")).resolve("performance-" + variant + ".json");
        Files.createDirectories(output.getParent());
        List<Map<String, Object>> samples = new ArrayList<>();
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("startedAt", OffsetDateTime.now().toString());
        report.put("model", model); report.put("variant", variant);
        report.put("gitBase", new String(new ProcessBuilder("git", "rev-parse", "HEAD").start().getInputStream().readAllBytes()).trim());
        report.put("workingTree", "P0 + P1 work in progress, uncommitted");
        report.put("samples", samples);
        String system = "你是英语辅导老师。只用两句话简洁解释，不编造学情和来源。";
        report.put("systemPrompt", system);
        for (String question : List.of("用两句话解释 If I were you 的 were 为什么不是 was，不查询学情。",
                "用两句话解释真实条件句为何使用 If it rains tomorrow，不查询学情。",
                "用两句话说明阅读同义替换时为什么要核对否定和范围，不查询学情。",
                "用两句话说明英语写作中例子应如何支持观点，不查询学情。")) {
            List<Map<String, Object>> calls = new ArrayList<>();
            AiModelClient counted = new AiModelClient() {
                private AiModelResponse measure(String type, java.util.function.Supplier<AiModelResponse> operation) {
                    long start = System.nanoTime();
                    AiModelResponse result = operation.get();
                    calls.add(Map.of("type", type, "elapsedMs", (System.nanoTime() - start) / 1_000_000,
                            "success", result != null && result.success()));
                    return result;
                }
                public AiModelResponse chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools, String choice) {
                    return measure("decision", () -> upstream.chat(messages, tools, choice));
                }
                public AiModelResponse chatStreaming(List<Map<String, Object>> messages, Consumer<String> consumer) {
                    return measure("stream", () -> upstream.chatStreaming(messages, consumer));
                }
            };
            AgentOrchestrator orchestrator = new AgentOrchestrator(new AgentLlmClient(counted), new ToolRegistry(List.of()), safety);
            ReflectionTestUtils.setField(orchestrator, "maxRounds", 1);
            ReflectionTestUtils.setField(orchestrator, "llmRetry", 0);
            ReflectionTestUtils.setField(orchestrator, "systemPrompt", system);
            long start = System.nanoTime();
            long[] first = {-1};
            AgentOrchestrator.AgentResult result = orchestrator.runStreaming(question, new AgentContext("p1-synthetic", "p1-performance"), List.of(),
                    new AgentOrchestrator.StreamListener() {
                        public void onPhase(String phase) { }
                        public void onToken(String token) { if (first[0] < 0) first[0] = (System.nanoTime() - start) / 1_000_000; }
                    });
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("input", question); row.put("output", result.getContent()); row.put("error", result.getError());
            row.put("success", result.isSuccess()); row.put("calls", calls); row.put("modelCalls", calls.size());
            row.put("firstVisibleTokenMs", first[0]); row.put("totalMs", (System.nanoTime() - start) / 1_000_000);
            samples.add(row);
            Files.writeString(output, JSON.toJSONString(report, JSONWriter.Feature.PrettyFormat));
        }
        assertTrue(samples.stream().allMatch(row -> Boolean.TRUE.equals(row.get("success"))), "失败原样保留在证据文件");
    }
}
