package demo16.backend.service;

import demo16.backend.ai.client.AiModelClient;
import demo16.backend.ai.client.VisionModelClient;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.dto.DiagnosisRequestDTO;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DiagnosisFailureSafetyTest {
    @Test void diagnosisImagesUseConfiguredVisionClientAndKeepOcrFailuresEmpty() throws Exception {
        for (boolean fails : List.of(false, true)) {
            AIService ai = new AIService();
            VisionModelClient vision = mock(VisionModelClient.class);
            if (fails) when(vision.extractText(anyString(), eq("image/png")))
                    .thenThrow(new IllegalStateException("vision unavailable"));
            else when(vision.extractText(anyString(), eq("image/png"))).thenReturn("Visible English text");
            ReflectionTestUtils.setField(ai, "visionModelClient", vision);
            ReflectionTestUtils.setField(ai, "imageValidator", new demo16.backend.service.wrong.QuestionImageValidator());
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
            var file = new MockMultipartFile("file", "question.png", "image/png", bytes.toByteArray());
            assertEquals(fails ? "" : "Visible English text", ai.extractFileContent(file));
            verify(vision).extractText(java.util.Base64.getEncoder().encodeToString(bytes.toByteArray()), "image/png");
        }
    }

    @Test void unavailableModelAndInvalidJsonAreNotPromotedToSuccessfulZeroScores() {
        for (String content : List.of("failure", "not JSON", "null")) {
            AIService ai = new AIService();
            AiModelClient model = mock(AiModelClient.class);
            when(model.chat(anyList(), isNull(), anyString(), anyDouble(), eq(true), eq(true)))
                    .thenReturn(content.equals("failure") ? AiModelClient.AiModelResponse.failure("offline")
                            : new AiModelClient.AiModelResponse(true, "stop", content, Map.of(), List.of(), false, null));
            ReflectionTestUtils.setField(ai, "aiModelClient", model);
            Map<String, Object> result = ai.analyzeDiagnosis("s1", null, "文字材料", "CET4");
            assertTrue(result == null || !Boolean.TRUE.equals(result.get("success")));
        }
    }

    @Test void failedEmptyAndInvalidScoresDoNotWriteProfileOrHistory() {
        for (Map<String, Object> response : List.<Map<String, Object>>of(
                Map.of("success", false, "grammarScore", 0), Map.of("success", true),
                Map.of("success", true, "grammarScore", -1),
                Map.of("success", true, "grammarScore", 101),
                Map.of("success", true, "grammarScore", 55.5),
                Map.of("success", true, "grammarScore", "NaN"))) {
            AIService ai = mock(AIService.class);
            when(ai.analyzeDiagnosis(anyString(), isNull(), anyString(), anyString())).thenReturn(response);
            StudentProfileService profiles = mock(StudentProfileService.class);
            DiagnosisHistoryService history = mock(DiagnosisHistoryService.class);
            DiagnosisServiceImpl service = service(ai, profiles, history);
            assertThrows(IllegalStateException.class, () -> service.diagnoseByFile(request()));
            verifyNoInteractions(profiles, history);
        }
    }

    @Test void successfulPartialDiagnosisPreservesUnassessedAbilitiesAndExistingSettings() {
        AIService ai = mock(AIService.class);
        when(ai.analyzeDiagnosis(anyString(), isNull(), anyString(), anyString()))
                .thenReturn(Map.of("success", true, "grammarScore", 65));
        StudentProfile old = new StudentProfile();
        old.setStudentId("s1"); old.setGrammarScore(50); old.setListeningScore(72);
        old.setWeaknesses("[\"听力\"]"); old.setDailyMinutes(30);
        StudentProfileService profiles = mock(StudentProfileService.class);
        when(profiles.getLatestByStudentId("s1")).thenReturn(old);
        DiagnosisHistoryService history = mock(DiagnosisHistoryService.class);
        StudentProfile result = service(ai, profiles, history).diagnoseByFile(request());
        assertEquals(65, result.getGrammarScore()); assertEquals(72, result.getListeningScore());
        assertEquals(30, result.getDailyMinutes()); assertNull(result.getSpeakingScore());
        assertEquals(old.getWeaknesses(), result.getWeaknesses());
        assertEquals(50, old.getGrammarScore());
        verify(profiles).save(result); verify(history).save(any());
    }

    private DiagnosisServiceImpl service(AIService ai, StudentProfileService profiles, DiagnosisHistoryService history) {
        DiagnosisServiceImpl service = new DiagnosisServiceImpl();
        ReflectionTestUtils.setField(service, "aiService", ai);
        ReflectionTestUtils.setField(service, "studentProfileService", profiles);
        ReflectionTestUtils.setField(service, "diagnosisHistoryService", history);
        return service;
    }

    private DiagnosisRequestDTO request() {
        DiagnosisRequestDTO request = new DiagnosisRequestDTO();
        request.setStudentId("s1"); request.setDescription("材料"); request.setExamType("CET4");
        return request;
    }
}
