package demo16.backend.controller;

import demo16.backend.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/learning")
public class ListeningController {
    private final LearningController delegate;
    public ListeningController(LearningController delegate) { this.delegate = delegate; }
    @GetMapping("/listening/materials")
    public Result getMaterials(@RequestParam(required = false, defaultValue = "CET4") String category) { return delegate.getListeningMaterials(category); }
    @GetMapping("/listening/years")
    public Result getYears() { return delegate.getListeningYears(); }
    @GetMapping("/listening/material/{id}")
    public Result getMaterial(@PathVariable Long id) { return delegate.getMaterialDetail(id); }
    @PostMapping("/listening/generate-questions")
    public Result generate(@RequestBody Map<String, Object> body) { return delegate.generateListeningQuestions(body); }
    @PostMapping("/listening/evaluate-answers")
    public Result evaluate(@RequestBody Map<String, Object> body) { return delegate.evaluateListeningAnswers(body); }
    @PostMapping("/listening/submit-free")
    public Result submit(@RequestBody Map<String, Object> body) { return delegate.submitFreeListening(body); }
}

