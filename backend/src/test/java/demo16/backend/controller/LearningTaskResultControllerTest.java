package demo16.backend.controller;

import demo16.backend.common.GlobalExceptionHandler;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.LearningTaskResultService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LearningTaskResultControllerTest {
    private final LearningTaskResultService results = mock(LearningTaskResultService.class);
    private final LearningController delegate = mock(LearningController.class);
    private final MockHttpServletRequest identity = new MockHttpServletRequest();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new LearningTaskController(delegate, results, new CurrentUser(identity)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void readingResultsRequiresLogin() throws Exception {
        mvc.perform(get("/api/learning/task/91/result")).andExpect(status().isUnauthorized());
        verifyNoInteractions(results, delegate);
    }

    @Test
    void usesTheCurrentStudentEvenIfTheClientSpecifiesAnotherOwner() throws Exception {
        identity.setAttribute("studentId", "student-a");
        when(results.getCompletedResult(91L, "student-a")).thenReturn(Map.of("record", Map.of("score", 0)));
        mvc.perform(get("/api/learning/task/91/result").param("studentId", "student-b"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.record.score").value(0));
        verify(results).getCompletedResult(91L, "student-a");
        verifyNoMoreInteractions(results);
        verifyNoInteractions(delegate);
    }

    @Test
    void aForeignTaskReturnsNotFound() throws Exception {
        identity.setAttribute("studentId", "student-b");
        when(results.getCompletedResult(91L, "student-b")).thenThrow(new ResourceNotFoundException("任务不存在"));
        mvc.perform(get("/api/learning/task/91/result")).andExpect(status().isNotFound());
        verifyNoInteractions(delegate);
    }
}
