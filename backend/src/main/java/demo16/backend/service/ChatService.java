package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.ChatHistory;
import demo16.backend.agent.AgentOrchestrator;

import java.util.List;

public interface ChatService {
    ChatResponseDTO handleMessage(ChatRequestDTO dto);

    /**
     * Agent 流式对话。
     *
     * @param writeConfirmed 请求线程上解析好的写操作确认标志。
     *                       异步执行线程没有请求上下文，必须在进入异步前于请求线程取值。
     */
    ChatResponseDTO handleMessageStream(ChatRequestDTO dto, AgentOrchestrator.StreamListener listener,
                                        boolean writeConfirmed);

    ChatResponseDTO handleFileDiagnosis(UploadDiagnoseDTO dto);

    ChatResponseDTO handleFileUpload(UploadDiagnoseDTO dto);

    ChatResponseDTO handleQuizSubmit(QuizSubmitDTO dto);

    /**
     * 流式被取消时保存已生成的部分回答（仅落库留痕，不触发画像重估等后续链路）。
     */
    void savePartialAssistant(String studentId, String sessionId, String content);

    List<ChatHistory> getHistory(String studentId, String sessionId);

    List<SessionSummaryDTO> getSessionList(String studentId);
}
