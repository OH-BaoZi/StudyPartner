package demo16.backend.mapper;

import demo16.backend.entity.LearningPlan;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LearningPlanMapper {
    LearningPlan selectPlanByStudentId(String studentId);
    LearningPlan selectActiveForUpdate(String studentId);
    LearningPlan selectOwnedForUpdate(@Param("planId") Long planId, @Param("studentId") String studentId);
    int deactivateAllOwned(String studentId);
    int updateContentOwned(LearningPlan plan);

    void insertPlan(LearningPlan plan);

    List<LearningPlan> selectHistoryPlan(String studentId);

    LearningPlan selectDetailById(Long planId);

    LearningPlan selectDetailByIdAndStudentId(@Param("planId") Long planId,
                                               @Param("studentId") String studentId);

    void deactivatePlan(Long id);

    LearningPlan selectPlanById(Long planId);

    void updatePlanProgess(Long planId, Integer progress);

    void updatePlanJson(Long planId, String planJson);

    int updatePlanProgressOwned(@Param("planId") Long planId, @Param("studentId") String studentId,
                                @Param("progress") Integer progress);

    int updatePlanJsonOwned(@Param("planId") Long planId, @Param("studentId") String studentId,
                            @Param("planJson") String planJson);

    int deactivatePlanOwned(@Param("planId") Long planId, @Param("studentId") String studentId);
}
