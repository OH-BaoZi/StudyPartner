package demo16.backend.mapper;

import demo16.backend.entity.LearningPlan;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface LearningPlanMapper {
    LearningPlan selectPlanByStudentId(String studentId);

    void insertPlan(LearningPlan plan);

    List<LearningPlan> selectHistoryPlan(String studentId);

    LearningPlan selectDetailById(Long planId);

    void deactivatePlan(Long id);

    LearningPlan selectPlanById(Long planId);

    void updatePlanProgess(Long planId, Integer progress);

    void updatePlanJson(Long planId, String planJson);
}
