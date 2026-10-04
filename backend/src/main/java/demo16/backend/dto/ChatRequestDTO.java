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
     * 前端自动重试/降级标记：为 true 时本次请求不重复落库用户消息
     * （流式失败前的尝试已保存过同一条用户消息，避免刷新后出现重复气泡）。
     */
    private Boolean retry;
}
