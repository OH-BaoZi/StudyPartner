package demo16.backend.service.chat;

import demo16.backend.dto.SessionSummaryDTO;
import demo16.backend.entity.ChatHistory;
import demo16.backend.mapper.ChatHistoryMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ChatHistoryServiceImpl implements ChatHistoryService {
    private final ChatHistoryMapper mapper;
    public ChatHistoryServiceImpl(ChatHistoryMapper mapper) { this.mapper = mapper; }
    @Override public List<ChatHistory> getByStudentAndSession(String studentId, String sessionId) {
        return mapper.selectByStudentAndSession(studentId, sessionId);
    }
    @Override public List<SessionSummaryDTO> getSessionList(String studentId) { return mapper.selectSessionListByStudentId(studentId); }
    @Override public void save(String studentId, String sessionId, String role, String content, String intent) {
        ChatHistory history = new ChatHistory();
        history.setStudentId(studentId);
        history.setSessionId(sessionId);
        history.setRole(role);
        history.setContent(content);
        history.setIntent(intent);
        history.setCreatedAt(LocalDateTime.now());
        mapper.insert(history);
    }
    @Override public void saveResponse(String studentId, String sessionId, demo16.backend.dto.ChatResponseDTO response) {
        ChatHistory history = new ChatHistory();
        history.setStudentId(studentId); history.setSessionId(sessionId);
        history.setRole("assistant"); history.setContent(response.getContent()); history.setIntent("agent");
        history.setMetadata(com.alibaba.fastjson2.JSON.toJSONString(response));
        history.setCreatedAt(LocalDateTime.now()); mapper.insert(history);
    }
}
