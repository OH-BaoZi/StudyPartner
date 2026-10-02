package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.ChatHistory;
import demo16.backend.agent.AgentOrchestrator;

import java.util.List;

public interface ChatService {
    ChatResponseDTO handleMessage(ChatRequestDTO dto);

    ChatResponseDTO handleMessageStream(ChatRequestDTO dto, AgentOrchestrator.StreamListener listener);

    ChatResponseDTO handleFileDiagnosis(UploadDiagnoseDTO dto);

    ChatResponseDTO handleFileUpload(UploadDiagnoseDTO dto);

    ChatResponseDTO handleQuizSubmit(QuizSubmitDTO dto);

    List<ChatHistory> getHistroy(String sesssionId);

    List<SessionSummaryDTO> getSessionList(String studentId);
}
