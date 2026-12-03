package demo16.backend.service;

import demo16.backend.ai.context.PromptContextService;
import demo16.backend.application.knowledge.StudentMasteryService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.StudentWordReviewMapper;
import demo16.backend.mapper.WrongQuestionMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrammarPromptContextTest {
    @Test
    void grammarContextUsesOnlyGrammarMasteryAndCurrentStudentsRecentWrongQuestions() {
        StudentProfileService profiles = mock(StudentProfileService.class);
        StudentMasteryService masteries = mock(StudentMasteryService.class);
        KnowledgeGraphService graph = mock(KnowledgeGraphService.class);
        WrongQuestionMapper wrongs = mock(WrongQuestionMapper.class);
        LearningMemoryService memories = mock(LearningMemoryService.class);

        KnowledgeGraph tense = new KnowledgeGraph();
        tense.setKnowledgeId("KG_TENSE"); tense.setKnowledgeName("时态"); tense.setKnowledgeType("GRAMMAR");
        KnowledgeGraph vocabulary = new KnowledgeGraph();
        vocabulary.setKnowledgeId("KG_WORD"); vocabulary.setKnowledgeName("核心词汇"); vocabulary.setKnowledgeType("VOCABULARY");
        when(graph.getByType("GRAMMAR")).thenReturn(List.of(tense));
        when(graph.getAll()).thenReturn(List.of(tense, vocabulary));

        StudentKnowledgeMastery weakGrammar = mastery("KG_TENSE", 35);
        StudentKnowledgeMastery strongGrammar = mastery("KG_OTHER", 92);
        StudentKnowledgeMastery weakVocabulary = mastery("KG_WORD", 10);
        when(masteries.getByStudentId("student-1"))
                .thenReturn(List.of(weakGrammar, strongGrammar, weakVocabulary));
        WrongQuestion wrong = new WrongQuestion();
        wrong.setKnowledgeName("时态"); wrong.setWrongCount(2);
        when(wrongs.selectRecentUnresolvedGrammar("student-1", 5)).thenReturn(List.of(wrong));

        PromptContextService context = new PromptContextService(profiles, masteries, graph,
                mock(StudentWordReviewMapper.class), wrongs, memories);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student-1"); profile.setExamType("CET6"); profile.setGrammarScore(42);
        profile.setWeaknesses("[\"时态\"]");

        String prompt = context.buildGrammarSummary("student-1", profile);

        assertTrue(prompt.contains("考试类型：CET6"));
        assertTrue(prompt.contains("语法能力分数：42/100"));
        assertTrue(prompt.contains("时态=35%"));
        assertTrue(prompt.contains("时态（错 2 次）"));
        assertFalse(prompt.contains("核心词汇"));
        assertFalse(prompt.contains("KG_OTHER"));
        verify(wrongs).selectRecentUnresolvedGrammar("student-1", 5);
        verify(profiles, never()).getLatestByStudentId(anyString());
    }

    private StudentKnowledgeMastery mastery(String id, int level) {
        StudentKnowledgeMastery mastery = new StudentKnowledgeMastery();
        mastery.setKnowledgeId(id); mastery.setMasteryLevel(level);
        return mastery;
    }
}
