package demo16.backend.service.wrong;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.*;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import demo16.backend.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class WrongQuestionPracticeServiceTest {
    WrongQuestionPracticeMapper practices = mock(WrongQuestionPracticeMapper.class);
    WrongQuestionMapper wrongs = mock(WrongQuestionMapper.class);
    QuestionBankMapper questions = mock(QuestionBankMapper.class);
    KnowledgeMasteryService mastery = mock(KnowledgeMasteryService.class);
    WrongQuestionService wrongService = mock(WrongQuestionService.class);
    LearningRecordMapper records = mock(LearningRecordMapper.class);
    LearningMemoryService memories = mock(LearningMemoryService.class);
    OperationRequestMapper requests = mock(OperationRequestMapper.class);
    PlanReflectionService reflection = mock(PlanReflectionService.class);
    WrongQuestionPracticeService service;
    WrongQuestion wrong;

    @BeforeEach void setup() {
        service = new WrongQuestionPracticeService(practices, wrongs, questions, mastery, wrongService, records, memories, mock(demo16.backend.service.learning.QuestionKnowledgeService.class), reflection, mock(KnowledgeGraphMapper.class), requests);
        wrong = new WrongQuestion();
        wrong.setId(7L); wrong.setStudentId("s1"); wrong.setStem("original"); wrong.setKnowledgeId("kg1");
        wrong.setKnowledgeName("虚拟语气"); wrong.setStatus("UNRESOLVED"); wrong.setWrongCount(1);
    }
    WrongQuestionPractice practice(String kind) {
        WrongQuestionPractice p = new WrongQuestionPractice();
        p.setId("p1"); p.setStudentId("s1"); p.setWrongQuestionId(7L); p.setKind(kind);
        p.setStem("variant"); p.setOptions("[\"A. first\",\"B. second\"]");
        p.setCorrectAnswer("B"); p.setAnalysis("服务端解析"); p.setDifficulty(3);
        p.setKnowledgeId("kg1"); p.setKnowledgeName("虚拟语气");
        p.setExpiresAt(LocalDateTime.now().plusHours(1));
        return p;
    }
    RepracticeSubmitDTO answer(String text) {
        RepracticeSubmitDTO dto = new RepracticeSubmitDTO(); dto.setPracticeId("p1"); dto.setUserAnswer(text); return dto;
    }
    void ready(WrongQuestionPractice p) {
        when(practices.lockStudent("s1")).thenReturn("s1");
        when(practices.selectOwnedForUpdate("p1","s1",7L)).thenReturn(p);
    }
    void writes() {
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(mastery.updateMasteryWithDelta("s1","kg1",1,1,3))
                .thenReturn(new MasteryDeltaDTO("kg1",null,50,60,true));
        when(records.insertRecord(any())).thenAnswer(call -> { ((demo16.backend.entity.LearningRecord) call.getArgument(0)).setId(101L); return 1; });
        when(practices.complete(any())).thenReturn(1);
    }
    @Test void issueHidesAnswerAndBindsOwnerAndOriginal() {
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(practices.insert(any())).thenReturn(1);
        Map<String,Object> view=service.issueSimilar("s1",7L,Map.of("stem","variant","options",
                List.of("A. first","B. second"),"answer","B","analysis","secret explanation","difficulty",3));
        assertFalse(JSON.toJSONString(view).contains("secret explanation"));
        assertFalse(((Map<?,?>)view.get("question")).containsKey("answer"));
        ArgumentCaptor<WrongQuestionPractice> c=ArgumentCaptor.forClass(WrongQuestionPractice.class);
        verify(practices).insert(c.capture());
        assertEquals("B",c.getValue().getCorrectAnswer()); assertEquals("s1",c.getValue().getStudentId());
        assertEquals(7L,c.getValue().getWrongQuestionId()); assertNotNull(view.get("practiceId"));
    }
    @Test void rejectsManualAnswerAsOriginalAuthority() {
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);wrong.setCorrectAnswer("A");
        assertThrows(IllegalArgumentException.class,()->service.issueOriginal("s1",7L));
        verify(practices,never()).insert(any());
    }
    @Test void generatedReadingOriginalKeepsItsPassageAndTrustedExplanation() {
        wrong.setStem("The library opens on Monday.\n\nWhen does it open?");
        wrong.setOptions("[\"A. Monday\",\"B. Friday\"]");
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(practices.insert(any())).thenReturn(1);
        when(requests.selectIssuedPracticeSnapshots("s1",wrong.getStem())).thenReturn(List.of(JSON.toJSONString(Map.of("questions",List.of(Map.of(
                "stem","When does it open?","repracticeStem",wrong.getStem(),"options",List.of("A. Monday","B. Friday"),
                "answer","A","explanation","The source says Monday."))))));
        var issued=service.issueOriginal("s1",7L);
        assertEquals(wrong.getStem(),((Map<?,?>)issued.get("question")).get("stem"));
        verify(practices).insert(argThat(p -> "A".equals(p.getCorrectAnswer()) && "The source says Monday.".equals(p.getAnalysis())));
    }
    @Test void repracticePreservesTheScoredDimensionForReportsAndReflection() {
        ready(practice("SIMILAR"));writes();wrong.setPracticeType("VOCABULARY");
        service.submit("s1",7L,answer("B"));
        verify(records).insertRecord(argThat(r -> "VOCABULARY".equals(r.getTaskType())));
        verify(reflection).updateFromTaskResult("s1","VOCABULARY",100);
    }
    @Test void ignoresForgedCorrectAnswerAndDifficulty() {
        ready(practice("ORIGINAL"));
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(wrongs.update(any())).thenReturn(1); when(records.insertRecord(any())).thenAnswer(call -> { ((demo16.backend.entity.LearningRecord) call.getArgument(0)).setId(101L); return 1; });
        when(practices.complete(any())).thenReturn(1);
        when(mastery.updateMasteryWithDelta("s1","kg1",0,1,3))
                .thenReturn(new MasteryDeltaDTO("kg1",null,50,40,false));
        RepracticeSubmitDTO forged=JSON.parseObject("{\"practiceId\":\"p1\",\"userAnswer\":\"A\","
                +"\"correctAnswer\":\"A\",\"difficulty\":5,\"stem\":\"forged\"}",RepracticeSubmitDTO.class);
        Map<String,Object> result=service.submit("s1",7L,forged);
        assertEquals(false,result.get("correct"));assertEquals("B",result.get("correctAnswer"));
        assertEquals("UNRESOLVED",wrong.getStatus());assertEquals(2,wrong.getWrongCount());
        verify(mastery).updateMasteryWithDelta("s1","kg1",0,1,3);
    }
    @Test void variantCorrectDoesNotResolveOriginal() {
        ready(practice("SIMILAR"));writes();
        Map<String,Object> result=service.submit("s1",7L,answer("b"));
        assertEquals(true,result.get("correct"));assertEquals(false,result.get("originalResolved"));
        verify(wrongs,never()).update(any());verify(wrongService,never()).markResolved(any(),any());
        verify(memories).recordPracticeSummary(eq("s1"),eq("p1"),eq("虚拟语气"),eq(true),anyMap());
    }
    @Test void unknownKnowledgePreservesRecordWithoutInventingMasteryChanges() {
        WrongQuestionPractice p = practice("SIMILAR"); p.setKnowledgeId(null); p.setKnowledgeName(null); ready(p);
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(records.insertRecord(any())).thenAnswer(call -> { ((LearningRecord) call.getArgument(0)).setId(101L); return 1; });
        when(practices.complete(any())).thenReturn(1);
        Map<String,Object> result = service.submit("s1",7L,answer("B"));
        assertEquals(List.of(), result.get("masteryDelta"));
        assertEquals(101L, result.get("learningRecordId"));
        assertTrue(((Map<?,?>) result.get("recommendationEvidence")).get("summary").toString().contains("本次未更新掌握度"));
        verifyNoInteractions(mastery);
    }
    @Test void originalCorrectResolvesOnlyOwnedMistake() {
        ready(practice("ORIGINAL"));writes();when(wrongs.update(any())).thenReturn(1);
        assertEquals(true,service.submit("s1",7L,answer("B")).get("originalResolved"));
        assertEquals("RESOLVED",wrong.getStatus());assertNull(wrong.getDueAt());
    }
    @Test void variantIncorrectCreatesSeparateMistake() {
        ready(practice("SIMILAR"));when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        WrongQuestion child=new WrongQuestion();child.setId(8L);
        when(wrongService.recordWrong(eq("s1"),eq("RE_PRACTICE"),isNull(),eq("variant"),anyString(),
                eq("A"),eq("B"),anyString(),eq("虚拟语气"),eq(3),isNull(),isNull())).thenReturn(child);
        when(mastery.updateMasteryWithDelta("s1","kg1",0,1,3)).thenReturn(new MasteryDeltaDTO("kg1",null,50,40,false));
        when(records.insertRecord(any())).thenAnswer(call -> { ((demo16.backend.entity.LearningRecord) call.getArgument(0)).setId(101L); return 1; });when(practices.complete(any())).thenReturn(1);
        assertEquals(8L,service.submit("s1",7L,answer("A")).get("resultWrongQuestionId"));
        verify(wrongs,never()).update(any());
    }
    @Test void missingForeignOrMismatchedIdCannotWrite() {
        when(practices.lockStudent("s1")).thenReturn("s1");
        assertThrows(ResourceNotFoundException.class,()->service.submit("s1",7L,answer("A")));
        verifyNoInteractions(mastery,records,memories,wrongService);
        verify(practices).selectOwnedForUpdate("p1","s1",7L);
    }
    @Test void expiredPracticeCannotWrite() {
        WrongQuestionPractice p=practice("SIMILAR");p.setExpiresAt(LocalDateTime.now().minusSeconds(1));ready(p);
        assertThrows(IllegalArgumentException.class,()->service.submit("s1",7L,answer("B")));
        verifyNoInteractions(mastery,records,memories,wrongService);
    }
    @Test void duplicateReturnsStoredGradeEvenIfAnswerChanged() {
        WrongQuestionPractice p=practice("SIMILAR");p.setSubmittedAt(LocalDateTime.now());
        p.setResultJson("{\"correct\":false,\"masteryDelta\":[]}");ready(p);
        Map<String,Object> result=service.submit("s1",7L,answer("B"));
        assertEquals(false,result.get("correct"));assertEquals(true,result.get("replayed"));
        verifyNoInteractions(mastery,records,memories,wrongService);
    }
    @Test void failedMasteryAbortsRemainingWrites() {
        ready(practice("SIMILAR"));when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        when(mastery.updateMasteryWithDelta(anyString(),anyString(),anyInt(),anyInt(),anyInt()))
                .thenThrow(new IllegalStateException("write failed"));
        assertThrows(IllegalStateException.class,()->service.submit("s1",7L,answer("B")));
        verifyNoInteractions(records,memories);verify(practices,never()).complete(any());
    }
    @Test void partialTextDoesNotCountAsCorrect() {
        WrongQuestionPractice p=practice("SIMILAR");p.setOptions("[]");p.setCorrectAnswer("had studied");ready(p);
        when(wrongs.selectByIdAndStudentId(7L,"s1")).thenReturn(wrong);
        WrongQuestion child=new WrongQuestion();child.setId(8L);
        when(wrongService.recordWrong(anyString(),anyString(),isNull(),anyString(),anyString(),anyString(),
                anyString(),anyString(),anyString(),anyInt(),isNull(),isNull())).thenReturn(child);
        when(mastery.updateMasteryWithDelta("s1","kg1",0,1,3)).thenReturn(new MasteryDeltaDTO("kg1",null,50,40,false));
        when(records.insertRecord(any())).thenAnswer(call -> { ((demo16.backend.entity.LearningRecord) call.getArgument(0)).setId(101L); return 1; });when(practices.complete(any())).thenReturn(1);
        assertEquals(false,service.submit("s1",7L,answer("had")).get("correct"));
    }
}
