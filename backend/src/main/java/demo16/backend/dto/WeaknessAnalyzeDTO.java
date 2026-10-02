package demo16.backend.dto;

import lombok.Data;
import java.util.List;

@Data
public class WeaknessAnalyzeDTO {
    private Long studentId;
    private List<String> weaknesses;     // 薄弱知识点名称列表
    private List<String> weaknessTypes;  // 薄弱类型（如 GRAMMAR）
}