package demo16.backend.service.chat;

import demo16.backend.dto.SessionSummaryDTO;
import demo16.backend.entity.ChatHistory;

import java.util.List;

public interface ChatHistoryService {
    List<ChatHistory> getByStudentAndSession(String studentId, String sessionId);
    List<SessionSummaryDTO> getSessionList(String studentId);
    void save(String studentId, String sessionId, String role, String content, String intent);
}
