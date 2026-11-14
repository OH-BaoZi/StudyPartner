package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.entity.*;
import demo16.backend.function.SpeakingTool;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.chat.OperationRequestService;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ExpressionSubmissionTrustTest {
    OperationRequestService ops=mock(OperationRequestService.class);
    OperationRequestMapper rows=mock(OperationRequestMapper.class);
    LearningRecordService records=mock(LearningRecordService.class);
    TaskCompletionService completion=mock(TaskCompletionService.class);
    PlanReflectionService reflection=mock(PlanReflectionService.class);
    AIService ai=mock(AIService.class);
    SpeakingTool speaking=mock(SpeakingTool.class);
    ExpressionSubmissionService service=new ExpressionSubmissionService(ops,rows,records,completion,reflection,ai,speaking);
    String id=UUID.randomUUID().toString();
    PlanTask task=new PlanTask();
    @BeforeEach void setup() {
        task.setId(7L); task.setStudentId("s1");task.setTaskType("WRITING");
        when(ops.claim(anyString(),anyString(),anyString(),anyString(),eq(false)))
                .thenReturn(new OperationRequestService.Claim(new OperationRequest(),false));
        when(records.insert(any())).thenAnswer(c->{ ((LearningRecord)c.getArgument(0)).setId(10L);return 1; });
    }
    void issued(Long taskId,long expiry) {
        var snapshot=new LinkedHashMap<String,Object>(); snapshot.put("taskId",taskId);snapshot.put("expiresAt",expiry);
        snapshot.put("content",Map.of("title","可信题目","detail","写邀请函","topic","My campus","mode","FULL_ESSAY"));
        var row=new OperationRequest();row.setStatus("COMPLETED");row.setResultJson(JSON.toJSONString(snapshot));
        when(rows.select(any())).thenReturn(row);
    }
    @Test void foreignExpiredOrMismatchedPracticeCannotCallModelOrWrite() {
        assertThrows(RuntimeException.class,()->service.speaking("s1",id,null,"I like books.",0));
        issued(null,1);assertThrows(IllegalArgumentException.class,()->service.speaking("s1",id,null,"I like books.",0));
        issued(7L,Long.MAX_VALUE);assertThrows(IllegalArgumentException.class,()->service.speaking("s1",id,8L,"I like books.",0));
        verifyNoInteractions(speaking,ai,records,reflection,completion);
    }
    @Test void unfinishedWritingRetainsTaskLinkWithoutCompletingIt() {
        issued(7L,Long.MAX_VALUE); when(completion.requireOpen(7L,"s1","WRITING")).thenReturn(task);
        when(ai.verifyTaskSubmission(any(),eq("可信题目"),eq("WRITING"),contains("写邀请函")))
                .thenReturn(new HashMap<>(Map.of("score",40,"completed",false,"feedback","补充邀请时间与地点","degraded",false)));
        var result=service.writing("s1",id,7L,"WRITING",new MockMultipartFile("file","essay.txt","text/plain","Dear Tom".getBytes()),0);
        assertEquals(true,result.get("recordSaved"));
        verify(records).insert(argThat(r -> Long.valueOf(7).equals(r.getTaskId()) && r.getScore()==40));
        verify(completion,never()).complete(any(),any()); verify(reflection).updateFromTaskResult("s1","WRITING",40);
    }
    @Test void degradedEvaluationAndPersistenceFailureDoNotCompleteLedger() {
        issued(null,Long.MAX_VALUE);
        when(speaking.evaluateTranscript(anyString(),eq("My campus"),isNull())).thenReturn(Map.of("degraded",true));
        assertThrows(IllegalStateException.class,()->service.speaking("s1",id,null,"I like books.",0));
        verifyNoInteractions(records,reflection,completion);verify(ops,never()).complete(any(),anyString());
        when(speaking.evaluateTranscript(anyString(),eq("My campus"),isNull())).thenReturn(new HashMap<>(Map.of("overallScore",70)));
        doReturn(0).when(records).insert(any());
        assertThrows(IllegalStateException.class,()->service.speaking("s1",id,null,"I like books.",0));
        verifyNoInteractions(reflection,completion);verify(ops,never()).complete(any(),anyString());
    }
    @Test void replayDoesNotEvaluateOrWriteAgain() {
        issued(null,Long.MAX_VALUE);var saved=new OperationRequest();saved.setResultJson("{\"recordSaved\":true,\"learningRecordId\":10}");
        when(ops.claim(anyString(),anyString(),anyString(),anyString(),eq(false))).thenReturn(new OperationRequestService.Claim(saved,true));
        assertEquals(10,service.speaking("s1",id,null,"I like books.",0).get("learningRecordId"));
        verifyNoInteractions(records,speaking,reflection,completion);
    }
    @Test void obsoleteFullEssayCannotBeSubmittedForAParagraphTask() {
        issued(7L,Long.MAX_VALUE); task.setTaskTitle("CET4议论文段落写作");
        when(completion.requireOpen(7L,"s1","WRITING")).thenReturn(task);
        assertThrows(IllegalArgumentException.class,()->service.writing("s1",id,7L,"WRITING",new MockMultipartFile("file","essay.txt","text/plain","old answer".getBytes()),0));
        verifyNoInteractions(ai,records,reflection);
    }
}
