package demo16.backend.controller;

import demo16.backend.entity.LearningMaterial;
import demo16.backend.function.ListeningTool;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.DiagnosisService;
import demo16.backend.service.LearningService;
import demo16.backend.service.learning.FreePracticeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListeningMaterialContextTest {
    @Mock LearningService learningService;
    @Mock ListeningTool listeningTool;
    @Mock demo16.backend.service.learning.ListeningContentService listeningContent;
    @Mock CurrentUser currentUser;
    @Mock DiagnosisService diagnosisService;
    @Mock FreePracticeService freePractices;
    @InjectMocks LearningController controller;

    private LearningMaterial material(boolean published) {
        LearningMaterial material = new LearningMaterial();
        material.setId(31L);
        material.setTitle("原听力材料");
        material.setCategory("CET4");
        material.setMaterialType("LISTENING");
        material.setIsPublished(published);
        return material;
    }

    @Test
    void bindsStoredMaterialInsteadOfClientTitleOrIdentity() {
        when(currentUser.requiredStudentId()).thenReturn("s1");
        when(learningService.getMaterialById(31L)).thenReturn(material(true));
        List<Map<String, Object>> questions = List.of(Map.of("stem", "question"));
        when(listeningContent.prepare(argThat(m -> m.getId()==31L && "原听力材料".equals(m.getTitle())), isNull()))
                .thenReturn(Map.of("materialId",31L,"questions",questions));

        controller.generateListeningQuestions(Map.of("materialId", 31, "title", "伪造标题", "studentId", "other"));

        verify(freePractices).issue("s1", "LISTENING", questions, Map.of("materialId", 31L));
    }

    @Test
    void unavailableMaterialDoesNotIssueOrCallModel() {
        when(learningService.getMaterialById(31L)).thenReturn(material(false));
        assertEquals(404, controller.generateListeningQuestions(Map.of("materialId", 31)).getCode());
        verifyNoInteractions(listeningTool, freePractices);
    }
}
