package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单个知识点掌握度的本次变化（批改回写后）。
 *
 * <p>before 为 null 表示该知识点首次记录掌握度。
 * 前端渲染「掌握度变化」卡片：`虚拟语气 40% → 20%`。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MasteryDeltaDTO {

    private String knowledgeId;

    /** 知识点显示名称（图谱节点名） */
    private String knowledgeName;

    /** 本次更新前的掌握度（0-100），首次记录时为 null */
    private Integer before;

    /** 本次更新后的掌握度（0-100） */
    private Integer after;

    /** 本次是否答对 */
    private Boolean correct;
}
