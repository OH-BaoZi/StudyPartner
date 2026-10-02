package demo16.backend.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class SpeakingTestDTO {
    private List<Map<String, Object>> prompts;
}