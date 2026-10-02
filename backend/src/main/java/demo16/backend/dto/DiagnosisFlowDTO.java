package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DiagnosisFlowDTO {
    private String currentState;
    private Integer progress;          // 0-100
    private Map<String, Object> collectedData;
    private String question;            // 当前问题
    private Boolean isCompleted;
    private Long profileId;             // 完成后才有
    private Long planId;                // 完成后才有
    private String planName;            // 完成后才有
}