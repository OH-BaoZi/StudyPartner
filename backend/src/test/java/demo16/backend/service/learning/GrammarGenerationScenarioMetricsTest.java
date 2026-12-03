package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.client.AiModelClient;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.AI.BusinessAiService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.spy;

class GrammarGenerationScenarioMetricsTest {
    @Test
    void fixedGrammarSamplesReportOutcomesRetriesAndObservedStages() {
        AiGenerationMetricsService metrics = new AiGenerationMetricsService();
        ScriptedModelClient model = new ScriptedModelClient();
        PromptContextService promptContext = org.mockito.Mockito.mock(PromptContextService.class);
        BusinessAiService businessAi = new BusinessAiService(model, promptContext);
        AIService ai = spy(new AIService());
        ReflectionTestUtils.setField(ai, "businessAiService", businessAi);
        doCallRealMethod().when(ai).callChatAPI(anyString(), anyString(), anyString());

        ObjectiveContentService content = new ObjectiveContentService(ai);
        ReflectionTestUtils.setField(content, "generationMetrics", metrics);

        StudentProfile cet4 = profile("CET4", 38);
        String tenseContext = "考试类型：CET4；画像薄弱项：时态；时态掌握度：35%；最近错题：时态（错 3 次）";
        model.enqueue(candidate("TENSE", "时态"), independentReview("TENSE"));
        var tenseResult = content.generateGrammar("时态专项", cet4, "student-a", tenseContext);
        assertTrue(tenseResult.getBooleanValue("reviewed"));
        assertEquals(8, tenseResult.getJSONArray("questions").size());

        StudentProfile cet6 = profile("CET6", 52);
        String subjunctiveContext = "考试类型：CET6；画像薄弱项：虚拟语气；虚拟语气掌握度：42%；最近错题：虚拟语气（错 2 次）";
        model.enqueue(candidate("SUBJUNCTIVE", "虚拟语气"), independentReview("SUBJUNCTIVE"));
        var subjunctiveResult = content.generateGrammar("虚拟语气专项", cet6, "student-b", subjunctiveContext);
        assertTrue(subjunctiveResult.getBooleanValue("reviewed"));
        assertEquals(8, subjunctiveResult.getJSONArray("questions").size());

        model.enqueue(candidate("MIXED", "综合语法"), independentReview("MIXED"));
        var mixedResult = content.generateGrammar("语法综合练习", null, "student-c", "画像暂无；按综合语法覆盖命题");
        assertTrue(mixedResult.getBooleanValue("reviewed"));
        assertEquals(8, mixedResult.getJSONArray("questions").size());
        assertTrue(mixedResult.getJSONArray("questions").toJavaList(com.alibaba.fastjson2.JSONObject.class).stream()
                .map(question -> question.getString("knowledgePoint")).distinct().count() >= 4);

        model.enqueue(candidate("TENSE", "时态"), independentReview("MISMATCH"),
                candidate("TENSE", "时态"), independentReview("TENSE"));
        assertTrue(content.generateGrammar("时态专项", cet4, "student-a", tenseContext)
                .getBooleanValue("reviewed"));

        model.enqueue("not-json", "still-not-json");
        assertThrows(PracticeGenerationException.class,
                () -> content.generateGrammar("时态专项", cet4, "student-a", tenseContext));

        assertEquals(12, model.prompts.size(), "three first-pass successes, one retry, and one failed sample");
        assertEquals(12, model.jsonModes.size());
        assertTrue(model.jsonModes.stream().allMatch(Boolean::booleanValue), "all question and review calls must use JSON mode");
        assertTrue(model.thinkingModes.stream().noneMatch(Boolean::booleanValue), "question and review calls must disable thinking");
        assertTrue(model.prompts.get(0).contains(tenseContext));
        assertTrue(model.prompts.get(1).contains(tenseContext), "independent review must receive the same learning context");
        assertTrue(model.prompts.get(0).contains("任务：时态专项"));
        assertTrue(model.prompts.get(0).contains("mode必须为TENSE"));
        assertFalse(model.prompts.get(1).contains("\"answer\":\"C\""),
                "independent grammar review must not receive the generated answer");
        assertFalse(model.prompts.get(1).contains("本题依据时间语境和目标考点判断正确结构。"),
                "independent grammar review must not receive the generated explanation");
        assertTrue(model.prompts.get(2).contains("考试类型：CET6"));
        assertTrue(model.prompts.get(2).contains("任务：虚拟语气专项"));
        assertTrue(model.prompts.get(2).contains("mode必须为SUBJUNCTIVE"));
        assertTrue(model.prompts.get(4).contains("画像暂无"));
        assertTrue(model.prompts.get(4).contains("mode必须为MIXED"));
        org.mockito.Mockito.verifyNoInteractions(promptContext);

        Map<String, Object> operation = operation(metrics.snapshot(), "practice.objective.grammar");
        assertEquals(5L, operation.get("requestCount"));
        assertEquals(4L, operation.get("successCount"));
        assertEquals(1L, operation.get("failureCount"));
        assertEquals(80.0, operation.get("successRate"));
        assertEquals(20.0, operation.get("failureRate"));
        assertEquals(2.4, operation.get("averageModelCalls"));
        assertNotNull(operation.get("averageLatencyMs"));

        Map<String, Object> phases = map(operation, "phases");
        assertEquals(5L, map(phases, "generate_and_review").get("count"));
        assertEquals(7L, map(phases, "model_generate").get("count"));
        assertEquals(5L, map(phases, "model_review").get("count"));
        assertEquals(12L, map(phases, "model_request_grammar_generation").get("count"));
        assertNotNull(map(phases, "model_request_grammar_generation").get("averageMs"));
    }

