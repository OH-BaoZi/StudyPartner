package demo16.backend;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import demo16.backend.agent.*;
import demo16.backend.ai.client.DeepSeekAiModelClient;
import demo16.backend.ai.client.AiModelClient.AiModelResponse;
import demo16.backend.ai.client.VisionModelClient;
import demo16.backend.ai.usage.AiUsageAudit;
import demo16.backend.dto.DiagnosisRequestDTO;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.service.DiagnosisService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.cache.ProfileCacheService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.transaction.AfterTransaction;

import java.nio.file.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;

/** Four real service operations, one sample each. All DB writes roll back in an isolated DB. */
@EnabledIfEnvironmentVariable(named = "P2_COST_TESTS", matches = "true")
@SpringBootTest(properties = {"jwt.secret=p2-live-only-32-byte-secret-value", "vector.local.auto-build=false",
        "ai.deepseek.thinking-enabled=false", "agent.allow-write-tools=false",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"})
class P2CostAcceptanceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired DiagnosisService diagnosis;
    @Autowired PlanReflectionService reflection;
    @Autowired LearningRecordMapper records;
    @Autowired AgentOrchestrator agent;
    @Autowired ToolRegistry tools;
    @Autowired VisionModelClient vision;
    @Autowired ProfileCacheService profileCache;
    @Autowired demo16.backend.service.RAG.LocalVectorStore vectors;
    @SpyBean DeepSeekAiModelClient model;
    private List<Map<String, Object>> modelCalls = new ArrayList<>();
    private final Map<String, Object> report = new LinkedHashMap<>();
    private final List<Map<String, Object>> samples = new ArrayList<>();
    private final Path output = outputPath();
    private String studentId;

    private static Path outputPath() {
        String run = System.getenv().getOrDefault("P2_COST_RUN", "initial");
        if (!run.matches("[a-zA-Z0-9_-]{1,60}")) throw new IllegalArgumentException("Invalid P2_COST_RUN");
        return Path.of(System.getenv().getOrDefault("ACCEPTANCE_OUTPUT_DIR", "../docs/evidence/p2-2026-11-10")).resolve("initial".equals(run) ? "cost-raw.json" : "cost-raw-" + run + ".json");
    }

    @AfterTransaction void clearOnlySyntheticProfileCacheAfterRollback() {
        if (studentId != null) profileCache.evicProfileCache(studentId);
    }

    private Object observeModel(InvocationOnMock invocation) throws Throwable {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("messages", invocation.getArgument(0));
        row.put("tools", invocation.getArgument(1));
        row.put("toolChoice", invocation.getArgument(2));
        if (invocation.getArguments().length == 5) {
            row.put("temperature", invocation.getArgument(3));
            row.put("jsonMode", invocation.getArgument(4));
        }
        AiModelResponse response = (AiModelResponse) invocation.callRealMethod();
        row.put("success", response.success());
        row.put("content", response.content());
        row.put("toolCalls", response.toolCalls());
        row.put("finishReason", response.finishReason());
        modelCalls.add(row);
        return response;
    }

    private void save() throws Exception {
        Files.createDirectories(output.getParent());
        String text = JSON.toJSONString(report, JSONWriter.Feature.PrettyFormat, JSONWriter.Feature.WriteNulls)
                .replace(studentId, "synthetic-student");
        for (String name : List.of("DB_PASSWORD", "DEEPSEEK_API_KEY", "VISION_API_KEY", "ZHIPU_API_KEY", "JWT_SECRET")) {
            String secret = System.getenv(name);
            if (secret != null && secret.length() >= 8) text = text.replace(secret, "[REDACTED]");
        }
        Files.writeString(output, text);
    }

    private void measure(String scenario, Object input, Supplier<Object> operation) throws Exception {
        modelCalls = new ArrayList<>();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("scenario", scenario); row.put("input", input); row.put("startedAt", OffsetDateTime.now().toString());
        long start = System.nanoTime();
        try (var audit = AiUsageAudit.open()) {
            try { row.put("output", operation.get()); row.put("completedWithoutException", true); }
            catch (Exception error) { row.put("completedWithoutException", false); row.put("errorType", error.getClass().getSimpleName()); }
            row.put("attempts", audit.snapshot()); row.put("modelCalls", modelCalls);
        }
        row.put("elapsedMs", (System.nanoTime() - start) / 1_000_000);
        samples.add(row); save();
    }

    @Test @Transactional void fourActualOperationsWithSupplierUsageAndFailures() throws Exception {
        assertTrue(jdbc.queryForObject("select database()", String.class).matches("studyhelper_p0_[a-z0-9_]+"),
                "P2 cost evaluation requires the existing isolated database");
        assertFalse(Files.exists(output), "Preserve existing evidence; use a new P2_COST_RUN for another capture");
        int indexed = vectors.rebuild();
        assertTrue(indexed > 0, "真实 RAG 成本采样前必须有可用向量索引");
        report.put("indexedMaterials", indexed);
        report.put("indexWarmup", "真实 Embedding 预热在计量作用域外，未计入四场景成本");
        JSONObject actors = JSON.parseObject(Files.readString(Path.of("target/p0-session.json")));
        studentId = actors.getJSONObject("demo").getString("id");
        assertNotNull(studentId);
        doAnswer(this::observeModel).when(model).chat(anyList(), nullable(List.class), nullable(String.class));
        doAnswer(this::observeModel).when(model).chat(anyList(), nullable(List.class), nullable(String.class), anyDouble(), anyBoolean());
        report.put("startedAt", OffsetDateTime.now().toString()); report.put("synthetic", true);
        report.put("gitBase", new String(new ProcessBuilder("git", "rev-parse", "HEAD").start().getInputStream().readAllBytes()).trim());
        report.put("workingTree", "P0/P1/P2 uncommitted; source hashes in source-snapshot.json");
        report.put("sampleCount", 4); report.put("samples", samples);
        report.put("method", "Direct synchronous service operations, not HTTP/UI; real suppliers; DB transaction rolls back; no automatic rerun of failed cases");
        report.put("thinkingEnabled", false); report.put("registeredTools", tools.registeredNames());
        report.put("exportedTools", tools.exportToolSchemas().stream().map(s -> ((Map<?, ?>) s.get("function")).get("name")).toList());
        report.put("boundary", "Excludes startup/index build, async background work, local hosting/electricity and supplier billing adjustments. Missing usage stays null. HTTP_OK is transport status, not business acceptance.");
        String description = "合成试用样本：备考四级，目标425分，每天30分钟；自述语法薄弱，阅读一般。仅依据自述分析，未做听力和口语测试，不把这些能力编成已测成绩。";
        DiagnosisRequestDTO dto = new DiagnosisRequestDTO();
        dto.setStudentId(studentId); dto.setDescription(description); dto.setExamType("CET4"); dto.setTargetScore(425);
        measure("diagnosis", Map.of("examType", "CET4", "description", description, "targetScore", 425,
                "previousProfile", diagnosis.getStudentProfile(studentId)), () -> diagnosis.diagnoseByFile(dto));
        profileCache.evicProfileCache(studentId); // Read the transaction's result for subsequent scenarios.
        String question = "请检索学习资料，用引用解释 If I were you 为什么用 were。只检索和答疑，不修改数据。";
        measure("rag_chat", question, () -> agent.run(question, new AgentContext(studentId, "p2-cost-rag")));
        Path image = Path.of("../docs/evidence/p1-2026-11-10/vision-samples/clear.png");
        byte[] bytes = Files.readAllBytes(image);
        measure("vision", Map.of("path", "../p1-2026-11-10/vision-samples/clear.png", "bytes", bytes.length,
                "sha256", HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes))),
                () -> vision.recognizeQuestion(Base64.getEncoder().encodeToString(bytes), "image/png"));
        Map<String, Object> reflectionInput = new LinkedHashMap<>();
        reflectionInput.put("profile", diagnosis.getStudentProfile(studentId));
        reflectionInput.put("gradedRecords", records.selectRecentByStudent(studentId, 30));
        measure("reflection", reflectionInput, () -> {
            boolean accepted = reflection.reestimateFromInteraction(studentId);
            profileCache.evicProfileCache(studentId);
            return Map.of("accepted", accepted, "profileAfter", diagnosis.getStudentProfile(studentId));
        });
        assertEquals(4, samples.size(), "Failure records are evidence and are not hidden by reruns");
        for (Map<String, Object> sample : samples) {
            assertFalse(((List<?>) sample.get("attempts")).isEmpty(), "Scenario did not reach a supplier: " + sample.get("scenario"));
        }
    }
}
