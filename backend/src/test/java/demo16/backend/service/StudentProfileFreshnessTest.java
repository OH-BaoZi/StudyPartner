package demo16.backend.service;

import demo16.backend.application.student.StudentProfileService;
import demo16.backend.application.student.StudentProfileServiceImpl;
import demo16.backend.application.knowledge.StudentMasteryService;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.tools.GetStudentProfileTool;
import demo16.backend.ai.context.PromptContextService;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.service.cache.ProfileCacheService;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import demo16.backend.util.RedisUtil;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudentProfileFreshnessTest {
    @Test
    void profileEndpointReadsTheSavedAssessmentEvenWhenAnOlderCacheExists() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        ProfileCacheService cache = mock(ProfileCacheService.class);
        StudentProfile old = new StudentProfile(); old.setVocabularyScore(40);
        StudentProfile latest = new StudentProfile();
        latest.setStudentId("student"); latest.setVocabularyScore(91); latest.setGrammarScore(36);
        latest.setReadingScore(74); latest.setListeningScore(0); latest.setWritingScore(82);
        when(cache.getProfileWithCache("student")).thenReturn(old);
        when(mapper.selectStudentProfileById("student")).thenReturn(latest);
        StudentProfileService profiles = new StudentProfileServiceImpl(mapper, cache);
        assertSame(latest, profiles.getByStudentId("student"));
        DiagnosisServiceImpl diagnosis = new DiagnosisServiceImpl();
        ReflectionTestUtils.setField(diagnosis, "studentProfileService", profiles);

        assertSame(latest, diagnosis.getStudentProfile("student"));
        assertEquals(0, diagnosis.getStudentProfile("student").getListeningScore());
        assertNull(diagnosis.getStudentProfile("student").getSpeakingScore());
        verifyNoInteractions(cache);
    }

    @Test
    void everyReadUsesTheLatestSavedZeroWithoutFallingBackToAnEarlierScore() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        ProfileCacheService cache = mock(ProfileCacheService.class);
        StudentProfile old = new StudentProfile(); old.setStudentId("student"); old.setWritingScore(80);
        StudentProfile latest = new StudentProfile(); latest.setStudentId("student"); latest.setWritingScore(0);
        when(mapper.selectStudentProfileById("student")).thenReturn(old, latest, latest, null);
        StudentProfileService profiles = new StudentProfileServiceImpl(mapper, cache);

        assertEquals(80, profiles.getByStudentId("student").getWritingScore());
        assertEquals(0, profiles.getByStudentId("student").getWritingScore());
        assertEquals(0, profiles.getLatestByStudentId("student").getWritingScore());
        assertNull(profiles.getByStudentId("student"));
        verifyNoInteractions(cache);
    }

    @Test
    void legacyCacheReaderAlsoIgnoresRedisAndPropagatesDatabaseFailures() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        ProfileCacheService cache = new ProfileCacheService();
        ReflectionTestUtils.setField(cache, "studentProfileMapper", mapper);
        ReflectionTestUtils.setField(cache, "redisUtil", redis);
        StudentProfile old = new StudentProfile(); old.setWritingScore(80);
        StudentProfile latest = new StudentProfile(); latest.setWritingScore(0);
        when(redis.get("student:profile:student")).thenReturn(old);
        when(mapper.selectStudentProfileById("student")).thenReturn(latest, null)
                .thenThrow(new IllegalStateException("database unavailable"));

        assertEquals(0, cache.getProfileWithCache("student").getWritingScore());
        assertNull(cache.getProfileWithCache("student"));
        assertThrows(IllegalStateException.class, () -> cache.getProfileWithCache("student"));
        verifyNoInteractions(redis);
    }

    @Test
    void aiContextAndAgentToolUseTheLatestProfileIncludingZeroAndUnknownScores() {
        StudentProfileService profiles = mock(StudentProfileService.class);
        StudentProfile latest = new StudentProfile(); latest.setStudentId("student"); latest.setWritingScore(0);
        latest.setReadingScore(0); latest.setListeningScore(0); latest.setGrammarScore(0);
        when(profiles.getLatestByStudentId("student")).thenReturn(latest);
        StudentMasteryService masteries = mock(StudentMasteryService.class);
        KnowledgeGraphService graph = mock(KnowledgeGraphService.class);
        LearningMemoryService memory = mock(LearningMemoryService.class);
        when(masteries.getByStudentId("student")).thenReturn(List.of());
        when(graph.getAll()).thenReturn(List.of());
        when(memory.buildPromptMemory("student", 5)).thenReturn("");
        PromptContextService context = new PromptContextService(profiles, masteries, graph,
                mock(demo16.backend.mapper.StudentWordReviewMapper.class),
                mock(demo16.backend.mapper.WrongQuestionMapper.class), memory);

        assertTrue(context.buildSummary("student").contains("写作=0/100"));
        assertTrue(context.buildProfileBrief("student").contains("写作 0 / 口语 暂无"));
        assertTrue(context.buildContextSummary("student").contains("阅读 0 / 听力 0 / 语法 0"));
        Map<String, Object> result = new GetStudentProfileTool(profiles)
                .execute(Map.of("studentId", "another-student"), new AgentContext("student", "session"));
        Map<?, ?> scores = (Map<?, ?>) result.get("scores");
        assertEquals(0, scores.get("writing"));
        assertNull(scores.get("speaking"));
        verify(profiles, never()).getByStudentId(anyString());
        verify(profiles, never()).getLatestByStudentId("another-student");
    }
}
