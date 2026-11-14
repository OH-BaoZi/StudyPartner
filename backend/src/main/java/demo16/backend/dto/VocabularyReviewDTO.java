package demo16.backend.dto;

import lombok.Data;
import java.util.List;

@Data
public class VocabularyReviewDTO {
    private String requestId;
    private Long taskId;
    private List<Item> results;
    private boolean completed;
    private Integer duration;

    @Data
    public static class Item {
        private Long wordId;
        private Integer quality;
    }
}
