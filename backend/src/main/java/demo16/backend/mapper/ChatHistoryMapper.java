package demo16.backend.mapper;

import demo16.backend.dto.SessionSummaryDTO;
import demo16.backend.entity.ChatHistory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ChatHistoryMapper {
    List<ChatHistory> selectByStudentAndSession(@Param("studentId") String studentId,
                                                @Param("sessionId") String sessionId);

    void insert(ChatHistory history);

    List<SessionSummaryDTO> selectSessionListByStudentId(String studentId);
}
