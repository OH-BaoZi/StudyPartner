package demo16.backend.service;

import demo16.backend.ai.client.AiModelClient;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.DiagnosisRequestDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.StudentDiagnosisHistory;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UploadDiagnosisScopeTest {
    @Mock private AIService ai;
    @Mock private StudentProfileService profiles;
    @Mock private DiagnosisHistoryService history;
    private DiagnosisServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DiagnosisServiceImpl();
        ReflectionTestUtils.setField(service, "aiService", ai);
        ReflectionTestUtils.setField(service, "studentProfileService", profiles);
        ReflectionTestUtils.setField(service, "diagnosisHistoryService", history);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fileAndTextUploadsCannotCreateListeningOrSpeakingAssessments(boolean attachFile) {
        DiagnosisRequestDTO request = request();
        if (attachFile) {
            request.setFile(new MockMultipartFile("file", "translation.txt", "text/plain",
                    "A student's written translation.".getBytes(StandardCharsets.UTF_8)));
        }
        Map<String, Object> response = Map.of(
                "success", true, "grammarScore", 65,
                "listeningScore", 98, "speakingScore", 90,
                "weaknesses", List.of("时态一致性", "听力理解", "pronunciation", "听说能力"),
                "strengths", "[\"阅读理解\",\"口语表达\",\"ORAL fluency\"]");
        when(ai.analyzeDiagnosis(eq("s1"), eq(request.getFile()), anyString(), eq("CET4")))
                .thenReturn(response);

        StudentProfile result = service.diagnoseByFile(request);

        assertEquals(65, result.getGrammarScore());
        assertNull(result.getListeningScore());
        assertNull(result.getSpeakingScore());
        assertEquals("[\"时态一致性\"]", result.getWeaknesses());
        assertEquals("[\"阅读理解\"]", result.getStrengths());
        verify(profiles).save(result);
        ArgumentCaptor<StudentDiagnosisHistory> snapshot = ArgumentCaptor.forClass(StudentDiagnosisHistory.class);
        verify(history).save(snapshot.capture());
        assertEquals("FILE", snapshot.getValue().getSource());
        assertNull(snapshot.getValue().getListeningScore());
        assertNull(snapshot.getValue().getSpeakingScore());
        // 不修改模型响应本身，也兼容不可变 Map。
        assertEquals(98, response.get("listeningScore"));
    }

    @Test
    void uploadPreservesExistingScoresIncludingZeroWhenModelReturnsInvalidAudioScores() {
        StudentProfile previous = new StudentProfile();
        previous.setStudentId("s1");
        previous.setGrammarScore(50);
        previous.setListeningScore(0);
        previous.setSpeakingScore(84);
        when(profiles.getLatestByStudentId("s1")).thenReturn(previous);
        when(ai.analyzeDiagnosis(eq("s1"), isNull(), anyString(), eq("CET4")))
                .thenReturn(Map.of("success", true, "grammarScore", 70,
                        "listeningScore", "NaN", "speakingScore", -1));

        StudentProfile result = service.diagnoseByFile(request());

        assertEquals(70, result.getGrammarScore());
        assertEquals(0, result.getListeningScore());
        assertEquals(84, result.getSpeakingScore());
        assertEquals(50, previous.getGrammarScore());
        verify(profiles).save(result);
        ArgumentCaptor<StudentDiagnosisHistory> snapshot = ArgumentCaptor.forClass(StudentDiagnosisHistory.class);
        verify(history).save(snapshot.capture());
        assertEquals(0, snapshot.getValue().getListeningScore());
        assertEquals(84, snapshot.getValue().getSpeakingScore());
    }

    @Test
    void secondUploadOnlyUpdatesAbilitiesSupportedByTheNewMaterial() {
        StudentProfile previous = new StudentProfile();
        previous.setStudentId("s1");
        previous.setVocabularyScore(61);
        previous.setGrammarScore(62);
        previous.setReadingScore(63);
        previous.setListeningScore(0);
        previous.setWritingScore(65);
        previous.setSpeakingScore(null);
        when(profiles.getLatestByStudentId("s1")).thenReturn(previous);
        when(ai.analyzeDiagnosis(eq("s1"), isNull(), anyString(), eq("CET4")))
                .thenReturn(Map.of("success", true, "readingScore", 80));

        StudentProfile result = service.diagnoseByFile(request());

        assertEquals(61, result.getVocabularyScore());
        assertEquals(62, result.getGrammarScore());
        assertEquals(80, result.getReadingScore());
        assertEquals(0, result.getListeningScore());
        assertEquals(65, result.getWritingScore());
        assertNull(result.getSpeakingScore());
        assertEquals(63, previous.getReadingScore());
        verify(profiles).save(result);
        ArgumentCaptor<StudentDiagnosisHistory> saved = ArgumentCaptor.forClass(StudentDiagnosisHistory.class);
        verify(history).save(saved.capture());
        assertEquals("FILE", saved.getValue().getSource());
        assertEquals(62, saved.getValue().getGrammarScore());
        assertEquals(80, saved.getValue().getReadingScore());
    }

    @Test
    void audioOnlyModelResultsAreInsufficientAndNeverWriteProfileOrHistory() {
        for (Map<String, Object> response : List.<Map<String, Object>>of(
                Map.of("success", true, "listeningScore", 90),
                Map.of("success", true, "speakingScore", 80),
                Map.of("success", true, "listeningScore", 0, "speakingScore", 100))) {
            when(ai.analyzeDiagnosis(eq("s1"), isNull(), anyString(), eq("CET4"))).thenReturn(response);
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> service.diagnoseByFile(request()));
            assertTrue(failure.getMessage().contains("材料不足"));
            verifyNoInteractions(profiles, history);
        }
    }

    @Test
    void uploadPromptNeverDemonstratesNumericListeningOrSpeakingScores() {
        AIService actualAi = new AIService();
        AiModelClient client = mock(AiModelClient.class);
        when(client.chat(anyList(), isNull(), eq("none"), anyDouble(), eq(true)))
                .thenAnswer(call -> {
                    List<Map<String, Object>> messages = call.getArgument(0);
                    String prompt = messages.get(1).get("content").toString();
                    assertFalse(prompt.contains("- 词汇：0分"));
                    assertFalse(prompt.contains("- 语法：0分"));
                    assertFalse(prompt.contains("- 阅读：0分"));
                    assertFalse(prompt.contains("- 写作：0分"));
                    assertFalse(prompt.matches("(?s).*\"(?:listeningScore|speakingScore)\"\\s*:\\s*\\d+.*"));
                    assertTrue(prompt.contains("请通过训练提升分数"));
                    return new AiModelClient.AiModelResponse(true, "stop",
                            "{\"success\":true,\"grammarScore\":65,\"listeningScore\":null,\"speakingScore\":null}",
                            Map.of(), List.of(), false, null);
                });
        ReflectionTestUtils.setField(actualAi, "aiModelClient", client);

        Map<String, Object> result = actualAi.analyzeDiagnosis("s1", null, "听力自述不能作为评估依据", "CET4");

        assertEquals(true, result.get("success"));
        assertEquals(65, result.get("grammarScore"));
        assertNull(result.get("listeningScore"));
        assertNull(result.get("speakingScore"));
    }

    private DiagnosisRequestDTO request() {
        DiagnosisRequestDTO request = new DiagnosisRequestDTO();
        request.setStudentId("s1");
        request.setDescription("翻译练习与语法作业");
        request.setExamType("CET4");
        return request;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void planGenerationAndAdjustmentKeepUnassessedAbilitiesDistinctFromZero(boolean hasTrainingScores) {
        AIService actualAi = new AIService();
        AiModelClient client = mock(AiModelClient.class);
        when(client.chat(anyList(), isNull(), eq("none"), anyDouble(), eq(true)))
                .thenAnswer(call -> {
                    List<Map<String, Object>> messages = call.getArgument(0);
                    String prompt = messages.get(1).get("content").toString();
                    if (hasTrainingScores) {
                        assertTrue(prompt.contains("- 听力：0分"));
                        assertTrue(prompt.contains("- 口语：84分"));
                    } else {
                        assertTrue(prompt.contains("- 听力：未评估，请通过训练提升分数"));
                        assertTrue(prompt.contains("- 口语：未评估，请通过训练提升分数"));
                        assertFalse(prompt.contains("- 听力：0分"));
                        assertFalse(prompt.contains("- 口语：0分"));
                    }
                    return new AiModelClient.AiModelResponse(true, "stop",
                            "{\"planName\":\"训练计划\",\"tasks\":[{\"type\":\"GRAMMAR\",\"detail\":\"时态训练\",\"duration\":10}]}",
                            Map.of(), List.of(), false, null);
                });
        ReflectionTestUtils.setField(actualAi, "aiModelClient", client);
        ReflectionTestUtils.setField(actualAi, "dailyPlanAllocator", new demo16.backend.service.plan.DailyPlanAllocator());
        var context = mock(demo16.backend.ai.context.PromptContextService.class);
        when(context.buildSummary(eq("s1"), any(StudentProfile.class))).thenReturn("");
        ReflectionTestUtils.setField(actualAi, "promptContextService", context);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("s1");
        profile.setExamType("CET4");
        if (hasTrainingScores) {
            profile.setListeningScore(0);
            profile.setSpeakingScore(84);
        }

        assertNotNull(actualAi.createLearningPlans(profile, new GeneratePlanDTO()).get("tasks"));
        assertNotNull(actualAi.adjustLearningPlans(profile, Map.of(), new AdjustPlanDTO()).get("tasks"));
        verify(context).buildSummary(eq("s1"), same(profile));
        verify(context, never()).buildSummary(anyString());
        verify(client, times(2)).chat(anyList(), isNull(), eq("none"), anyDouble(), eq(true));
    }
}
