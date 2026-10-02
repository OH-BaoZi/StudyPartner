package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 对话历史表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChatHistory {
    private Long id;
    private String studentId;
    private String sessionId;
    private String role; // user/assistant/system
    private String content;
    private String intent; // diagnose/plan/learn/chat
    private String metadata; // JSON类型
    private LocalDateTime createdAt;
}