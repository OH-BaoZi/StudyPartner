package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.FreePracticeSubmitDTO;
import demo16.backend.dto.RestartListeningTaskDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.ListeningTaskRestartService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/learning")
public class ListeningController {
    private final LearningController delegate;
    private final ListeningTaskRestartService restarts;
    private final CurrentUser currentUser;
    public ListeningController(LearningController delegate, ListeningTaskRestartService restarts, CurrentUser currentUser) {
        this.delegate = delegate;
        this.restarts = restarts;
        this.currentUser = currentUser;
    }
    @PostMapping("/listening/restart")
    public Result restart(@RequestBody RestartListeningTaskDTO body) {
        return Result.success(restarts.restart(currentUser.requiredStudentId(), body));
    }
    @GetMapping("/listening/materials")
    public Result getMaterials(@RequestParam(required = false, defaultValue = "CET4") String category) { return delegate.getListeningMaterials(category); }
    @GetMapping("/listening/years")
    public Result getYears() { return delegate.getListeningYears(); }
    @GetMapping("/listening/material/{id}")
    public Result getMaterial(@PathVariable Long id) { return delegate.getMaterialDetail(id); }
    @PostMapping("/listening/generate-questions")
    public Result generate(@RequestBody Map<String, Object> body) { return delegate.generateListeningQuestions(body); }
    @PostMapping("/listening/evaluate-answers")
    public Result evaluate(@RequestBody FreePracticeSubmitDTO body) { return delegate.evaluateListeningAnswers(body); }
    @PostMapping("/listening/submit-free")
    public Result submit(@RequestBody FreePracticeSubmitDTO body) { return delegate.submitFreeListening(body); }
}

