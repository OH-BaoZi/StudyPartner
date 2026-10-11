package demo16.backend.service;

import demo16.backend.entity.LearningPlan;

/** Coordinates the macro learning journey while atomic work stays in the ReAct agent. */
public interface LearningWorkflowStateService {
    void initialize(LearningPlan plan);
    void markAfterTask(Long planId, String studentId);
    void markAfterReflection(Long planId, String studentId);
}
