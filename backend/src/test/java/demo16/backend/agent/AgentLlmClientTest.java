package demo16.backend.agent;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AgentLlmClient 响应解析单元测试。
 *
 * <p>不发起网络请求（webClient 传 null），只验证对 DeepSeek / OpenAI 兼容响应的解析
 * 是否稳健 —— 这是工具循环能否正确运转的前提。
 */
class AgentLlmClientTest {

    private AgentLlmClient newClient() {
        return new AgentLlmClient(null);
    }

    @Test
    @DisplayName("解析模型请求调用工具的响应")
    void parsesToolCallResponse() {
        String raw = """
                {
                  "choices": [{
                    "finish_reason": "tool_calls",
                    "message": {
                      "role": "assistant",
                      "content": null,
                      "tool_calls": [{
                        "id": "call_abc123",
                        "type": "function",
                        "function": {
                          "name": "get_student_profile",
                          "arguments": "{\\"studentId\\":\\"S001\\"}"
                        }
                      }]
                    }
                  }]
                }
                """;

        AgentLlmClient.LlmResult result = newClient().parseResponse(raw);

        assertTrue(result.isSuccess());
        assertEquals("tool_calls", result.getFinishReason());
        assertTrue(result.isWantsToolCalls(), "应识别出模型想调用工具");

        List<AgentLlmClient.LlmResult.ToolCall> calls = result.getToolCalls();
        assertEquals(1, calls.size());
        assertEquals("call_abc123", calls.get(0).getId());
        assertEquals("get_student_profile", calls.get(0).getName());
        assertEquals("{\"studentId\":\"S001\"}", calls.get(0).getArguments());

        // assistant 消息必须可原样回传，否则模型无法把工具结果关联到请求
        Map<String, Object> assistantMsg = result.getAssistantMessage();
        assertNotNull(assistantMsg, "必须保留 assistant 消息");
        assertEquals("assistant", assistantMsg.get("role"));
        assertNotNull(assistantMsg.get("tool_calls"), "必须保留 tool_calls 字段");
    }

    @Test
    @DisplayName("解析模型直接回答的响应")
    void parsesPlainTextResponse() {
        String raw = """
                {
                  "choices": [{
                    "finish_reason": "stop",
                    "message": { "role": "assistant", "content": "你好，有什么可以帮你？" }
                  }]
                }
                """;

        AgentLlmClient.LlmResult result = newClient().parseResponse(raw);

        assertTrue(result.isSuccess());
        assertEquals("stop", result.getFinishReason());
        assertFalse(result.isWantsToolCalls(), "没有 tool_calls 时不应判定为想调用工具");
        assertEquals("你好，有什么可以帮你？", result.getContent());
        assertTrue(result.getToolCalls().isEmpty());
    }

    @Test
    @DisplayName("API 返回 error 对象时给出失败结果而不是抛异常")
    void handlesErrorResponse() {
        String raw = """
                {"error": {"message": "Insufficient Balance", "type": "insufficient_quota"}}
                """;

        AgentLlmClient.LlmResult result = newClient().parseResponse(raw);

        assertFalse(result.isSuccess());
        assertNotNull(result.getError());
        assertTrue(result.getError().contains("Insufficient Balance"));
    }

    @Test
    @DisplayName("空响应或非法 JSON 不抛异常")
    void handlesMalformedResponse() {
        assertFalse(newClient().parseResponse(null).isSuccess());
        assertFalse(newClient().parseResponse("").isSuccess());
        assertFalse(newClient().parseResponse("not-a-json{{{").isSuccess());
        assertFalse(newClient().parseResponse("{}").isSuccess(), "缺少 choices 应判定失败");
    }

    @Test
    @DisplayName("finish_reason 为 tool_calls 但数组为空时不误判")
    void handlesEmptyToolCallsArray() {
        String raw = """
                {
                  "choices": [{
                    "finish_reason": "tool_calls",
                    "message": { "role": "assistant", "content": "好的", "tool_calls": [] }
                  }]
                }
                """;

        AgentLlmClient.LlmResult result = newClient().parseResponse(raw);

        assertTrue(result.isSuccess());
        assertFalse(result.isWantsToolCalls(), "空 tool_calls 不应触发工具执行");
    }

    @Test
    @DisplayName("toolResultMessage 的 tool_call_id 必须与请求 id 一致")
    void buildsToolResultMessageWithMatchingId() {
        Map<String, Object> msg = AgentLlmClient.toolResultMessage("call_abc123", "{\"ok\":true}");

        assertEquals("tool", msg.get("role"));
        assertEquals("call_abc123", msg.get("tool_call_id"));
        assertEquals("{\"ok\":true}", msg.get("content"));
    }

    @Test
    @DisplayName("userMessage / systemMessage 构造格式正确")
    void buildsBasicMessages() {
        Map<String, Object> user = AgentLlmClient.userMessage("我听力总错");
        assertEquals("user", user.get("role"));
        assertEquals("我听力总错", user.get("content"));

        Map<String, Object> system = AgentLlmClient.systemMessage("你是英语助手");
        assertEquals("system", system.get("role"));
        assertEquals("你是英语助手", system.get("content"));

        assertNull(AgentLlmClient.userMessage("x").get("tool_call_id"));
    }
}
