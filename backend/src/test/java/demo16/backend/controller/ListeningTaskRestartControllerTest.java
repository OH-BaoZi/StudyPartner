package demo16.backend.controller;

import demo16.backend.dto.RestartListeningTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.ListeningTaskRestartService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

class ListeningTaskRestartControllerTest {
    @Test
    void usesTheAuthenticatedStudentForRestarting() {
        var currentUser = mock(CurrentUser.class);
        var service = mock(ListeningTaskRestartService.class);
        var controller = new ListeningController(mock(LearningController.class), service, currentUser);
        var dto = new RestartListeningTaskDTO(); dto.setTaskId(17L); dto.setPracticeId("previous-practice");
        var prepared = new TaskResultDTO();
        when(currentUser.requiredStudentId()).thenReturn("student-a");
        when(service.restart("student-a", dto)).thenReturn(prepared);
        assertSame(prepared, controller.restart(dto).getData());
        verify(service).restart("student-a", dto);
    }
}
