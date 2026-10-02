package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 题库表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class QuestionBank {
    private Long id;
    private Long materialId;
    private String questionType; // CHOICE/FILL/BLANK/MATCH/TRUE_FALSE/ESSAY
    private Integer difficulty; // 1-5
    private String stem;
    private String options; // JSON类型
    private String correctAnswer;
    private String analysis;
    private String analysisAudioUrl;
    private String knowledgePoint;
    private String knowledgeGraphId; // 关联知识图谱节点（需表中有 knowledge_graph_id 列）
    private String tags; // JSON类型
    private Integer usageCount;
    private BigDecimal correctRate;
    private Boolean isPublished;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}