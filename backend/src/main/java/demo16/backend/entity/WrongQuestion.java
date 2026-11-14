package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 错题本记录。
 *
 * <p>来源：Agent 批改（AGENT_EVAL）/ 计划任务提交（TASK_SUBMIT）/
 * 单词训练（WORD_TRAIN）/ 手动或拍照录入（MANUAL）。
 * knowledge_id 由 KnowledgeNodeMatcher 按图谱节点名匹配填入，
 * 是「知识图谱节点关联错题」的地基。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WrongQuestion {

    public static final String SOURCE_AGENT_EVAL = "AGENT_EVAL";
    public static final String SOURCE_TASK_SUBMIT = "TASK_SUBMIT";
    public static final String SOURCE_WORD_TRAIN = "WORD_TRAIN";
    public static final String SOURCE_MANUAL = "MANUAL";

    public static final String STATUS_UNRESOLVED = "UNRESOLVED";
    public static final String STATUS_RESOLVED = "RESOLVED";

    private Long id;
    private String studentId;
    private String sourceType;
    /** 关联题库题目（可空，AI 生成的题没有） */
    private Long sourceQuestionId;
    /** 练习类型及原材料，听力回顾只使用服务端保存的关联。 */
    private String practiceType;
    private Long materialId;
    /** 查询时从已发布的听力材料读取，不写回错题表。 */
    private String materialTitle;
    private String audioUrl;
    private String listeningTranscript;
    private String stem;
    /** JSON 字符串 */
    private String options;
    private String userAnswer;
    private String correctAnswer;
    /** AI 错因分析 */
    private String analysis;
    private String knowledgeId;
    private String knowledgeName;
    /** 难度 1-5，未知为 null */
    private Integer difficulty;
    private String status;
    private Integer wrongCount;
    private LocalDateTime lastPracticedAt;
    /** 下次建议重练时间（答错/入库时 +1 天，重练答对清空）——SM-2 式错题复习调度 */
    private LocalDateTime dueAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
