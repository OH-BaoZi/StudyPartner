package demo16.backend.controller;

import com.alibaba.fastjson2.JSON;
import demo16.backend.agent.*;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.common.ContentSafetyService;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.LearningMemoryService;
import demo16.backend.service.chat.ChatHistoryService;
import demo16.backend.service.impl.ChatServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class StreamingBrowserFixtureTest {
    @Test
    void exportsCheckedWireAndVerifiesFinalHistoryForSimulatedSensitiveUpstream() throws Exception {
        String simulated = "<think>private draft</think> api_key=SIMULATED_KEY_123456789 java.lang.NullPointerException";
        AgentLlmClient client = mock(AgentLlmClient.class);
        when(client.chat(any(), any(), any())).thenReturn(text(simulated));
        ContentSafetyService safety = new ContentSafetyService();
        ReflectionTestUtils.setField(safety, "safetyEnabled", true);
        AgentOrchestrator orchestrator = new AgentOrchestrator(client, new ToolRegistry(List.of()), safety);
        ReflectionTestUtils.setField(orchestrator, "maxRounds", 1);
        ReflectionTestUtils.setField(orchestrator, "systemPrompt", "英语学习助手");
        ChatHistoryService history = mock(ChatHistoryService.class);
        when(history.getByStudentAndSession(anyString(), anyString())).thenReturn(List.of());
        LearningMemoryService memory = mock(LearningMemoryService.class);
        when(memory.buildSessionPromptMemory(anyString(), anyString(), anyInt())).thenReturn("");
        PromptContextService prompt = mock(PromptContextService.class);
        when(prompt.buildSummary(anyString())).thenReturn("");
        when(prompt.buildContextSummary(anyString())).thenReturn("");
        ChatServiceImpl service = new ChatServiceImpl();
        ReflectionTestUtils.setField(service, "chatHistoryService", history);
        ReflectionTestUtils.setField(service, "contentSafetyService", safety);
        ReflectionTestUtils.setField(service, "agentOrchestrator", orchestrator);
        ReflectionTestUtils.setField(service, "agentMetricsService", new AgentMetricsService());
        ReflectionTestUtils.setField(service, "learningMemoryService", memory);
        ReflectionTestUtils.setField(service, "promptContextService", prompt);
        var operations = mock(demo16.backend.service.chat.OperationRequestService.class);
        when(operations.claimChat(any())).thenAnswer(call -> {
            var row = new demo16.backend.entity.OperationRequest();
            row.setStudentId("synthetic"); row.setScope("CHAT"); row.setRequestId("safety");
            return new demo16.backend.service.chat.OperationRequestService.Claim(row, false);
        });
        doAnswer(call -> { history.saveResponse("synthetic", "safety", call.getArgument(1)); return null; }).when(operations).completeChat(any(), any());
        ReflectionTestUtils.setField(service, "operationRequests", operations);
        CurrentUser user = mock(CurrentUser.class);
        when(user.requiredStudentId()).thenReturn("synthetic");
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            ChatController controller = new ChatController();
            ReflectionTestUtils.setField(controller, "chatService", service);
            ReflectionTestUtils.setField(controller, "currentUser", user);
            ReflectionTestUtils.setField(controller, "chatSseExecutor", (Executor) Runnable::run);
            ReflectionTestUtils.setField(controller, "sseHeartbeatScheduler", scheduler);
            ReflectionTestUtils.setField(controller, "sseTimeoutSeconds", 180L);
            ReflectionTestUtils.setField(controller, "sseHeartbeatSeconds", 15L);
            MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
            var pending = mvc.perform(post("/api/chat/send/stream").contentType("application/json")
                    .content("{\"sessionId\":\"safety\",\"content\":\"解释虚拟语气\"}")).andReturn();
            var result = mvc.perform(asyncDispatch(pending)).andReturn();
            assertEquals(200, result.getResponse().getStatus());
            String wire = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            StringBuilder visible = new StringBuilder();
            ChatResponseDTO done = null;
            for (String frame : wire.split("\\r?\\n\\r?\\n")) {
                String data = frame.lines().filter(s -> s.startsWith("data:"))
                        .map(s -> s.substring(5).replaceFirst("^ ", "")).reduce((a, b) -> a + "\n" + b).orElse("");
                if (frame.startsWith("event:token")) visible.append(JSON.parseObject(data, String.class));
                if (frame.startsWith("event:done")) done = JSON.parseObject(data, ChatResponseDTO.class);
            }
            assertNotNull(done);
            assertFalse(visible.toString().contains("SIMULATED_KEY"));
            assertFalse(visible.toString().contains("private draft"));
            assertFalse(visible.toString().contains("NullPointerException"));
            assertEquals(done.getContent(), visible.toString());
            verify(history).saveResponse(eq("synthetic"), eq("safety"), any());
            Files.writeString(Path.of("target/p0-safety-wire.txt"), wire, StandardCharsets.UTF_8);
        } finally {
            scheduler.shutdownNow();
        }
    }

    private AgentLlmClient.LlmResult text(String content) {
        return new AgentLlmClient.LlmResult(true, "stop", content,
                Map.of("role", "assistant", "content", content), List.of(), false, null);
    }
}
