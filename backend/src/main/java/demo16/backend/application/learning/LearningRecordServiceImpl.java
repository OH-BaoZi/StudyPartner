package demo16.backend.application.learning;

import demo16.backend.entity.LearningRecord;
import demo16.backend.mapper.LearningRecordMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class LearningRecordServiceImpl implements LearningRecordService {
    private final LearningRecordMapper mapper;
    public LearningRecordServiceImpl(LearningRecordMapper mapper) { this.mapper = mapper; }
    @Override public int insert(LearningRecord record) { return mapper.insertRecord(record); }
    @Override public int countByStudent(String studentId) { return mapper.countByStudent(studentId); }
    @Override public List<LearningRecord> getRecentByStudent(String studentId, int limit) { return mapper.selectRecentByStudent(studentId, limit); }
    @Override public List<String> getDistinctDates(String studentId) { return mapper.selectDistinctDates(studentId); }
    @Override public List<Map<String, Object>> statsByType(String studentId) { return mapper.statsByType(studentId); }
    @Override public List<Map<String, Object>> statsByWeek(String studentId) { return mapper.statsByWeek(studentId); }
    @Override public List<Map<String, Object>> statsByDay(String studentId) { return mapper.statsByDay(studentId); }
}
