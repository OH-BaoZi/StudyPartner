package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 知识图谱表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class KnowledgeGraph {
    private Long id;
    private String knowledgeId;
    private String knowledgeName;
    private String knowledgeType; // GRAMMAR/VOCABULARY/SKILL/STRATEGY
    private String parentId;
    private String prerequisites; // JSON类型
    private String successors; // JSON类型
    private String related; // JSON类型
    private String description;
    private Integer difficulty; // 1-5
    private BigDecimal estimatedHours;
    private Integer recommendedOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}