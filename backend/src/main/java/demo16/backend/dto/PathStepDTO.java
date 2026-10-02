package demo16.backend.dto;

import lombok.Data;

@Data
public class PathStepDTO {
    private Integer step;
    private String knowledgeId;
    private String knowledgeName;
    private Integer difficulty;
    private String reason;
}