package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.common.StreamCancelledException;
import demo16.backend.dto.*;
import demo16.backend.entity.ChatHistory;
import demo16.backend.service.ChatService;
import demo16.backend.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Slf4j
@RequestMapping("/api/chat")
public class ChatController {

    @Autowired
    private ChatService chatService;
    @Autowired
    private CurrentUser currentUser;

    @Autowired
    @Qualifier("chatSseExecutor")
    private Executor chatSseExecutor;
    @Autowired
    private ScheduledExecutorService sseHeartbeatScheduler;

    /** SSE 连接超时（秒）：覆盖工具多轮调用 + 最终回答生成的总时长 */
    @Value("${agent.sse-timeout-seconds:180}")
    private long sseTimeoutSeconds;

    /** 心跳间隔（秒）：空隙帧保活代理连接，也让前端能区分"慢"与"死" */
    @Value("${agent.sse-heartbeat-seconds:15}")
    private long sseHeartbeatSeconds;

    //发送信息
    @PostMapping("/send")
    public Result sendMessage(@RequestBody ChatRequestDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        log.info("收到普通聊天请求：studentId={}, sessionId={}, contentLength={}",
                dto.getStudentId(), dto.getSessionId(), dto.getContent() == null ? 0 : dto.getContent().length());
        ChatResponseDTO resp = chatService.handleMessage(dto);
        log.info("普通聊天返回：sessionId={}, contentLength={}, agentUsed={}",
                resp.getSessionId(), resp.getContent() == null ? 0 : resp.getContent().length(), resp.getAgentUsed());
        return Result.success(resp);
    }

