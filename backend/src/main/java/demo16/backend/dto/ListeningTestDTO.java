package demo16.backend.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class ListeningTestDTO {
    private String audioUrl;
    private String audioTitle;
    private List<Map<String, Object>> questions;
    private Long materialId;
    private String mode;
    private String message;
}
