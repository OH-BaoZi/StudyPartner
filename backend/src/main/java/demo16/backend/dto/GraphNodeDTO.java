package demo16.backend.dto;

import lombok.Data;

@Data
public class GraphNodeDTO {
    private String id;            // 知识点ID
    private String name;          // 知识点名称
    private String type;          // 类型
    private Integer difficulty;   // 难度
    private String description;
    private Double x;             // 坐标（可选）
    private Double y;
    private String symbolSize;    // 节点大小（根据掌握度调整）
    private String category;      // 类别（用于分组着色）
    private Integer mastery;      // 学生掌握度 0-100（null 表示未练习过）
}