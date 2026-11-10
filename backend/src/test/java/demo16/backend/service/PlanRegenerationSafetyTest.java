package demo16.backend.service;

import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.service.cache.ProfileCacheService;
import demo16.backend.service.impl.PlanServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlanRegenerationSafetyTest {
    private final PlanServiceImpl service = new PlanServiceImpl();
    private final ProfileCacheService profileCache = mock(ProfileCacheService.class);
    private final AIService ai = mock(AIService.class);
    private final LearningPlanMapper plans = mock(LearningPlanMapper.class);
    private final LearningPlanCacheService planCache = mock(LearningPlanCacheService.class);

    @BeforeEach
    void setup() {
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student");
        when(profileCache.getProfileWithCache("student")).thenReturn(profile);
        ReflectionTestUtils.setField(service, "profileCacheService", profileCache);
        ReflectionTestUtils.setField(service, "aIService", ai);
        ReflectionTestUtils.setField(service, "learningPlanMapper", plans);
        ReflectionTestUtils.setField(service, "learningPlanCacheService", planCache);
        ReflectionTestUtils.setField(service, "reflectionValidator", new LearningReflectionValidator());
    }

    @Test
    void invalidCandidateDoesNotDeactivateCurrentPlanOrInvalidateCache() {
        when(ai.createLearningPlans(any(), any())).thenReturn(Map.of());
        assertThrows(IllegalStateException.class,
                () -> service.regeneratePlan("student", new GeneratePlanDTO()));
        verifyNoInteractions(plans, planCache);
    }

    @Test
    void failedModelRequestDoesNotDeactivateCurrentPlanOrInvalidateCache() {
        when(ai.createLearningPlans(any(), any())).thenThrow(new IllegalStateException("simulated timeout"));
        assertThrows(IllegalStateException.class,
                () -> service.regeneratePlan("student", new GeneratePlanDTO()));
        verifyNoInteractions(plans, planCache);
    }
}
