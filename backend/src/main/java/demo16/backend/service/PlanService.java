package demo16.backend.service;

import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.LearningPlan;

import java.util.List;

public interface PlanService {
    LearningPlan generatePlan(GeneratePlanDTO dto);

    List<LearningPlan> getHistoryPlans(String studentId);

    LearningPlan getPlanDetailById(Long planId, String studentId);

    void updatePlanProgress(Long planId, String studentId, Integer progress);

    LearningPlan adjustPlan(Long planId, String studentId, AdjustPlanDTO dto);

    LearningPlan regeneratePlan(String studentId, GeneratePlanDTO dto);

    void deletePlan(Long planId, String studentId);

    LearningPlan getTodayPlan(String studentId);
}
