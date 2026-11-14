package demo16.backend.vo.student;

import demo16.backend.entity.StudentProfile;
import lombok.Data;

import java.time.LocalDate;

@Data
public class StudentProfileVO {
    private String studentId;
    private String examType;
    private Integer targetScore;
    private LocalDate deadline;
    private Integer vocabularyScore;
    private Integer grammarScore;
    private Integer readingScore;
    private Integer listeningScore;
    private Integer writingScore;
    private Integer speakingScore;
    private Integer vocabularyCount;
    private Integer dailyMinutes;
    private Integer weeklyDays;
    private String weaknesses;
    private String strengths;
    private String learningStyle;
    private Boolean active;
    private String diagnosedAt;
    private String profileJson;

    public static StudentProfileVO from(StudentProfile source) {
        if (source == null) return null;
        StudentProfileVO target = new StudentProfileVO();
        target.studentId = source.getStudentId();
        target.examType = source.getExamType();
        target.targetScore = source.getTargetScore();
        target.deadline = source.getDeadline();
        target.vocabularyScore = source.getVocabularyScore();
        target.grammarScore = source.getGrammarScore();
        target.readingScore = source.getReadingScore();
        target.listeningScore = source.getListeningScore();
        target.writingScore = source.getWritingScore();
        target.speakingScore = source.getSpeakingScore();
        target.vocabularyCount = source.getVocabularyCount();
        target.dailyMinutes = source.getDailyMinutes();
        target.weeklyDays = source.getWeeklyDays();
        target.weaknesses = source.getWeaknesses();
        target.strengths = source.getStrengths();
        target.learningStyle = source.getLearningStyle();
        target.profileJson = source.getProfileJson();
        target.active = source.getIsActive();
        target.diagnosedAt = source.getDiagnosedAt() == null ? null : source.getDiagnosedAt().toString();
        return target;
    }
}
