package demo16.backend.service.learning;

import demo16.backend.function.SpeakingTool;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class SpeakingGenerationTrustTest {
    @Test void unavailableGenerationDoesNotSubstituteAnUnrelatedTopicOrPassage() {
        var ai=mock(AIService.class); var tool=new SpeakingTool();
        ReflectionTestUtils.setField(tool,"aiService",ai);
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",false));
        assertThrows(IllegalStateException.class,()->tool.generateTopicWithProfile("朗读完整短文",null));
        assertThrows(IllegalStateException.class,()->tool.generateTopicWithProfile("校园话题讨论",null));
    }
    @Test void readAloudRejectsAQuestionInsteadOfACompletePassage() {
        var ai=mock(AIService.class); var tool=new SpeakingTool();
        ReflectionTestUtils.setField(tool,"aiService",ai);
        when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content","Describe your favorite hobby. Why do you like it?"));
        assertThrows(IllegalStateException.class,()->tool.generateTopicWithProfile("朗读CET4完整短文",null));
    }
}
