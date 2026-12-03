package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ObjectiveContentContractTest {
    JSONObject grammar() { return JSON.parseObject("{\"mode\":\"ARTICLES\",\"questions\":[{\"stem\":\"I saw ___ elephant.\",\"options\":[\"A. a\",\"B. an\",\"C. the\",\"D. /\"],\"answer\":\"B\",\"explanation\":\"元音音素前用an\",\"knowledgePoint\":\"冠词\"}]}"); }
    @Test void ordinaryComprehensionCannotBeUsedAsWordBankExercise() {
        JSONObject value=grammar();value.put("mode","WORD_BANK");value.put("passage","ordinary passage");
        assertThrows(IllegalArgumentException.class,()->ObjectiveContentService.validate(value,"READING","WORD_BANK",null));
    }
    @Test void fakeEvidenceAndOutOfRangeAnswersAreRejected() {
        JSONObject value=grammar();value.put("mode","COMPREHENSION");
        value.getJSONArray("questions").getJSONObject(0).put("evidenceQuote","invented source");
        assertThrows(IllegalArgumentException.class,()->ObjectiveContentService.validate(value,"LISTENING","COMPREHENSION","The library opens at nine."));
        JSONObject invalid=grammar();invalid.getJSONArray("questions").getJSONObject(0).put("answer","F");
        assertThrows(IllegalArgumentException.class,()->ObjectiveContentService.validate(invalid,"GRAMMAR","ARTICLES",null));
    }
    @Test void grammarAnswerMismatchRetriesOnceAndDoesNotReturnUnverifiedQuestions() {
        AIService ai=mock(AIService.class);
        when(ai.callQuestionGenerationAPI(eq("grammar_generation"),anyString())).thenReturn(Map.of("success",true,"content",grammar().toJSONString()),
                Map.of("success",true,"content","{\"answers\":[{\"question\":1,\"answer\":\"A\"}]}"),
                Map.of("success",true,"content",grammar().toJSONString()),
                Map.of("success",true,"content","{\"answers\":[{\"question\":1,\"answer\":\"B\"}]}"));
        var result=new ObjectiveContentService(ai).generate("GRAMMAR","冠词",null,null);
        assertTrue(result.getBooleanValue("reviewed")); verify(ai,times(4)).callQuestionGenerationAPI(eq("grammar_generation"),anyString());
    }
    @Test void grammarContextIsSharedByGenerationAndIndependentReview() {
        AIService ai=mock(AIService.class);
        String context="学生语法分数：42；知识点薄弱：时态=35%";
        when(ai.callChatAPI(eq("student-1"),eq("grammar_generation"),anyString()))
                .thenReturn(Map.of("success",true,"content",grammar().toJSONString()),
                        Map.of("success",true,"content","{\"answers\":[{\"question\":1,\"answer\":\"B\"}]}"));

        var result=new ObjectiveContentService(ai).generateGrammar("冠词",null,"student-1",context);

        assertTrue(result.getBooleanValue("reviewed"));
        ArgumentCaptor<String> prompts=ArgumentCaptor.forClass(String.class);
        verify(ai,times(2)).callChatAPI(eq("student-1"),eq("grammar_generation"),prompts.capture());
        assertTrue(prompts.getAllValues().stream().allMatch(prompt->prompt.contains(context)));
        assertFalse(prompts.getAllValues().get(1).contains("\"answer\":\"B\""));
        assertFalse(prompts.getAllValues().get(1).contains("元音音素前用an"));
        assertTrue(prompts.getAllValues().get(1).contains("独立英语语法判题器"));
        verify(ai,never()).callChatAPI(anyString());
    }
    @Test void grammarGenerationRejectsWhenIndependentAnswerDiffers() {
        AIService ai=mock(AIService.class);
        when(ai.callQuestionGenerationAPI(eq("grammar_generation"),anyString()))
                .thenReturn(Map.of("success",true,"content",grammar().toJSONString()),
                        Map.of("success",true,"content","{\"answers\":[{\"question\":1,\"answer\":\"A\"}]}"),
                        Map.of("success",true,"content",grammar().toJSONString()),
                        Map.of("success",true,"content","{\"answers\":[{\"question\":1,\"answer\":\"A\"}]}"));
        assertThrows(demo16.backend.common.PracticeGenerationException.class,
                () -> new ObjectiveContentService(ai).generate("GRAMMAR","冠词",null,null));
        verify(ai,times(4)).callQuestionGenerationAPI(eq("grammar_generation"),anyString());
    }

    @Test void similarQuestionCannotBeIssuedWhenItsIndependentReviewFails() {
        AIService ai=mock(AIService.class);
        var wrong=new demo16.backend.entity.WrongQuestion(); wrong.setStem("original");
        wrong.setOptions("[\"A. a\",\"B. an\",\"C. the\",\"D. /\"]"); wrong.setKnowledgeName("冠词");
        var candidate=grammar().getJSONArray("questions").getJSONObject(0); candidate.put("analysis",candidate.get("explanation"));
        when(ai.callChatAPI(eq("s1"),eq("similar_question"),anyString()))
                .thenReturn(Map.of("success",true,"content",candidate.toJSONString()));
        when(ai.callChatAPI(eq("s1"),eq("similar_question_review"),anyString()))
                .thenReturn(Map.of("success",true,"content","{\"approved\":false}"));
        assertThrows(IllegalStateException.class,()->new ObjectiveContentService(ai).generateSimilar("s1",wrong));
        verify(ai,times(2)).callChatAPI(eq("s1"),eq("similar_question_review"),anyString());
    }
}
