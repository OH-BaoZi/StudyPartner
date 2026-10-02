package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.StartTaskDTO;
import demo16.backend.dto.SubmitTaskDTO;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/learning")
public class LearningTaskController {
    private final LearningController delegate;
    public LearningTaskController(LearningController delegate) { this.delegate = delegate; }
    @PostMapping("/start")
    public Result start(@RequestBody StartTaskDTO dto) { return delegate.startTask(dto); }
    @PostMapping("/submit")
    public Result submit(@RequestBody SubmitTaskDTO dto) { return delegate.submitTask(dto); }
}
