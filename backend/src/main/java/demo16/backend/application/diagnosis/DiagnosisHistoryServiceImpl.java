package demo16.backend.application.diagnosis;

import demo16.backend.entity.StudentDiagnosisHistory;
import demo16.backend.mapper.StudentDiagnosisHistoryMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DiagnosisHistoryServiceImpl implements DiagnosisHistoryService {
    private final StudentDiagnosisHistoryMapper mapper;
    public DiagnosisHistoryServiceImpl(StudentDiagnosisHistoryMapper mapper) { this.mapper = mapper; }
    @Override public List<StudentDiagnosisHistory> getByStudent(String studentId, int limit) {
        return mapper.selectByStudent(studentId, Math.min(Math.max(limit, 1), 100));
    }
    @Override public void save(StudentDiagnosisHistory history) { mapper.insert(history); }
}
