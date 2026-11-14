package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.TaskQueryDTO;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/learning")
public class LearningPlanController {
    private final LearningController delegate;
    public LearningPlanController(LearningController delegate) { this.delegate = delegate; }
    @GetMapping("/tasks/today")
    public Result todayTasks() { return delegate.todayTasks(); }
    @GetMapping("/plan/{studentId}")
    public Result getPlanOverview(@PathVariable String studentId) { return delegate.getPlanOverview(studentId); }
    @GetMapping("/plan/{planId}/sections")
    public Result getSections(@PathVariable Long planId) { return delegate.getSections(planId); }
    @GetMapping("/section/tasks")
    public Result getTasksBySection(TaskQueryDTO query) { return delegate.getTasksBySection(query); }
    @GetMapping("/task/{taskId}")
    public Result getTaskDetail(@PathVariable Long taskId) { return delegate.getTaskDetail(taskId); }
    @GetMapping("/records/{studentId}")
    public Result getRecords(@PathVariable String studentId,
                             @RequestParam(required = false) Integer limit) {
        return delegate.getRecords(studentId, limit);
    }
    @GetMapping("/stats/{studentId}")
    public Result getLearningStats(@PathVariable String studentId) { return delegate.getLearningStats(studentId); }
}

