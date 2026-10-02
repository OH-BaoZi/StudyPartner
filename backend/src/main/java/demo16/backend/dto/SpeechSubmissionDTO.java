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
    private Double pronunciationScore;  // 前端粗略发音分
    private Double fluencyScore;        // 前端粗略流利度分
    private String suggestion;          // AI 反馈建议
}
