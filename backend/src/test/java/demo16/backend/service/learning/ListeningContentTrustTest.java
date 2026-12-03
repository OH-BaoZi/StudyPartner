package demo16.backend.service.learning;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ListeningContentTrustTest {
    LearningMaterialMapper materials=mock(LearningMaterialMapper.class);
    QuestionBankMapper bank=mock(QuestionBankMapper.class);
    AIService ai=mock(AIService.class);
    ObjectiveContentService objective=mock(ObjectiveContentService.class);
    ListeningContentService service=new ListeningContentService(materials,bank,ai,objective);
    LearningMaterial material(){var m=new LearningMaterial();m.setId(31L);m.setTitle("合成听力原文样本");m.setMaterialType("LISTENING");m.setIsPublished(true);m.setAudioUrl("/audio/fixture.mp3");return m;}
    @Test void titleAloneNeverCreatesScoredQuestions(){
        var result=service.prepare(material(),"听力新闻精听");
        assertEquals("PLAYBACK_ONLY",result.get("mode")); assertEquals(List.of(),result.get("questions"));
        verifyNoInteractions(ai,objective);
    }
    @Test void associatedOriginalQuestionKeepsTrustedKeyAndAnalysis(){
        var q=new QuestionBank();q.setId(17L);q.setIsPublished(true);q.setStem("When does the library open?");
        q.setOptions("[\"A. At nine\",\"B. At ten\",\"C. At eleven\",\"D. At noon\"]");q.setCorrectAnswer("A");q.setAnalysis("原文说明九点开馆");
        when(bank.selectByMaterial(31L)).thenReturn(List.of(q));
        var material=material();material.setCategory("CET4");
        var result=service.prepare(material,"听力理解");
        assertEquals("ORIGINAL",result.get("mode"));
        var question=(Map<?,?>)((List<?>)result.get("questions")).get(0);
        assertEquals(17L,question.get("sourceQuestionId"));assertEquals("A",question.get("answer"));assertEquals(q.getAnalysis(),question.get("analysis"));
        verifyNoInteractions(ai,objective);
    }
    @Test void missingOrInvalidOriginalKeyDoesNotBecomeScoredExercise(){
        var q=new QuestionBank();q.setIsPublished(true);q.setStem("fixture");q.setOptions("not-json");q.setCorrectAnswer("A");q.setAnalysis("fixture");
        when(bank.selectByMaterial(31L)).thenReturn(List.of(q));
        assertEquals("PLAYBACK_ONLY",service.prepare(material(),"听力理解").get("mode"));
        verifyNoInteractions(objective);
    }

    List<Map<String,Object>> generatedQuestions(){
        List<Map<String,Object>> questions=new ArrayList<>();
        for(int i=0;i<8;i++) questions.add(new LinkedHashMap<>(Map.of(
                "questionId",i+1,"stem","What does speaker "+(i+1)+" suggest?",
                "options",List.of("A. Read a book","B. Take a break","C. Go shopping","D. Call a friend"),
                "answer","B","analysis","说话人建议休息。","knowledgePoint","听力技巧","difficulty",3)));
        return questions;
    }

    @Test void cet4WithoutTranscriptGeneratesEightQuestionsInTheRequestedMode(){
        var material=material();material.setCategory("CET4");
        when(ai.callQuestionGenerationAPI(eq("objective_question_generation"), anyString())).thenReturn(Map.of("success",true,
                "content","```json\n"+JSON.toJSONString(Map.of("questions",generatedQuestions()))+"\n```"));

        var result=service.prepare(material,"听力新闻精听");

        assertEquals("AI_GENERATED",result.get("mode"));
        assertEquals(31L,result.get("materialId"));
        assertEquals(material.getAudioUrl(),result.get("audioUrl"));
        var questions=(List<?>)result.get("questions");
        assertEquals(8,questions.size());
        assertEquals("B",((Map<?,?>)questions.get(0)).get("answer"));
        assertEquals("说话人建议休息。",((Map<?,?>)questions.get(0)).get("analysis"));
        verify(ai).callQuestionGenerationAPI(eq("objective_question_generation"), argThat(prompt->prompt.contains(material.getTitle())
                &&prompt.contains("CET4")&&prompt.contains("DICTATION")&&prompt.contains("8道")));
        verifyNoInteractions(objective);
    }

    @Test void cet4WithTranscriptKeepsGeneratingFromItsStoredContent(){
        var material=material();material.setCategory("CET4");material.setContent("The library opens at nine.");
        JSONObject question=new JSONObject(Map.of("stem","When does the library open?","answer","A",
                "evidenceQuote",material.getContent()));
        when(objective.generate("LISTENING","听力理解",null,material.getContent()))
                .thenReturn(JSON.parseObject(JSON.toJSONString(Map.of("questions",List.of(question)))));

        var result=service.prepare(material,"听力理解");

        assertEquals("AI_GENERATED",result.get("mode"));
        assertEquals(material.getContent(),((Map<?,?>)((List<?>)result.get("questions")).get(0)).get("evidenceQuote"));
        verifyNoInteractions(ai);
    }

    @Test void cet4IgnoresMalformedOriginalQuestionsAndStillGenerates(){
        var material=material();material.setCategory("CET4");
        var q=new QuestionBank();q.setIsPublished(true);q.setStem("fixture");q.setOptions("not-json");q.setCorrectAnswer("A");q.setAnalysis("fixture");
        when(bank.selectByMaterial(31L)).thenReturn(List.of(q));
        when(ai.callQuestionGenerationAPI(eq("objective_question_generation"), anyString())).thenReturn(Map.of("success",true,"content",JSON.toJSONString(Map.of("questions",generatedQuestions()))));

        assertEquals(8,((List<?>)service.prepare(material,"听力理解").get("questions")).size());
        verify(ai).callQuestionGenerationAPI(eq("objective_question_generation"), anyString());
    }

    @Test void modelFailureDoesNotReturnAnEmptyOrUnrelatedExercise(){
        var material=material();material.setCategory("CET4");
        when(ai.callQuestionGenerationAPI(eq("objective_question_generation"), anyString())).thenReturn(Map.of("success",false));
        assertThrows(PracticeGenerationException.class,()->service.prepare(material,"听力理解"));
    }

    @Test void invalidGeneratedContentDoesNotBecomeAScoredExercise(){
        var material=material();material.setCategory("CET4");
        var invalidAnswer=generatedQuestions();invalidAnswer.get(0).put("answer","E");
        var duplicateOptions=generatedQuestions();duplicateOptions.get(0).put("options",List.of("A. Same","B. Same","C. Third","D. Fourth"));
        var missingAnalysis=generatedQuestions();missingAnalysis.get(0).remove("analysis");
        for(String content:List.of("not-json","[]",JSON.toJSONString(Map.of("questions",generatedQuestions().subList(0,7))),
                JSON.toJSONString(Map.of("questions",invalidAnswer)),JSON.toJSONString(Map.of("questions",duplicateOptions)),
                JSON.toJSONString(Map.of("questions",missingAnalysis)))){
            when(ai.callQuestionGenerationAPI(eq("objective_question_generation"), anyString())).thenReturn(Map.of("success",true,"content",content));
            assertThrows(PracticeGenerationException.class,()->service.prepare(material,"听力理解"));
        }
    }

    @Test void otherCategoriesDoNotUseTheCet4GenerationFlow(){
        var material=material();material.setCategory("CET6");
        assertEquals("PLAYBACK_ONLY",service.prepare(material,"听力理解").get("mode"));
        verifyNoInteractions(ai,objective);
    }
}
