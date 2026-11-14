package demo16.backend.controller;

import demo16.backend.entity.StudentProfile;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.DiagnosisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WritingTopicControllerTest {
    private final AIService ai = mock(AIService.class);
    private final DiagnosisService diagnosis = mock(DiagnosisService.class);
    private final CurrentUser user = mock(CurrentUser.class);
    private final StudentProfile profile = new StudentProfile();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        LearningController controller = new LearningController();
        ReflectionTestUtils.setField(controller, "aiService", ai);
        ReflectionTestUtils.setField(controller, "diagnosisService", diagnosis);
        ReflectionTestUtils.setField(controller, "currentUser", user);
        var expressions=mock(demo16.backend.service.learning.ExpressionSubmissionService.class);
        ReflectionTestUtils.setField(controller,"expressions",expressions);
        when(expressions.issue(eq("trusted"),eq("WRITING"),anyMap(),isNull())).thenAnswer(call -> call.getArgument(2));
        when(user.requiredStudentId()).thenReturn("trusted");
        when(diagnosis.getStudentProfile("trusted")).thenReturn(profile);
        mvc = MockMvcBuilders.standaloneSetup(new PracticeController(controller)).build();
    }

    @Test
    void forwardsRegenerationContextAndUsesAuthenticatedIdentity() throws Exception {
        when(ai.generateWritingTopic(profile, "邀请函", "上一题材料"))
                .thenReturn(Map.of("success", true, "detail", "新题材料"));

        mvc.perform(get("/api/learning/writing/generate-topic")
                        .param("studentId", "forged").param("taskName", "邀请函").param("previousDetail", "上一题材料"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.detail").value("新题材料"));

        verify(diagnosis).getStudentProfile("trusted");
        verify(diagnosis, never()).getStudentProfile("forged");
        verify(ai).generateWritingTopic(profile, "邀请函", "上一题材料");
    }

    @Test
    void keepsTheOriginalGetRequestCompatibleWithoutPreviousMaterial() throws Exception {
        when(ai.generateWritingTopic(profile, null, null)).thenReturn(Map.of("success", true));

        mvc.perform(get("/api/learning/writing/generate-topic"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true));

        verify(ai).generateWritingTopic(profile, null, null);
    }
}
