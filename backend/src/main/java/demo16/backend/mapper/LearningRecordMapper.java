package demo16.backend.mapper;

import demo16.backend.entity.LearningRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.time.LocalDateTime;

@Mapper
public interface LearningRecordMapper {

    int insertRecord(LearningRecord record);

    LearningRecord selectLatestByTaskAndStudent(Long taskId, String studentId);

    List<LearningRecord> selectByStudentId(@Param("studentId") String studentId);

    List<LearningRecord> selectByStudentAndType(@Param("studentId") String studentId, @Param("taskType") String taskType);

    List<LearningRecord> selectRecentByStudent(@Param("studentId") String studentId, @Param("limit") int limit);

    List<LearningRecord> selectForReport(@Param("studentId") String studentId,
                                       @Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end);

    /** 统计 studentId 的全部记录数（用于计算完成率） */
    int countByStudent(@Param("studentId") String studentId);

    /** 按 taskType 分组统计 */
    List<java.util.Map<String, Object>> statsByType(@Param("studentId") String studentId);

    /** 按周统计（最近8周） */
    List<java.util.Map<String, Object>> statsByWeek(@Param("studentId") String studentId);

    /** 按天统计（最近7天） */
    List<java.util.Map<String, Object>> statsByDay(@Param("studentId") String studentId);

    /** 查询有学习记录的所有日期，用于计算连续天数 */
    List<String> selectDistinctDates(@Param("studentId") String studentId);
}
