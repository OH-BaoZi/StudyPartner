package demo16.backend.controller;

import com.alibaba.fastjson2.JSON;
import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.ChatService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ChatControllerStreamingTest {
    @Test void invalidStreamClosesWithTypedErrorAndPreflightConflictUsesJson() throws Exception {
        ChatService service = mock(ChatService.class);
        CurrentUser user = mock(CurrentUser.class);
        when(user.requiredStudentId()).thenReturn("trusted");
        when(service.handleMessageStream(any(), any(), eq(false))).thenThrow(new IllegalArgumentException("会话标识不能超过32个字符"));
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            ChatController controller = new ChatController();
            ReflectionTestUtils.setField(controller, "chatService", service);
            ReflectionTestUtils.setField(controller, "currentUser", user);
            ReflectionTestUtils.setField(controller, "chatSseExecutor", (Executor) Runnable::run);
            ReflectionTestUtils.setField(controller, "sseHeartbeatScheduler", scheduler);
            ReflectionTestUtils.setField(controller, "sseTimeoutSeconds", 180L);
            ReflectionTestUtils.setField(controller, "sseHeartbeatSeconds", 15L);
            MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                    .setControllerAdvice(new demo16.backend.common.GlobalExceptionHandler()).build();
            MvcResult pending = mvc.perform(post("/api/chat/send/stream").contentType("application/json")
                    .content("{\"sessionId\":\"oversized\",\"requestId\":\"invalid-session\",\"content\":\"explain\"}"))
                    .andExpect(request().asyncStarted()).andReturn();
            String wire = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertTrue(wire.contains("event:error"));
            assertTrue(wire.contains("INVALID"));
            assertFalse(wire.contains("event:done"));

            List<Runnable> queued = new ArrayList<>();
            ReflectionTestUtils.setField(controller, "chatSseExecutor", (Executor) queued::add);
            controller.sendMessageStream(JSON.parseObject("{\"requestId\":\"busy\",\"content\":\"explain\"}", ChatRequestDTO.class));
            mvc.perform(post("/api/chat/send/stream").contentType("application/json")
                    .content("{\"requestId\":\"busy\",\"content\":\"explain\"}"))
                    .andExpect(status().isConflict()).andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.code").value(409));
            mvc.perform(post("/api/chat/send/stream").contentType("application/json")
                    .content("{\"requestId\":\"bad/id\",\"content\":\"explain\"}"))
                    .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.code").value(400));
        } finally { scheduler.shutdownNow(); }
    }

    @Test
    void actualSseFramesPreserveWhitespaceNewlinesAndJsonLikeTokens() throws Exception {
        ChatService service = mock(ChatService.class);
        CurrentUser user = mock(CurrentUser.class);
        when(user.requiredStudentId()).thenReturn("trusted");
        List<String> chunks = List.of("Hello ", " leading space", "\nnext\n", "true", "123", "🤖", "\tend");
        String expected = String.join("", chunks);
        when(service.handleMessageStream(any(), any(), eq(false))).thenAnswer(call -> {
            ChatRequestDTO request = call.getArgument(0);
            assertEquals("trusted", request.getStudentId());
            AgentOrchestrator.StreamListener listener = call.getArgument(1);
            listener.onPhase(" checking\n");
            chunks.forEach(listener::onToken);
            ChatResponseDTO response = new ChatResponseDTO();
            response.setContent(expected);
            response.setSessionId(request.getSessionId());
            return response;
        });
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
            MvcResult pending = mvc.perform(post("/api/chat/send/stream")
                    .contentType("application/json")
                    .content("{\"studentId\":\"forged\",\"sessionId\":\"test\",\"content\":\"explain\"}"))
                    .andExpect(request().asyncStarted()).andReturn();
            String wire = mvc.perform(asyncDispatch(pending)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            List<String> actual = new ArrayList<>();
            String finalContent = null;
            String phase = null;
            for (String frame : wire.split("\\r?\\n\\r?\\n")) {
                String event = "";
                List<String> data = new ArrayList<>();
                for (String line : frame.split("\\r?\\n")) {
                    if (line.startsWith("event:")) event = line.substring(6).trim();
                    if (line.startsWith("data:")) {
                        String value = line.substring(5);
                        data.add(value.startsWith(" ") ? value.substring(1) : value);
                    }
                }
                String payload = String.join("\n", data);
                if ("token".equals(event)) actual.add(JSON.parseObject(payload, String.class));
                if ("phase".equals(event)) phase = JSON.parseObject(payload, String.class);
                if ("done".equals(event)) finalContent = JSON.parseObject(payload).getString("content");
            }
            assertEquals(chunks, actual);
            assertEquals(" checking\n", phase);
            assertEquals(expected, String.join("", actual));
            assertEquals(expected, finalContent);
        } finally {
            scheduler.shutdownNow();
        }
    }
}
