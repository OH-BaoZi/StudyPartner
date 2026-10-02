package demo16.backend.controller;

import demo16.backend.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/learning")
public class PracticeController {
    private final LearningController delegate;
    public PracticeController(LearningController delegate) { this.delegate = delegate; }
    @GetMapping("/vocabulary/random")
    public Result words(@RequestParam(defaultValue = "CET4") String category,
                        @RequestParam(defaultValue = "10") Integer count) { return delegate.getRandomWords(category, count); }
    @GetMapping("/writing/generate-topic")
    public Result writing(@RequestParam(required = false) String studentId) { return delegate.generateWritingTopic(studentId); }
    @PostMapping("/grammar/generate-questions")
    public Result grammar(@RequestBody Map<String, Object> body) { return delegate.generateGrammarQuestions(body); }
    @PostMapping("/grammar/submit-free")
    public Result grammarSubmit(@RequestBody Map<String, Object> body) { return delegate.submitFreeGrammar(body); }
    @PostMapping("/reading/generate-questions")
    public Result reading(@RequestBody Map<String, Object> body) { return delegate.generateReadingQuestions(body); }
    @PostMapping("/reading/submit-free")
    public Result readingSubmit(@RequestBody Map<String, Object> body) { return delegate.submitFreeReading(body); }
    @PostMapping("/translation/generate-source")
    public Result translation(@RequestBody Map<String, Object> body) { return delegate.generateTranslationSource(body); }
}

