package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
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
    @Test void reviewerRejectionRetriesOnceAndDoesNotReturnUnverifiedQuestions() {
        AIService ai=mock(AIService.class);
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content",grammar().toJSONString()),
                Map.of("success",true,"content","{\"approved\":false,\"questionCount\":1,\"reason\":\"ambiguous\"}"),
                Map.of("success",true,"content",grammar().toJSONString()),
                Map.of("success",true,"content","{\"approved\":true,\"questionCount\":1}"));
        var result=new ObjectiveContentService(ai).generate("GRAMMAR","冠词",null,null);
        assertTrue(result.getBooleanValue("reviewed")); verify(ai,times(4)).callChatAPI(anyString());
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
