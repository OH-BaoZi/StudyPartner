package demo16.backend.dto;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 口语评测提交 DTO
 * 前端使用 Web Speech API 识别后，将识别文本和统计数据提交后端记录
 */
@Data
public class SpeechSubmissionDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;
    private Long taskId;
    private String transcript;          // Web Speech API 识别出的文本
    private Integer wordCount;          // 单词数
    private Integer durationSeconds;    // 实际录音时长（秒）
    private Double wpm;                 // 每分钟单词数
    private Double pronunciationScore;  // 兼容旧客户端字段，不作为评分依据
    private Double fluencyScore;        // 兼容旧客户端字段，不作为评分依据
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Integer transcriptScore;   // 仅服务端文本评价写入，不接受客户端评分
    private String suggestion;          // AI 反馈建议
}
