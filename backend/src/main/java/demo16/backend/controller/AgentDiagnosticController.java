package demo16.backend.controller;

import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.agent.AgentMetricsService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
import demo16.backend.agent.ToolRegistry;
import demo16.backend.common.Result;
import demo16.backend.security.CurrentUser;
import demo16.backend.security.RequestRateLimiter;
import demo16.backend.common.ForbiddenException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Agent 能力诊断接口。
 *
 * <p><b>用途</b>：验证 Function Calling 链路是否真正打通 —— 即模型能否在多工具场景下
 * **自主选择正确的工具**，以及工具结果能否被正确回传并生成最终答复。
 *
 * <p><b>注意</b>：本接口同样经过 JWT 鉴权，仅用于开发/评审诊断；生产环境可通过配置关闭工具注册。
 */
@Slf4j
@RestController
@RequestMapping("/api/agent")
public class AgentDiagnosticController {

    private final AgentOrchestrator orchestrator;
    private final ToolRegistry toolRegistry;
    private final CurrentUser currentUser;
    private final AgentMetricsService metricsService;
    private final AiGenerationMetricsService generationMetricsService;
    private final RequestRateLimiter rateLimiter;

    @Value("${agent.diagnostic-tools-enabled:false}")
    private boolean diagnosticToolsEnabled;

    @Value("${ai.deepseek.model:deepseek-flash}")
    private String model;

    public AgentDiagnosticController(AgentOrchestrator orchestrator, ToolRegistry toolRegistry,
                                     CurrentUser currentUser, AgentMetricsService metricsService,
                                     AiGenerationMetricsService generationMetricsService,
                                     RequestRateLimiter rateLimiter) {
        this.orchestrator = orchestrator;
        this.toolRegistry = toolRegistry;
        this.currentUser = currentUser;
        this.metricsService = metricsService;
        this.generationMetricsService = generationMetricsService;
        this.rateLimiter = rateLimiter;
    }

    /** 查看当前注册了哪些工具，以及导出给模型的 schema */
    @GetMapping("/tools")
    public Result<Map<String, Object>> listTools() {
        requireDiagnosticAdmin();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", toolRegistry.size());
        data.put("names", toolRegistry.registeredNames());
        data.put("schemas", toolRegistry.exportToolSchemas());
        return Result.success(data);
    }

    /**
     * Agent 探针：发一句话，观察模型是否/如何调用工具，以及最终答复。
     *
     * <p>典型验证用例：
     * <ul>
     *   <li>{@code "现在几点了"} → 期望调用 {@code get_current_time}</li>
     *   <li>{@code "我听力总错怎么办"} → 期望调用 {@code get_student_profile}，且**不**调用时间工具</li>
     *   <li>{@code "定语从句我不会"} → 期望调用 {@code search_materials} 或掌握度工具</li>
     * </ul>
     */
    @PostMapping("/probe")
    public Result<Map<String, Object>> probe(@RequestParam String message,
                                             @RequestParam(required = false) String expectedTool) {
        String studentId = requireDiagnosticAdmin();
        if (message == null || message.isBlank() || message.length() > 1000) {
            throw new IllegalArgumentException("探针消息长度必须在 1-1000 字符之间");
        }
        rateLimiter.requirePermit("agent-probe:" + studentId, 10, 60_000L);
        AgentContext context = new AgentContext(
                studentId, "probe-session");
        context.setWriteAuthorized(currentUser.agentWriteConfirmed());

        long startedAt = System.nanoTime();
        AgentOrchestrator.AgentResult result = orchestrator.run(message, context);
        metricsService.recordRun(result, (System.nanoTime() - startedAt) / 1_000_000L);
        boolean selectionCorrect = metricsService.recordToolSelection(expectedTool, result);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("model", model);
        data.put("availableTools", toolRegistry.registeredNames());
        data.put("userMessage", message);
        data.put("success", result.isSuccess());
        data.put("rounds", result.getRounds());
        data.put("hitRoundLimit", result.isHitRoundLimit());
        data.put("finalAnswer", result.getContent());
        data.put("error", result.getError());
        data.put("toolInvocations", result.getInvocations());
        if (expectedTool != null && !expectedTool.isBlank()) {
            data.put("expectedTool", expectedTool);
            data.put("toolSelectionCorrect", selectionCorrect);
        }
        return Result.success(data);
    }

    /** 查看当前进程累计的 Agent 质量与性能指标。 */
    @GetMapping("/metrics")
    public Result<Map<String, Object>> metrics() {
        requireDiagnosticAdmin();
        return Result.success(metricsService.snapshot());
    }

    /** 查看当前进程累计的 AI 生成成功率、失败率和分阶段耗时。 */
    @GetMapping("/generation-metrics")
    public Result<Map<String, Object>> generationMetrics() {
        requireDiagnosticAdmin();
        return Result.success(generationMetricsService.snapshot());
    }

    private String requireDiagnosticAdmin() {
        if (!diagnosticToolsEnabled) {
            throw new ForbiddenException("Agent 诊断接口未启用");
        }
        currentUser.requireAdmin();
        return currentUser.requiredStudentId();
    }
}