    private static StudentProfile profile(String examType, int grammarScore) {
        StudentProfile profile = new StudentProfile();
        profile.setExamType(examType);
        profile.setGrammarScore(grammarScore);
        return profile;
    }

    private static String candidate(String mode, String knowledgePoint) {
        List<String> mixedPoints = List.of("时态", "从句", "非谓语", "冠词", "时态", "从句", "非谓语", "冠词");
        List<Map<String, Object>> questions = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String point = "MIXED".equals(mode) ? mixedPoints.get(i) : knowledgePoint;
            String stem;
            List<String> options;
            String answer;
            switch (point) {
                case "时态" -> {
                    stem = "Sample " + (i + 1) + ": By the time she arrives, we _____ the report.";
                    options = List.of("A. finish", "B. finished", "C. will have finished", "D. are finishing");
                    answer = "C";
                }
                case "虚拟语气" -> {
                    stem = "Sample " + (i + 1) + ": If she _____ more time, she would learn another language.";
                    options = List.of("A. has", "B. had", "C. will have", "D. having");
                    answer = "B";
                }
                case "从句" -> {
                    stem = "Sample " + (i + 1) + ": The researcher _____ wrote this report teaches at our university.";
                    options = List.of("A. who", "B. whom", "C. which", "D. whose");
                    answer = "A";
                }
                case "非谓语" -> {
                    stem = "Sample " + (i + 1) + ": The student _____ near the window is my classmate.";
                    options = List.of("A. study", "B. studying", "C. studied", "D. studies");
                    answer = "B";
                }
                case "冠词" -> {
                    stem = "Sample " + (i + 1) + ": She adopted _____ honest dog from the shelter.";
                    options = List.of("A. a", "B. an", "C. the", "D. no article");
                    answer = "B";
                }
                default -> throw new IllegalArgumentException("Unexpected grammar sample point: " + point);
            }
            questions.add(Map.of(
                    "stem", stem,
                    "options", options,
                    "answer", answer,
                    "explanation", "本题依据时间语境和目标考点判断正确结构。",
                    "knowledgePoint", point,
                    "difficulty", 3));
        }
        return JSON.toJSONString(Map.of("mode", mode, "questions", questions));
    }

    private static String independentReview(String mode) {
        List<String> answers = switch (mode) {
            case "TENSE" -> List.of("C", "C", "C", "C", "C", "C", "C", "C");
            case "SUBJUNCTIVE" -> List.of("B", "B", "B", "B", "B", "B", "B", "B");
            case "MIXED" -> List.of("C", "A", "B", "B", "C", "A", "B", "B");
            case "MISMATCH" -> List.of("A", "A", "A", "A", "A", "A", "A", "A");
            default -> throw new IllegalArgumentException("Unexpected review mode: " + mode);
        };
        List<Map<String, Object>> reviews = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            reviews.add(Map.of("question", i + 1, "answer", answers.get(i)));
        }
        return JSON.toJSONString(Map.of("answers", reviews));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> operation(Map<String, Object> snapshot, String name) {
        return (Map<String, Object>) ((Map<String, Object>) snapshot.get("operations")).get(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> parent, String key) {
        return (Map<String, Object>) parent.get(key);
    }

    private static final class ScriptedModelClient implements AiModelClient {
        private final Queue<String> responses = new ArrayDeque<>();
        private final List<String> prompts = new ArrayList<>();
        private final List<Boolean> jsonModes = new ArrayList<>();
        private final List<Boolean> thinkingModes = new ArrayList<>();

        private void enqueue(String... contents) {
            responses.addAll(List.of(contents));
        }

        @Override
        public AiModelResponse chat(List<Map<String, Object>> messages,
                                    List<Map<String, Object>> tools,
                                    String toolChoice) {
            throw new UnsupportedOperationException("Grammar sample uses text chat");
        }

        @Override
        public AiModelResponse chat(List<Map<String, Object>> messages,
                                    List<Map<String, Object>> tools,
                                    String toolChoice,
                                    double temperature,
                                    boolean jsonMode,
                                    boolean thinkingEnabled) {
            prompts.add(messages.get(1).get("content").toString());
            jsonModes.add(jsonMode);
            thinkingModes.add(thinkingEnabled);
            if (responses.isEmpty()) throw new AssertionError("No scripted model response remains");
            return new AiModelResponse(true, "stop", responses.remove(), Map.of(), List.of(), false, null);
        }

        @Override
        public AiModelResponse chatStreaming(List<Map<String, Object>> messages,
                                             Consumer<String> tokenConsumer) {
            throw new UnsupportedOperationException("Grammar sample does not stream");
        }

        @Override
        public AiModelResponse chatText(String systemPrompt, String userPrompt) {
            prompts.add(userPrompt);
            if (responses.isEmpty()) throw new AssertionError("No scripted model response remains");
            return new AiModelResponse(true, "stop", responses.remove(), Map.of(), List.of(), false, null);
        }
    }
}
