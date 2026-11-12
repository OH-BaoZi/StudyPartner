package demo16.backend.controller;

import demo16.backend.application.learning.LearningReportService;
import demo16.backend.application.learning.ReportPeriod;
import demo16.backend.common.Result;
import demo16.backend.dto.LearningReportDTO;
import demo16.backend.security.CurrentUser;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/learning/report")
public class LearningReportController {
    private final CurrentUser currentUser;
    private final LearningReportService reports;

    public LearningReportController(CurrentUser currentUser, LearningReportService reports) {
        this.currentUser = currentUser;
        this.reports = reports;
    }

    @GetMapping
    public Result<LearningReportDTO> get(@RequestParam(defaultValue = "WEEK") String period) {
        return Result.success(reports.getReport(currentUser.requiredStudentId(), ReportPeriod.parse(period), false));
    }

    @PostMapping("/analyze")
    public Result<LearningReportDTO> analyze(@RequestParam(defaultValue = "WEEK") String period) {
        return Result.success(reports.getReport(currentUser.requiredStudentId(), ReportPeriod.parse(period), true));
    }
}
