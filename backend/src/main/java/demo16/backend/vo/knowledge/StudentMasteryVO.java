package demo16.backend.vo.knowledge;

import demo16.backend.entity.StudentKnowledgeMastery;
import lombok.Data;

@Data
public class StudentMasteryVO {
    private String knowledgeId;
    private Integer masteryLevel;
    private Integer attemptCount;
    private Integer correctCount;
    private String lastPracticedAt;

    public static StudentMasteryVO from(StudentKnowledgeMastery source) {
        if (source == null) return null;
        StudentMasteryVO target = new StudentMasteryVO();
        target.knowledgeId = source.getKnowledgeId();
        target.masteryLevel = source.getMasteryLevel();
        target.attemptCount = source.getAttemptCount();
        target.correctCount = source.getCorrectCount();
        target.lastPracticedAt = source.getLastPracticedAt() == null ? null : source.getLastPracticedAt().toString();
        return target;
    }
}
