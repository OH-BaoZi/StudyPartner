package demo16.backend.controller;

import demo16.backend.application.learning.LearningReportService;
import demo16.backend.application.learning.ReportPeriod;
import demo16.backend.common.GlobalExceptionHandler;
import demo16.backend.dto.LearningReportDTO;
import demo16.backend.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LearningReportControllerTest {
    private final LearningReportService reports = mock(LearningReportService.class);
    private final MockHttpServletRequest identity = new MockHttpServletRequest();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new LearningReportController(new CurrentUser(identity), reports))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(reports.getReport(anyString(), any(), anyBoolean())).thenReturn(new LearningReportDTO());
    }

    @Test
    void bothEndpointsRequireIdentityBeforeReadingOrGeneratingReports() throws Exception {
        mvc.perform(get("/api/learning/report")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/learning/report/analyze")).andExpect(status().isUnauthorized());
        verifyNoInteractions(reports);
    }

    @Test
    void clientStudentIdCannotChangeTheOwnerOfEitherReport() throws Exception {
        identity.setAttribute("studentId", "current-student");
        mvc.perform(get("/api/learning/report").param("studentId", "victim").param("period", "DAY"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
        mvc.perform(post("/api/learning/report/analyze").param("studentId", "victim").param("period", "ALL"))
                .andExpect(status().isOk());
        verify(reports).getReport("current-student", ReportPeriod.DAY, false);
        verify(reports).getReport("current-student", ReportPeriod.ALL, true);
        verifyNoMoreInteractions(reports);
    }

    @Test
    void invalidPeriodDoesNotSilentlyReturnAnotherTimeRange() throws Exception {
        identity.setAttribute("studentId", "current-student");
        mvc.perform(get("/api/learning/report").param("period", "MONTH"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400));
        verifyNoInteractions(reports);
    }
}
