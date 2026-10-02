package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 学习材料表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LearningMaterial {
    private Long id;
    private String title;
    private String materialType; // READING/LISTENING/GRAMMAR/TRANSCRIPT
    private String content;
    private String contentHtml;
    private String audioUrl;
    private Integer audioDuration; // 秒
    private Integer difficulty; // 1-5
    private String category;
    private String topic;
    private String tags; // JSON类型
    private String source;
    private String sourceUrl;
    private Integer viewCount;
    private Integer usageCount;
    private Boolean isPublished;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}