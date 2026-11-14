package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.StartTaskDTO;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.LearningTaskResultService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/learning")
public class LearningTaskController {
    private final LearningController delegate;
    private final LearningTaskResultService results;
    private final CurrentUser currentUser;
    public LearningTaskController(LearningController delegate, LearningTaskResultService results, CurrentUser currentUser) {
        this.delegate = delegate;
        this.results = results;
        this.currentUser = currentUser;
    }
    @GetMapping("/task/{taskId}/result")
    public Result completedResult(@PathVariable Long taskId) {
        return Result.success(results.getCompletedResult(taskId, currentUser.requiredStudentId()));
    }
    @PostMapping("/start")
    public Result start(@RequestBody StartTaskDTO dto) { return delegate.startTask(dto); }
    @PostMapping("/submit")
    public Result submit(@RequestBody SubmitTaskDTO dto) { return delegate.submitTask(dto); }
}
