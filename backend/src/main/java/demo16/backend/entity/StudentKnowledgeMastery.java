package demo16.backend.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学生知识点掌握度（细粒度，按 knowledge_graph 节点追踪）
 */
@Data
public class StudentKnowledgeMastery {
    private Long id;
    private String studentId;
    private String knowledgeId;
    private Integer masteryLevel;       // 0-100
    private Integer attemptCount;       // 累计做题数
    private Integer correctCount;       // 累计做对数
    private LocalDateTime lastPracticedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
