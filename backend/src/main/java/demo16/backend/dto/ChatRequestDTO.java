package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonProperty;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChatRequestDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;    // 服务端从 Token 注入
    private String sessionId;    // 会话ID
    private String content;      // 消息内容
    private String intent;       // 意图（可选）
    /**
     * 兼容旧客户端的重试标记；普通聊天以 requestId 账本进行消息与写工具去重。
     */
    private Boolean retry;
    /** 一次用户发送及其重试共用；不同内容不得复用。 */
    private String requestId;
}
