package demo16.backend.service;

import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.service.impl.LearningServiceImpl;
import demo16.backend.service.impl.PlanServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnershipBoundaryTest {

    @Mock
    private LearningPlanMapper learningPlanMapper;
    @Mock
    private PlanTaskMapper planTaskMapper;

    @Test
    void studentACannotReadStudentBPlan() {
        PlanServiceImpl service = new PlanServiceImpl();
        ReflectionTestUtils.setField(service, "learningPlanMapper", learningPlanMapper);
        when(learningPlanMapper.selectDetailByIdAndStudentId(42L, "student-a"))
                .thenReturn(null);

        assertThrows(ResourceNotFoundException.class,
                () -> service.getPlanDetailById(42L, "student-a"));
        verify(learningPlanMapper).selectDetailByIdAndStudentId(42L, "student-a");
    }

    @Test
    void studentACanReadOnlyOwnTask() {
        LearningServiceImpl service = new LearningServiceImpl(learningPlanMapper, planTaskMapper);
        when(planTaskMapper.selectByIdAndStudentId(7L, "student-a")).thenReturn(null);

        assertThrows(ResourceNotFoundException.class,
                () -> service.getTaskDetail(7L, "student-a"));

        PlanTask ownTask = new PlanTask();
        ownTask.setId(8L);
        ownTask.setStudentId("student-a");
        when(planTaskMapper.selectByIdAndStudentId(8L, "student-a")).thenReturn(ownTask);

        assertEquals(ownTask, service.getTaskDetail(8L, "student-a"));
        verify(planTaskMapper).selectByIdAndStudentId(7L, "student-a");
        verify(planTaskMapper).selectByIdAndStudentId(8L, "student-a");
    }
}
