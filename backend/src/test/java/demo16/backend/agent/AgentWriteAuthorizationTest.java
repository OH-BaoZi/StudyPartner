package demo16.backend.agent;

import demo16.backend.common.ContentSafetyService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AgentWriteAuthorizationTest {
    @Test
    void executionRequiresBothServerSwitchAndUserConfirmation() {
        for (boolean enabled : List.of(false, true)) {
            for (boolean confirmed : List.of(false, true)) {
                AgentTool writer = mock(AgentTool.class);
                when(writer.name()).thenReturn("save_plan");
                when(writer.description()).thenReturn("save");
                when(writer.parametersSchema()).thenReturn(Map.of("type", "object"));
                when(writer.isWriteOperation()).thenReturn(true);
                when(writer.execute(anyMap(), any())).thenReturn(Map.of("saved", true));
                ToolRegistry registry = new ToolRegistry(List.of(writer));
                ReflectionTestUtils.setField(registry, "allowWriteTools", enabled);
                AgentLlmClient llm = mock(AgentLlmClient.class);
                AgentLlmClient.LlmResult call = new AgentLlmClient.LlmResult(true, "tool_calls", null,
                        Map.of("role", "assistant", "tool_calls", List.of(Map.of("id", "c1", "type", "function",
                                "function", Map.of("name", "save_plan", "arguments", "{}")))),
                        List.of(new AgentLlmClient.LlmResult.ToolCall("c1", "save_plan", "{}")), true, null);
                AgentLlmClient.LlmResult done = new AgentLlmClient.LlmResult(true, "stop", "操作结果",
                        Map.of("role", "assistant", "content", "操作结果"), List.of(), false, null);
                when(llm.chat(any(), any(), any())).thenReturn(call, done);
                AgentOrchestrator agent = new AgentOrchestrator(llm, registry, new ContentSafetyService());
                ReflectionTestUtils.setField(agent, "maxRounds", 2);
                ReflectionTestUtils.setField(agent, "systemPrompt", "英语助手");
                AgentContext context = new AgentContext("student", "session");
                context.setWriteAuthorized(confirmed);
                agent.run("生成学习计划", context);
                verify(writer, times(enabled && confirmed ? 1 : 0)).execute(anyMap(), any());
            }
        }
    }
}
