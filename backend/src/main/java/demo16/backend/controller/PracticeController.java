package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.FreePracticeSubmitDTO;
import demo16.backend.dto.VocabularyReviewDTO;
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
    public Result reviewResult(@RequestBody VocabularyReviewDTO body) { return delegate.submitVocabularyReviewResult(body); }
    @PostMapping("/vocabulary/generate-questions")
    public Result vocabularyQuestions(@RequestBody Map<String,Object> body) { return delegate.generateVocabularyQuestions(body); }
    @PostMapping("/vocabulary/submit-free")
    public Result vocabularySubmit(@RequestBody FreePracticeSubmitDTO body) { return delegate.submitVocabularyQuestions(body); }
    @GetMapping("/writing/generate-topic")
    public Result writing(@RequestParam(required = false) String studentId,
                          @RequestParam(required = false) String taskName,
                          @RequestParam(required = false) String previousDetail) {
        return delegate.generateWritingTopic(studentId, taskName, previousDetail);
    }
    @PostMapping("/grammar/generate-questions")
    public Result grammar(@RequestBody Map<String, Object> body) { return delegate.generateGrammarQuestions(body); }
    @PostMapping("/grammar/submit-free")
    public Result grammarSubmit(@RequestBody FreePracticeSubmitDTO body) { return delegate.submitFreeGrammar(body); }
    @PostMapping("/reading/generate-questions")
    public Result reading(@RequestBody Map<String, Object> body) { return delegate.generateReadingQuestions(body); }
    @PostMapping("/reading/submit-free")
    public Result readingSubmit(@RequestBody FreePracticeSubmitDTO body) { return delegate.submitFreeReading(body); }
    @PostMapping("/translation/generate-source")
    public Result translation(@RequestBody Map<String, Object> body) { return delegate.generateTranslationSource(body); }
}

