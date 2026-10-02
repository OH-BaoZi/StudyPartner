package demo16.backend.application.diagnosis;

import demo16.backend.entity.StudentDiagnosisHistory;

import java.util.List;

public interface DiagnosisHistoryService {
    List<StudentDiagnosisHistory> getByStudent(String studentId, int limit);
    void save(StudentDiagnosisHistory history);
}
