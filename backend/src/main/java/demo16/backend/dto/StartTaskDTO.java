package demo16.backend.dto;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;

@Data
public class StartTaskDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;
    private Long taskId;
}
