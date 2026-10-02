package demo16.backend.vo.diagnosis;

import demo16.backend.entity.StudentDiagnosisHistory;
import lombok.Data;

@Data
public class DiagnosisHistoryVO {
    private Long id;
    private String studentId;
    private String source;
    private String examType;
    private Integer targetScore;
    private Integer vocabularyScore;
    private Integer grammarScore;
    private Integer readingScore;
    private Integer listeningScore;
    private Integer writingScore;
    private Integer speakingScore;
    private String weaknesses;
    private String strengths;
    private String diagnosedAt;

    public static DiagnosisHistoryVO from(StudentDiagnosisHistory source) {
        if (source == null) return null;
        DiagnosisHistoryVO target = new DiagnosisHistoryVO();
        target.id = source.getId();
        target.studentId = source.getStudentId();
        target.source = source.getSource();
        target.examType = source.getExamType();
        target.targetScore = source.getTargetScore();
        target.vocabularyScore = source.getVocabularyScore();
        target.grammarScore = source.getGrammarScore();
        target.readingScore = source.getReadingScore();
        target.listeningScore = source.getListeningScore();
        target.writingScore = source.getWritingScore();
        target.speakingScore = source.getSpeakingScore();
        target.weaknesses = source.getWeaknesses();
        target.strengths = source.getStrengths();
        target.diagnosedAt = source.getDiagnosedAt() == null ? null : source.getDiagnosedAt().toString();
        return target;
    }
}
