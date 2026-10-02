package demo16.backend.dto;

import lombok.Data;

@Data
public class GraphEdgeDTO {
    private String source;    // 起点知识ID
    private String target;    // 终点知识ID
    private String relation;  // PREREQUISITE/SUCCESSOR/RELATED
    private String label;     // 边标签
}