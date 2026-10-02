package demo16.backend.service;

import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.LearningPlan;

import java.util.List;

public interface PlanService {
    LearningPlan generatePlan(GeneratePlanDTO dto);

    List<LearningPlan> getHistoryPlans(String studentId);

    LearningPlan getPlanDetailById(Long planId);

    void updatePlanProgress(Long planId, Integer progress);

    LearningPlan adjustPlan(Long planId, AdjustPlanDTO dto);

    LearningPlan regeneratePlan(String studentId, GeneratePlanDTO dto);

    void deletePlan(Long planId);

    LearningPlan getTodayPlan(String studentId);
}
