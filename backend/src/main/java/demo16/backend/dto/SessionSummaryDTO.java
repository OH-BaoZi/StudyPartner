package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SessionSummaryDTO {
    private String sessionId;
    private String title;
    private LocalDateTime updateTime;
    private Integer messageCount;
}