package demo16.backend.controller;

import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.ai.client.AiCancellation;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.StreamCancelledException;
import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.ChatService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatCancellationTest {
    private final ChatService service = mock(ChatService.class);
    private final CurrentUser user = mock(CurrentUser.class);
    private final ChatController controller = new ChatController();
    private final AtomicReference<String> identity = new AtomicReference<>("owner");
    private final List<Runnable> queued = new ArrayList<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    @BeforeEach void setup() {
        when(user.requiredStudentId()).thenAnswer(call -> identity.get());
        ReflectionTestUtils.setField(controller, "chatService", service);
        ReflectionTestUtils.setField(controller, "currentUser", user);
        ReflectionTestUtils.setField(controller, "chatSseExecutor", (Executor) queued::add);
        ReflectionTestUtils.setField(controller, "sseHeartbeatScheduler", scheduler);
        ReflectionTestUtils.setField(controller, "sseTimeoutSeconds", 180L);
        ReflectionTestUtils.setField(controller, "sseHeartbeatSeconds", 15L);
    }

    @AfterEach void cleanup() { scheduler.shutdownNow(); }

    private ChatRequestDTO request() {
        ChatRequestDTO dto = new ChatRequestDTO();
        dto.setStudentId("forged");
        dto.setSessionId("session");
        dto.setRequestId("request-1");
        dto.setContent("explain");
        return dto;
    }

    private boolean cancel() {
        return Boolean.TRUE.equals(((Map<?, ?>) controller.cancel("request-1").getData()).get("cancelled"));
    }

    @Test void streamingCancellationUsesAuthenticatedOwnerAndReleasesRequest() {
        when(service.handleMessageStream(any(), any(), eq(false))).thenAnswer(call -> {
            assertEquals("owner", ((ChatRequestDTO) call.getArgument(0)).getStudentId());
            AgentOrchestrator.StreamListener listener = call.getArgument(1);
            listener.checkActive();
            fail("cancelled request must stop before generation");
            return null;
        });
        controller.sendMessageStream(request());
        assertThrows(RequestConflictException.class, () -> controller.sendMessageStream(request()));
        identity.set("another-student");
        assertFalse(cancel());
        identity.set("owner");
        assertTrue(cancel());
        queued.remove(0).run();
        assertFalse(cancel(), "finished request must leave the active registry");
        verify(service, never()).savePartialAssistant(any(), any(), any());
        assertDoesNotThrow(() -> controller.sendMessageStream(request()));
    }

    @Test void serviceFailureAlsoReleasesStreamingRequest() {
        when(service.handleMessageStream(any(), any(), eq(false))).thenThrow(new IllegalStateException("offline"));
        controller.sendMessageStream(request());
        queued.remove(0).run();
        assertFalse(cancel());
        assertDoesNotThrow(() -> controller.sendMessageStream(request()));
    }

    @Test void cancellationAfterCommittedResponseDoesNotSaveDuplicatePartialHistory() {
        when(service.handleMessageStream(any(), any(), eq(false))).thenAnswer(call -> {
            AgentOrchestrator.StreamListener listener = call.getArgument(1);
            listener.onToken("checked answer");
            assertTrue(cancel());
            ChatResponseDTO response = new ChatResponseDTO();
            response.setContent("checked answer");
            response.setSessionId("session");
            return response;
        });
        controller.sendMessageStream(request());
        queued.remove(0).run();
        verify(service, never()).savePartialAssistant(any(), any(), any());
        assertFalse(cancel());
    }

    @Test void rejectedExecutorLeavesNoUncancellableRequest() {
        ReflectionTestUtils.setField(controller, "chatSseExecutor", (Executor) command -> {
            throw new java.util.concurrent.RejectedExecutionException("busy");
        });
        assertThrows(java.util.concurrent.RejectedExecutionException.class,
                () -> controller.sendMessageStream(request()));
        assertFalse(cancel());
    }

    @Test void ordinaryFallbackIsCancellableAndCleansThreadContext() {
        when(service.handleMessage(any())).thenAnswer(call -> {
            identity.set("another-student");
            assertFalse(cancel());
            identity.set("owner");
            assertTrue(cancel());
            AiCancellation.check();
            return new ChatResponseDTO();
        });
        assertThrows(StreamCancelledException.class, () -> controller.sendMessage(request()));
        assertFalse(cancel());
        assertDoesNotThrow(AiCancellation::check);
        doReturn(new ChatResponseDTO()).when(service).handleMessage(any());
        assertDoesNotThrow(() -> controller.sendMessage(request()));
    }
}
