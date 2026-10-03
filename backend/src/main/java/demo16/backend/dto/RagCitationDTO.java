package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * RAG 引用条目：一条被检索命中、可供回答引用的学习资料。
 *
 * <p>携带 id/source/sourceUrl 等元数据，前端据此渲染「参考来源」卡片，
 * 让"AI 的回答来自资料库里的哪条材料"可追溯。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RagCitationDTO {

    /** 资料ID */
    private Long id;

    /** 资料标题 */
    private String title;

    /** 资料类型：READING/LISTENING/GRAMMAR/TRANSCRIPT */
    private String materialType;

    /** 主题 */
    private String topic;

    /** 难度 1-5 */
    private Integer difficulty;

    /** 来源描述 */
    private String source;

    /** 来源链接 */
    private String sourceUrl;

    /** 内容摘录（截断至约 250 字），供前端折叠展示 */
    private String snippet;

    /**
     * 相关度得分：关键词路径为多维打分（标题/主题/标签/内容 + 热度），
     * 向量路径暂无独立相似度值、兜底热门路径无相关性 —— 两者为 null。
     */
    private Double score;
}
