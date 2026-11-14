package demo16.backend.ai;

import demo16.backend.ai.client.AiModelClient;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AIPlanContractTest {
    AiModelClient client=mock(AiModelClient.class);
    AIService service() {
        AIService service=new AIService();ReflectionTestUtils.setField(service,"aiModelClient",client);return service;
    }
    AiModelClient.AiModelResponse response(String text) {
        return new AiModelClient.AiModelResponse(true,"stop",text,Map.of(),List.of(),false,null);
    }
    @Test void adjustmentUsesPlanContractAndDoesNotEchoServerMetadata() {
        when(client.chat(any(),isNull(),eq("none"),anyDouble(),eq(true))).thenAnswer(call->{
            List<Map<String,Object>> messages=call.getArgument(0);
            assertTrue(messages.get(0).get("content").toString().contains("学习规划师"));
            assertFalse(messages.get(1).get("content").toString().contains("PRIVATE_SNAPSHOT"));
            return response("{\"planName\":\"调整计划\",\"weeklyPlans\":[{\"week\":1,\"tasks\":[{\"day\":\"周五\",\"type\":\"GRAMMAR\",\"detail\":\"语法\",\"duration\":5}]}]}");
        });
        var old=new LinkedHashMap<String,Object>();old.put("planName","旧计划");old.put("weeklyPlans",List.of(Map.of("week",1,"tasks",List.of(Map.of("detail","语法","recommendationEvidence",Map.of("summary","PRIVATE_SNAPSHOT"))))));
        old.put("recommendationEvidence",Map.of("facts",List.of("PRIVATE_SNAPSHOT")));
        var result=service().adjustLearningPlans(new StudentProfile(),old,new AdjustPlanDTO());
        assertEquals("调整计划",result.get("planName"));
        assertTrue(old.containsKey("recommendationEvidence"));
    }
    @Test void diagnosisFallbackAndMalformedOutputCannotBecomeAdjustedPlan() {
        for(String text:List.of("{\"success\":false,\"grammarScore\":0}","not-json")) {
            when(client.chat(any(),isNull(),eq("none"),anyDouble(),eq(true))).thenReturn(response(text));
            assertThrows(IllegalStateException.class,()->service().adjustLearningPlans(new StudentProfile(),Map.of(),new AdjustPlanDTO()));
        }
    }
}
