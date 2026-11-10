package demo16.backend;

import com.alibaba.fastjson2.JSON;
import demo16.backend.ai.client.AiModelClient;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.agent.*;
import demo16.backend.common.RequestConflictException;
import demo16.backend.dto.*;
import demo16.backend.entity.*;
import demo16.backend.service.*;
import demo16.backend.service.chat.OperationRequestService;
import demo16.backend.service.wrong.WrongQuestionDraftService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="P1_DB_TESTS", matches="true")
@SpringBootTest(properties={"jwt.secret=p1-integration-only-32-byte-secret", "vector.local.auto-build=false", "agent.llm-retry=0",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"})
class P1DatabaseIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ChatService chat;
    @Autowired OperationRequestService operations;
    @Autowired WrongQuestionDraftService drafts;
    @Autowired RecommendationEvidenceService evidence;
    @MockBean AiModelClient model;
    @MockBean PromptContextService prompt;
    String student;
    @BeforeEach void seed() {
        assertTrue(jdbc.queryForObject("select database()",String.class).startsWith("studyhelper_p0_"));
        student="p1_"+UUID.randomUUID().toString().substring(0,20);
        jdbc.update("insert into student(id,username,password,nickname,status,role) values(?,?,?,'P1合成验收',1,'STUDENT')", student,student,"synthetic-no-login");
        when(prompt.buildSummary(anyString())).thenReturn(""); when(prompt.buildContextSummary(anyString())).thenReturn("");
    }
    AiModelClient.AiModelResponse text() { return new AiModelClient.AiModelResponse(true,"stop","请比较真实条件与假设条件。",Map.of("role","assistant","content","请比较真实条件与假设条件。"),List.of(),false,null); }
    ChatRequestDTO request(String id) { var dto=new ChatRequestDTO();dto.setStudentId(student);dto.setSessionId("p1-concurrent");dto.setContent("解释虚拟语气");dto.setRequestId(id);return dto; }
    @Test void concurrentChatRetryAndReplayPersistOneTurnWithMetadata() throws Exception {
        when(model.chat(anyList(),any(),any())).thenAnswer(call->{Thread.sleep(250);return text();});
        ExecutorService pool=Executors.newFixedThreadPool(3);
        try {
            var results=pool.invokeAll(List.<Callable<ChatResponseDTO>>of(
                    ()->chat.handleMessageStream(request("one-turn"),new Listener(),false),
                    ()->chat.handleMessageStream(request("one-turn"),new Listener(),false),
                    ()->chat.handleMessageStream(request("one-turn"),new Listener(),false)));
            for(var result:results) try { assertNotNull(result.get()); } catch(ExecutionException e) { assertInstanceOf(RequestConflictException.class,e.getCause()); }
        } finally {pool.shutdownNow();}
        var replay=chat.handleMessageStream(request("one-turn"),new Listener(),false);
        assertTrue(replay.getReplayed());
        assertEquals(2,jdbc.queryForObject("select count(*) from chat_history where student_id=?",Integer.class,student));
        assertNotNull(jdbc.queryForObject("select metadata from chat_history where student_id=? and role='assistant'",String.class,student));
        verify(model,times(1)).chat(anyList(),any(),any()); verify(model,never()).chatStreaming(any(),any());
        var changed=request("one-turn");changed.setContent("different content");
        assertThrows(RequestConflictException.class,()->chat.handleMessageStream(changed,new Listener(),false));
    }
    @Test void failedTurnCanRecoverWithoutAnotherUserMessage() {
        when(model.chat(anyList(),any(),any())).thenReturn(AiModelClient.AiModelResponse.failure("simulated timeout"),text());
        assertThrows(IllegalStateException.class,()->chat.handleMessageStream(request("recover"),new Listener(),false));
        assertNotNull(chat.handleMessageStream(request("recover"),new Listener(),false));
        assertEquals(1,jdbc.queryForObject("select count(*) from chat_history where student_id=? and role='user'",Integer.class,student));
    }
    @Test void missingSessionUsesStableDatabaseSizedIdAndCanReplay() {
        when(model.chat(anyList(),any(),any())).thenReturn(text());
        String requestId = UUID.randomUUID().toString();
        var first = request(requestId); first.setSessionId(null);
        var response = chat.handleMessageStream(first, new Listener(), false);
        assertEquals(32, response.getSessionId().length());
        var retry = request(requestId); retry.setSessionId(null);
        var replay = chat.handleMessageStream(retry, new Listener(), false);
        assertTrue(replay.getReplayed());
        assertEquals(response.getSessionId(), replay.getSessionId());
        assertEquals(2,jdbc.queryForObject("select count(*) from chat_history where student_id=?",Integer.class,student));
        verify(model,times(1)).chat(anyList(),any(),any());
    }
    @Test void oversizedSessionIsRejectedBeforeAnyPersistedClaimOrGeneration() {
        var invalid = request("oversized-session"); invalid.setSessionId("x".repeat(33));
        assertThrows(IllegalArgumentException.class, () -> chat.handleMessageStream(invalid, new Listener(), false));
        assertEquals(0,jdbc.queryForObject("select count(*) from chat_history where student_id=?",Integer.class,student));
        assertEquals(0,jdbc.queryForObject("select count(*) from operation_request where student_id=?",Integer.class,student));
        verifyNoInteractions(model);
    }
    @Test void writeResultIsReusedAfterAnswerFailureAndUnknownWriteIsNeverRetried() {
        AtomicInteger writes=new AtomicInteger();
        AgentTool tool=new AgentTool(){
            public String name(){return "save_plan";} public String description(){return "test";}
            public Map<String,Object> parametersSchema(){return Map.of();} public boolean isWriteOperation(){return true;}
            public Map<String,Object> execute(Map<String,Object> args,AgentContext ctx){return Map.of("savedId",writes.incrementAndGet());}
        };
        var registry=new ToolRegistry(List.of(tool));ReflectionTestUtils.setField(registry,"allowWriteTools",true);
        var agent=new AgentOrchestrator(mock(AgentLlmClient.class),registry,new demo16.backend.common.ContentSafetyService());
        ReflectionTestUtils.setField(agent,"operationRequests",operations);
        var context=new AgentContext(student,"session"); context.setRequestId("write-turn");context.setWriteAuthorized(true);
        var call=new AgentLlmClient.LlmResult.ToolCall("1","save_plan","{}");
        Object first=ReflectionTestUtils.invokeMethod(agent,"executeTool",call,context);
        assertEquals(first,ReflectionTestUtils.invokeMethod(agent,"executeTool",call,context));assertEquals(1,writes.get());
        operations.claim(student,"UNKNOWN_TOOL","unknown","input",false);
        assertThrows(RequestConflictException.class,()->operations.claim(student,"UNKNOWN_TOOL","unknown","input",false));
    }
    @Test void draftDuplicateSaveDoesNotInflateWrongCount() {
        var draft=new WrongQuestionDraftDTO();draft.setRequestId("photo-confirm");draft.setStem("P1 If I ___ you, I would read.");
        draft.setOptions(List.of("A. am","B. were"));draft.setCorrectAnswer("A");
        var first=drafts.save(student,draft);var replay=drafts.save(student,draft);
        assertEquals(first.getId(),replay.getId());assertEquals(1,replay.getWrongCount());
        assertEquals("MANUAL",replay.getSourceType());assertNull(replay.getSourceQuestionId());
        assertThrows(RequestConflictException.class,()->{draft.setStem("changed");drafts.save(student,draft);});
    }
    @Test void evidenceUsesCurrentOwnerFactsAndMissingProfileIsExplicit() {
        LearningPlan empty=new LearningPlan();empty.setStudentId(student);empty.setPlanJson("{\"tasks\":[{\"type\":\"GRAMMAR\",\"detail\":\"语法练习\"}]}");
        evidence.attach(empty,null,false);
        assertTrue(empty.getPlanJson().contains("MISSING_PROFILE"));
        jdbc.update("insert into student_profile(student_id,grammar_score,is_active) values(?,32,1)",student);
        jdbc.update("insert into learning_record(student_id,task_type,correct_count,total_count,score) values(?,'GRAMMAR',1,3,33)",student);
        LearningPlan next=new LearningPlan();next.setStudentId(student);next.setPlanJson("{\"tasks\":[{\"type\":\"GRAMMAR\",\"detail\":\"语法练习\"}]}");
        evidence.attach(next,null,false);
        assertTrue(next.getPlanJson().contains("32/100"));assertTrue(next.getPlanJson().contains("recordId"));
        assertFalse(next.getPlanJson().contains("MISSING_PROFILE"));
        var task=JSON.parseObject(next.getPlanJson()).getJSONArray("tasks").getJSONObject(0);
        assertEquals("AVAILABLE",task.getJSONObject("recommendationEvidence").getString("status"));
    }
    static class Listener implements AgentOrchestrator.StreamListener {public void onPhase(String s){}public void onToken(String s){}}
}
