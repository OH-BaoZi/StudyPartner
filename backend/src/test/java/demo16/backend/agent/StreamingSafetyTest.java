package demo16.backend.agent;

import demo16.backend.common.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class StreamingSafetyTest {
    AgentLlmClient client=mock(AgentLlmClient.class);
    AgentLlmClient.LlmResult text(String s) {
        return new AgentLlmClient.LlmResult(true,"stop",s,Map.of("role","assistant","content",s),List.of(),false,null);
    }
    AgentOrchestrator orchestrator() {
        ContentSafetyService safety=new ContentSafetyService();
        ReflectionTestUtils.setField(safety,"safetyEnabled",true);
        AgentOrchestrator o=new AgentOrchestrator(client,new ToolRegistry(List.of()),safety);
        ReflectionTestUtils.setField(o,"maxRounds",1);ReflectionTestUtils.setField(o,"systemPrompt","英语学习助手");
        return o;
    }
    @Test void splitSensitiveTokensNeverLeaveServer() {
        for(String payload:List.of("api_key=SIMULATED_KEY_123456789","java.lang.NullPointerException",
                "sk-SIMULATED1234567890123456","<think>private reasoning</think>")) {
            reset(client);
            // The upstream returns the assembled message once; safety still checks the entire text.
            when(client.chat(any(),any(),any())).thenReturn(text(payload));
            StringBuilder visible=new StringBuilder();
            var result=orchestrator().runStreaming("解释虚拟语气",new AgentContext("s1","ss"),List.of(),
                    new AgentOrchestrator.StreamListener(){
                        public void onPhase(String s){}
                        public void onToken(String s){visible.append(s);}
                    });
            assertTrue(result.isSanitized());assertEquals(result.getContent(),visible.toString());
            assertFalse(visible.toString().contains(payload));
            verify(client,times(1)).chat(any(),any(),any());
            verify(client,never()).chatStreaming(any(),any());
        }
    }
    @Test void safeTextAndFinalResponseAreIdentical() {
        when(client.chat(any(),any(),any())).thenReturn(text("正常回答。不应虚构引用[99]。"));
        StringBuilder visible=new StringBuilder();
        var result=orchestrator().runStreaming("解释虚拟语气",new AgentContext("s1","ss"),List.of(),
                new AgentOrchestrator.StreamListener(){
                    public void onPhase(String s){}
                    public void onToken(String s){visible.append(s);}
                });
        assertEquals(result.getContent(),visible.toString());assertFalse(visible.toString().contains("[99]"));
    }
    @Test void cancellationPropagatesAndDoesNotFallback() {
        when(client.chat(any(),any(),any())).thenReturn(text("backup"));
        assertThrows(StreamCancelledException.class,()->orchestrator().runStreaming("解释虚拟语气",
                new AgentContext("s1","ss"),List.of(),new AgentOrchestrator.StreamListener(){
                    public void onPhase(String s){}
                    public void onToken(String s){fail("未审核片段不能发送");}
                    public void checkActive(){throw new StreamCancelledException();}
                }));
        verify(client,never()).chatStreaming(any(),any());
        verify(client,times(1)).chat(any(),any(),any());
    }
}
