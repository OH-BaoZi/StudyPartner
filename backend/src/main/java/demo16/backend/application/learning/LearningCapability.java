package demo16.backend.application.learning;

import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;

import java.util.Map;

/** 面向普通业务流程的学习能力，不参与 Agent Function Calling schema。 */
public interface LearningCapability {
    TaskResultDTO prepare(PlanTask task, StudentProfile profile);
    Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto);
}
