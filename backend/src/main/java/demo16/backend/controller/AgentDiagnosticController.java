package demo16.backend.controller;

import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.agent.ToolRegistry;
import demo16.backend.common.Result;
import demo16.backend.security.CurrentUser;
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
 * <p><b>注意</b>：本接口在 {@link demo16.backend.config.WebConfig} 中加入了鉴权白名单，
 * 属于开发/评审演示用接口。正式对外发布前应移除白名单或限制访问。
 */
@Slf4j
@RestController
@RequestMapping("/api/agent")
public class AgentDiagnosticController {

    private final AgentOrchestrator orchestrator;
    private final ToolRegistry toolRegistry;
    private final CurrentUser currentUser;

    @Value("${ai.deepseek.model:deepseek-v4-flash}")
    private String model;

    public AgentDiagnosticController(AgentOrchestrator orchestrator, ToolRegistry toolRegistry, CurrentUser currentUser) {
        this.orchestrator = orchestrator;
        this.toolRegistry = toolRegistry;
        this.currentUser = currentUser;
    }

    /** 查看当前注册了哪些工具，以及导出给模型的 schema */
    @GetMapping("/tools")
    public Result<Map<String, Object>> listTools() {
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
    public Result<Map<String, Object>> probe(@RequestParam String message) {
        AgentContext context = new AgentContext(
                currentUser.requiredStudentId(), "probe-session");
        context.setWriteAuthorized(currentUser.agentWriteConfirmed());

        AgentOrchestrator.AgentResult result = orchestrator.run(message, context);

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
        return Result.success(data);
    }
}
