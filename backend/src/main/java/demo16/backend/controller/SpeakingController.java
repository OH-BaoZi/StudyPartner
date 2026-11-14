package demo16.backend.controller;

import demo16.backend.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/learning")
public class SpeakingController {
    private final LearningController delegate;
    public SpeakingController(LearningController delegate) { this.delegate = delegate; }
    @GetMapping("/speaking/topic")
    public Result topic(@RequestParam(required = false) String studentId,
                        @RequestParam(required = false) String taskName) { return delegate.generateSpeakingTopic(studentId, taskName); }
    @PostMapping("/speaking/evaluate")
    public Result evaluate(@RequestBody Map<String, Object> body) { return delegate.evaluateSpeaking(body); }
    @PostMapping("/speaking/submit")
    public Result submit(@RequestBody demo16.backend.dto.SpeechSubmissionDTO dto) { return delegate.submitSpeech(dto); }
}

