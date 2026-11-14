package demo16.backend.service;

import demo16.backend.entity.*;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.impl.PlanReflectionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import com.alibaba.fastjson2.JSONObject;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PlanReflectionSafetyTest {
    PlanReflectionServiceImpl service=new PlanReflectionServiceImpl();
    DiagnosisService diagnosis=mock(DiagnosisService.class);
    LearningRecordMapper records=mock(LearningRecordMapper.class);
    AIService ai=mock(AIService.class);
    StudentProfile old=new StudentProfile();
    @BeforeEach void setup(){
        old.setStudentId("s1");old.setGrammarScore(50);old.setWeaknesses("[\"虚拟语气\"]");
        ReflectionTestUtils.setField(service,"diagnosisService",diagnosis);
        ReflectionTestUtils.setField(service,"learningRecordMapper",records);
        ReflectionTestUtils.setField(service,"aiService",ai);
        ReflectionTestUtils.setField(service,"reflectionValidator",new LearningReflectionValidator());
        ReflectionTestUtils.setField(service,"operationRequests",mock(demo16.backend.mapper.OperationRequestMapper.class));
        ReflectionTestUtils.setField(service,"masteryService",mock(KnowledgeMasteryService.class));
        ReflectionTestUtils.setField(service,"kgService",mock(KnowledgeGraphService.class));
        when(diagnosis.getStudentProfile("s1")).thenReturn(old);
    }
    void evidence(){
        LearningRecord record=new LearningRecord();record.setId(12L);record.setTaskType("GRAMMAR");
        record.setScore(60);record.setTotalCount(5);record.setContent("最新练习事实");
        when(records.selectRecentByStudent("s1",30)).thenReturn(List.of(record));
    }
    @Test void emptyAccountDoesNotInventProfile(){
        when(diagnosis.getStudentProfile("s1")).thenReturn(null);
        when(records.selectRecentByStudent("s1",30)).thenReturn(List.of());
        assertFalse(service.reestimateFromInteraction("s1"));verifyNoInteractions(ai);
        verify(diagnosis,never()).saveStudentProfile(any(),anyString());
    }
    @Test void invalidCandidateKeepsOriginal(){
        evidence();when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content","{}"));
        assertFalse(service.reestimateFromInteraction("s1"));assertEquals(50,old.getGrammarScore());
        verify(diagnosis,never()).saveStudentProfile(any(),anyString());
    }
    @Test void criticRejectionKeepsOriginal(){
        evidence();when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content","{\"grammarScore\":55}"));
        when(ai.callChatAPI(eq("s1"),eq("learning_reflection_review"),anyString()))
                .thenReturn(Map.of("success",true,"content","{\"approved\":false}"));
        assertFalse(service.reestimateFromInteraction("s1"));assertEquals(50,old.getGrammarScore());
        verify(diagnosis,never()).saveStudentProfile(any(),anyString());
    }
    @Test void criticReceivesActualEvidenceAndSaveUsesCopy(){
        evidence();when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content","{\"grammarScore\":55}"));
        when(ai.callChatAPI(eq("s1"),eq("learning_reflection_review"),anyString())).thenAnswer(call->{
            assertTrue(((String)call.getArgument(2)).contains("最新练习事实"));
            return Map.of("success",true,"content","{\"approved\":true}");
        });
        assertTrue(service.reestimateFromInteraction("s1"));
        verify(diagnosis).saveStudentProfile(argThat(p->p!=old && p.getGrammarScore()==55
                && p.getWeaknesses().equals(old.getWeaknesses())),eq("REFLECTION"));
        assertEquals(50,old.getGrammarScore());
    }
    @Test void validatorRejectsEmptyFractionalAndExtremeUpdates(){
        LearningReflectionValidator v=new LearningReflectionValidator();
        for(String candidate:List.of("{}","{\"grammarScore\":55.9}","{\"grammarScore\":95}",
                "{\"grammarScore\":55,\"weaknesses\":[null]}"))
            assertFalse(v.validateProfile(old,JSONObject.parseObject(candidate)));
    }
    @Test void unsupportedDimensionAndRepeatedEvidenceKeepPreviousProfile() {
        evidence();when(ai.callChatAPI(anyString())).thenReturn(Map.of("success",true,"content","{\"speakingScore\":55}"));
        assertEquals("UNSUPPORTED_DIMENSION",service.reestimateDetailed("s1").reasonCode());
        verify(diagnosis,never()).saveStudentProfile(any(),anyString());
        old.setProfileJson("{\"lastReflectionRecordId\":12}");
        clearInvocations(ai);
        assertEquals("NO_NEW_EVIDENCE",service.reestimateDetailed("s1").reasonCode());
        verifyNoInteractions(ai);
    }

    @Test void failedTaskProfileSaveDoesNotMutateCachedProfile() {
        doThrow(new IllegalStateException("simulated database failure")).when(diagnosis).saveStudentProfile(any(), eq("TASK"));
        assertThrows(IllegalStateException.class, () -> service.updateFromTaskResult("s1", "GRAMMAR", 90));
        assertEquals(50, old.getGrammarScore());
    }
}
