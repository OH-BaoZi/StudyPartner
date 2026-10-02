package demo16.backend.application.learning;

import demo16.backend.entity.LearningRecord;

import java.util.List;
import java.util.Map;

public interface LearningRecordService {
    int insert(LearningRecord record);
    int countByStudent(String studentId);
    List<LearningRecord> getRecentByStudent(String studentId, int limit);
    List<String> getDistinctDates(String studentId);
    List<Map<String, Object>> statsByType(String studentId);
    List<Map<String, Object>> statsByWeek(String studentId);
    List<Map<String, Object>> statsByDay(String studentId);
}
