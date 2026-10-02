package demo16.backend.dto;

import lombok.Data;
import java.util.List;

@Data
public class LearningPathDTO {
    private String targetKnowledgeId;
    private String targetKnowledgeName;
    private List<PathStepDTO> steps;
    private Integer totalEstimatedHours;
    private String summary;
}