    /**
     * Agent 对话 SSE 流式接口。事件类型：phase、token、done、error、ping（心跳注释帧）。
     *
     * <p>取消机制：客户端断开/超时/用户停止都会把 cancelled 置位，下一次 token 回调抛出
     * {@link StreamCancelledException}，沿调用链让 Reactor 取消上游 LLM 订阅，停止 token 消耗。
     */
    @PostMapping(value = "/send/stream", produces = "text/event-stream")
    public SseEmitter sendMessageStream(@RequestBody ChatRequestDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        // 写确认标志必须在请求线程上解析；异步线程没有请求上下文
        final boolean writeConfirmed = currentUser.agentWriteConfirmed();
        SseEmitter emitter = new SseEmitter(sseTimeoutSeconds * 1000L);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        StringBuilder receivedTokens = new StringBuilder();
        ScheduledFuture<?> heartbeat = startHeartbeat(emitter, cancelled);
        log.info("开始聊天 SSE：studentId={}, sessionId={}, contentLength={}",
                dto.getStudentId(), dto.getSessionId(), dto.getContent() == null ? 0 : dto.getContent().length());
        emitter.onTimeout(() -> {
            cancelled.set(true);
            log.warn("聊天 SSE 超时：studentId={}, sessionId={}", dto.getStudentId(), dto.getSessionId());
        });
        emitter.onError(t -> {
            cancelled.set(true);
            log.warn("聊天 SSE 连接异常：sessionId={}，原因={}", dto.getSessionId(),
                    t == null ? "unknown" : t.getMessage());
        });
        emitter.onCompletion(() -> heartbeat.cancel(false));

        CompletableFuture.runAsync(() -> {
            try {
                ChatResponseDTO response = chatService.handleMessageStream(dto,
                        new demo16.backend.agent.AgentOrchestrator.StreamListener() {
                    @Override
                    public void onPhase(String phase) throws RuntimeException {
                        sendEvent(emitter, "phase", phase, cancelled, MediaType.TEXT_PLAIN);
                    }

                    @Override
                    public void onToken(String token) throws RuntimeException {
                        if (cancelled.get()) {
                            throw new StreamCancelledException();
                        }
                        sendEvent(emitter, "token", token, cancelled, MediaType.TEXT_PLAIN);
                        receivedTokens.append(token);
                    }
                }, writeConfirmed);
                log.info("聊天 SSE 返回完成：studentId={}, sessionId={}, contentLength={}, agentUsed={}",
                        dto.getStudentId(), response.getSessionId(),
                        response.getContent() == null ? 0 : response.getContent().length(), response.getAgentUsed());
                sendEvent(emitter, "done", response, cancelled, MediaType.APPLICATION_JSON);
                emitter.complete();
            } catch (StreamCancelledException e) {
                log.info("聊天 SSE 被取消（客户端断开/用户停止）：sessionId={}，已接收 {} 字符",
                        dto.getSessionId(), receivedTokens.length());
                savePartialAssistantQuietly(dto, receivedTokens);
                emitter.complete();
            } catch (Exception e) {
                log.error("聊天 SSE 流式响应失败", e);
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data(Map.of("code", "INTERNAL_ERROR", "message", "服务暂时不可用，请稍后重试"),
                                    MediaType.APPLICATION_JSON));
                } catch (Exception ignored) {
                    // emitter 已关闭时忽略二次发送错误
                }
                emitter.completeWithError(e);
            } finally {
                heartbeat.cancel(false);
            }
        }, chatSseExecutor);
        return emitter;
    }

    /** 单个 SSE 事件发送；连接已断/已取消时抛 {@link StreamCancelledException} 触发上游取消 */
    private void sendEvent(SseEmitter emitter, String name, Object data,
                           AtomicBoolean cancelled, MediaType mediaType) {
        if (cancelled.get()) {
            throw new StreamCancelledException();
        }
        try {
            emitter.send(SseEmitter.event().name(name).data(data, mediaType));
        } catch (Exception e) {
            cancelled.set(true);
            throw new StreamCancelledException("send failed: " + e.getMessage());
        }
    }

    /** 心跳：注释帧 `:ping`，不参与前端数据解析，仅保活代理链路与探活 */
    private ScheduledFuture<?> startHeartbeat(SseEmitter emitter, AtomicBoolean cancelled) {
        long interval = Math.max(5L, sseHeartbeatSeconds);
        return sseHeartbeatScheduler.scheduleAtFixedRate(() -> {
            if (cancelled.get()) {
                return;
            }
            try {
                emitter.send(SseEmitter.event().comment("ping"));
            } catch (Exception e) {
                cancelled.set(true);
                log.debug("心跳发送失败，判定连接断开：{}", e.getMessage());
            }
        }, interval, interval, TimeUnit.SECONDS);
    }

    /** 用户停止生成时，把已生成的部分回答落库，刷新后不丢内容 */
    private void savePartialAssistantQuietly(ChatRequestDTO dto, StringBuilder receivedTokens) {
        String partial = receivedTokens.toString();
        if (partial.isBlank() || dto.getSessionId() == null || dto.getSessionId().isBlank()) {
            return;
        }
        try {
            chatService.savePartialAssistant(dto.getStudentId(), dto.getSessionId(), partial);
        } catch (Exception e) {
            log.warn("保存部分回答失败：sessionId={}，{}", dto.getSessionId(), e.getMessage());
        }
    }
    //上传文件并诊断（仅学情诊断页使用）
    @PostMapping("/upload")
    public Result uploadAndDiagnose(@ModelAttribute UploadDiagnoseDTO dto){
        dto.setStudentId(currentUser.requiredStudentId());
        ChatResponseDTO resp = chatService.handleFileDiagnosis(dto);
        return Result.success(resp);
    }

    //上传文件进行聊天（AI学伴对话使用，不触发学情诊断）
    @PostMapping("/upload-file")
    public Result uploadFile(@ModelAttribute UploadDiagnoseDTO dto){
        dto.setStudentId(currentUser.requiredStudentId());
        ChatResponseDTO resp = chatService.handleFileUpload(dto);
        return Result.success(resp);
    }

    //提交小测答案
    @PostMapping("/quiz/submit")
    public Result submitQuiz(@RequestBody QuizSubmitDTO dto){
        dto.setStudentId(currentUser.requiredStudentId());
        ChatResponseDTO resp = chatService.handleQuizSubmit(dto);
        return Result.success(resp);
    }

    //获取聊天记录
    @GetMapping("/history/{sesssionId}")
    public Result getHistory(@PathVariable String sesssionId){
        List<ChatHistory> history = chatService.getHistory(currentUser.requiredStudentId(), sesssionId);
        return Result.success(history);
    }
    
    //获取历史
    @GetMapping("/sessions/{studentId}")
    public Result getSessions(@PathVariable String studentId){
        studentId = currentUser.requiredStudentId();
        log.info("获取历史聊天栏, studentId: {}", studentId);
        List<SessionSummaryDTO> sessions = chatService.getSessionList(studentId);
        log.info("查询到 {} 条会话", sessions != null ? sessions.size() : 0);
        return Result.success(sessions);
    }


    
}

