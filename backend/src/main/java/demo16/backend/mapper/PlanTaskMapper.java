package demo16.backend.mapper;

import demo16.backend.entity.PlanTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface PlanTaskMapper {

    int insertTask(PlanTask task);
    int updateDefinitionOwned(PlanTask task);

    int batchInsertTasks(@Param("tasks") List<PlanTask> tasks);

    List<PlanTask> selectTodayTasks(@Param("studentId") String studentId,
                                    @Param("weekNumber") Integer weekNumber,
                                    @Param("dayNumber") Integer dayNumber);

    PlanTask selectById(@Param("id") Long id);

    PlanTask selectByIdAndStudentId(@Param("id") Long id, @Param("studentId") String studentId);
    PlanTask selectOwnedForUpdate(@Param("id") Long id, @Param("studentId") String studentId);

    int updateTaskStatus(@Param("id") Long id,
                         @Param("status") String status,
                         @Param("score") Integer score);

    int updateTaskStatusOwned(@Param("id") Long id, @Param("studentId") String studentId,
                              @Param("status") String status, @Param("score") Integer score);

    int restartListeningTaskOwned(@Param("id") Long id, @Param("studentId") String studentId);

    List<PlanTask> selectByPlanId(@Param("planId") Long planId);

    List<PlanTask> selectByPlanIdAndType(@Param("planId") Long planId,
                                         @Param("taskType") String taskType,
                                         @Param("weekNumber") Integer weekNumber,
                                         @Param("dayNumber") Integer dayNumber,
                                         @Param("status") String status);

    List<PlanTask> selectByPlanIdAndTypeOwned(@Param("planId") Long planId,
                                              @Param("studentId") String studentId,
                                              @Param("taskType") String taskType,
                                              @Param("weekNumber") Integer weekNumber,
                                              @Param("dayNumber") Integer dayNumber,
                                              @Param("status") String status);

    List<Map<String, Object>> countByPlanGroupByType(@Param("planId") Long planId);

    List<Map<String, Object>> countByPlanAndStudentGroupByType(@Param("planId") Long planId,
                                                               @Param("studentId") String studentId);
}
