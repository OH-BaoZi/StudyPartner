package demo16.backend.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** Long-term memory extracted from a learning event or conversation. */
@Data
public class LearningMemory {
    private Long id;
    private String studentId;
    private String memoryType;
    private String sourceType;
    private String sourceId;
    private String summary;
    private String facts;
    private LocalDateTime createdAt;
}
