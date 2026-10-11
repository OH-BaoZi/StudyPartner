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

    /** SM-2 复习队列：到期词优先 + 新词补位 */
    @GetMapping("/vocabulary/review-queue")
    public Result reviewQueue(@RequestParam(defaultValue = "CET4") String category,
                              @RequestParam(defaultValue = "20") Integer size) { return delegate.getVocabularyReviewQueue(category, size); }

    /** 词训练结果回写：SM-2 调度 + 不认识的词进错题本 */
    @PostMapping("/vocabulary/review-result")
    public Result reviewResult(@RequestBody Map<String, Object> body) { return delegate.submitVocabularyReviewResult(body); }
    @GetMapping("/writing/generate-topic")
    public Result writing(@RequestParam(required = false) String studentId,
                          @RequestParam(required = false) String taskName) {
        return delegate.generateWritingTopic(studentId, taskName);
    }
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

