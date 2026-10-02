package demo16.backend.function;

import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;

import java.util.Map;
import java.util.Objects;

public interface LearningTool extends demo16.backend.application.learning.LearningCapability {

    //准备学习材料/题目
    TaskResultDTO prepare(PlanTask task, StudentProfile profile);

    default TaskResultDTO prepare(PlanTask task) {
        return prepare(task, null);
    }

    //评估学生提交的答案
    Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto);
}
