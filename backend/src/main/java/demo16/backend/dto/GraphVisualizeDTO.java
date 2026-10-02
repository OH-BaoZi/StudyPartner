package demo16.backend.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class GraphVisualizeDTO {
    private List<GraphNodeDTO> nodes;
    private List<GraphEdgeDTO> edges;
    private List<String> categories;     // 用于分类着色
    private Map<String, Object> stats;  // 统计：各类型数量、掌握率等
}