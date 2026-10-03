package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.*;
import demo16.backend.entity.ChatHistory;
import demo16.backend.service.ChatService;
import demo16.backend.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CompletableFuture;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Slf4j
@RequestMapping("/api/chat")
public class ChatController {

    @Autowired
    private ChatService chatService;
    @Autowired
    private CurrentUser currentUser;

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

    /** Agent 对话 SSE 流式接口。事件类型：phase、token、done、error。 */
    @PostMapping(value = "/send/stream", produces = "text/event-stream")
    public SseEmitter sendMessageStream(@RequestBody ChatRequestDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        // 写确认标志必须在请求线程上解析；异步线程没有请求上下文
        final boolean writeConfirmed = currentUser.agentWriteConfirmed();
        SseEmitter emitter = new SseEmitter(120_000L);
        log.info("开始聊天 SSE：studentId={}, sessionId={}, contentLength={}",
                dto.getStudentId(), dto.getSessionId(), dto.getContent() == null ? 0 : dto.getContent().length());
        emitter.onTimeout(() -> log.warn("聊天 SSE 超时：studentId={}, sessionId={}", dto.getStudentId(), dto.getSessionId()));
        emitter.onCompletion(() -> log.info("聊天 SSE 完成：studentId={}, sessionId={}", dto.getStudentId(), dto.getSessionId()));
        CompletableFuture.runAsync(() -> {
            try {
                ChatResponseDTO response = chatService.handleMessageStream(dto,
                        new demo16.backend.agent.AgentOrchestrator.StreamListener() {
                    @Override
                    public void onPhase(String phase) throws RuntimeException {
                        try { emitter.send(SseEmitter.event().name("phase").data(phase)); }
                        catch (Exception e) { throw new RuntimeException(e); }
                    }

                    @Override
                    public void onToken(String token) throws RuntimeException {
                        try { emitter.send(SseEmitter.event().name("token").data(token)); }
                        catch (Exception e) { throw new RuntimeException(e); }
                    }
                }, writeConfirmed);
                log.info("聊天 SSE 返回完成：studentId={}, sessionId={}, contentLength={}, agentUsed={}",
                        dto.getStudentId(), response.getSessionId(),
                        response.getContent() == null ? 0 : response.getContent().length(), response.getAgentUsed());
                emitter.send(SseEmitter.event().name("done").data(response, MediaType.APPLICATION_JSON));
                emitter.complete();
            } catch (Exception e) {
                log.error("聊天 SSE 流式响应失败", e);
                try {
                    emitter.send(SseEmitter.event().name("error").data("服务暂时不可用，请稍后重试"));
                } catch (Exception ignored) {
                    // emitter 已关闭时忽略二次发送错误
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }
    //上传文件并诊断（仅学情诊断页使用）
    @PostMapping("/upload")
    public Result uploadAndDiagnose(@ModelAttribute UploadDiagnoseDTO dto){
        ChatResponseDTO resp = chatService.handleFileDiagnosis(dto);
        return Result.success(resp);
    }

    //上传文件进行聊天（AI学伴对话使用，不触发学情诊断）
    @PostMapping("/upload-file")
    public Result uploadFile(@ModelAttribute UploadDiagnoseDTO dto){
        ChatResponseDTO resp = chatService.handleFileUpload(dto);
        return Result.success(resp);
    }

    //提交小测答案
    @PostMapping("/quiz/submit")
    public Result submitQuiz(@RequestBody QuizSubmitDTO dto){
        ChatResponseDTO resp = chatService.handleQuizSubmit(dto);
        return Result.success(resp);
    }

    //获取聊天记录
    @GetMapping("/history/{sesssionId}")
    public Result getHistory(@PathVariable String sesssionId){
        List<ChatHistory> history = chatService.getHistroy(sesssionId);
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

