package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.AIAdjustPlanDTO;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.dto.ProgressUpdateDTO;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.LearningRecord;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.PlanService;
import demo16.backend.service.AI.AIService;
import demo16.backend.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@Slf4j
@RequestMapping("/api/plan")
@Tag(name="学习计划管理", description = "学习计划crud")
public class PlanController {

    @Autowired
    private PlanService planService;
    @Autowired
    private AIService aIService;
    @Autowired
    private CurrentUser currentUser;
    @Autowired
    private LearningRecordService learningRecordService;
    @Autowired
    private PlanReflectionService planReflectionService;

    /** 用户主动触发审核，返回真实保存结果。 */
    @PostMapping("/reflect")
    public Result reflect() {
        boolean updated = planReflectionService.reestimateFromInteraction(currentUser.requiredStudentId());
        return Result.success(Map.of("updated", updated,
                "message", updated ? "学情审核通过，画像已更新；新计划仍需确认后保存。"
                        : "本次未更新画像：学习证据不足或审核未通过，原画像已保留。"));
    }

    //生成学习计划
    @PostMapping("generate")
    public Result generate(@RequestBody GeneratePlanDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        log.info("智能生成学习计划");
        LearningPlan plan = planService.generatePlan(dto);
        return Result.success(plan);
    }

    //获取历史计划列表
    @GetMapping("/history/{studentId}")
    public Result getHistoryPlans(@PathVariable String studentId){
        studentId = currentUser.requiredStudentId();
        log.info("获取历史计划");
        List<LearningPlan> plans = planService.getHistoryPlans(studentId);
        return Result.success(plans);
    }

    //获取今日学习计划
    @GetMapping("/today/{studentId}")
    public Result getTodayPlan(@PathVariable String studentId){
        studentId = currentUser.requiredStudentId();
        log.info("获取今日学习计划,学生ID: {}", studentId);
        LearningPlan plan = planService.getTodayPlan(studentId);
        return Result.success(plan);
    }

    //获取计划详情
    @GetMapping("/{planId}")
    public Result getPlansDetail(@PathVariable Long planId){
        log.info("获取计划详情，{}",planId);
        LearningPlan plan = planService.getPlanDetailById(planId, currentUser.requiredStudentId());
        return Result.success(plan);
    }

    //更新计划进度
    @PutMapping("/progress/{planId}")
    public Result updateProgress(@PathVariable Long planId, @RequestBody ProgressUpdateDTO dto){
        log.info("更行计划进度{}",planId);
        planService.updatePlanProgress(planId, currentUser.requiredStudentId(), dto.getProgress());
        return Result.success();
    }

    //调整计划内容 手动
    @PutMapping("/adjust/{planId}")
    public Result adjustPlan(@PathVariable Long planId, @RequestBody AdjustPlanDTO dto) {
        LearningPlan plan = planService.adjustPlan(planId, currentUser.requiredStudentId(), dto);
        return Result.success(plan);
    }

    //智能ai调整计划内容
    @PutMapping("/adjustByAI/{planId}")
    public Result adjustPlanByAI(@PathVariable Long planId, @RequestBody AIAdjustPlanDTO dto){
        log.info("ai智能调整计划,{}",planId);
        Map<String, Object> adjustedPlan = aIService.adjustLearningPlans(
                planId, currentUser.requiredStudentId(), dto);
        return Result.success(adjustedPlan);
    }

    /**
     * 重新生成计划（会停用旧计划）
     */
    @PostMapping("/regenerate/{studentId}")
    public Result regeneratePlan(@PathVariable String studentId, @RequestBody GeneratePlanDTO dto) {
        studentId = currentUser.requiredStudentId();
        dto.setStudentId(studentId);
        LearningPlan plan = planService.regeneratePlan(studentId, dto);
        return Result.success(plan);
    }

    // ==================== Delete ====================

    /**
     * 删除计划（软删除，设置 is_active=0）
     */
    @DeleteMapping("/{planId}")
    public Result deletePlan(@PathVariable Long planId) {
        planService.deletePlan(planId, currentUser.requiredStudentId());
        return Result.success();
    }

    /**
     * AI 识别学生上传的作业文件，判断任务完成情况
     */
    @PostMapping("/verify-submission")
    public Result verifySubmission(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "taskName", required = false) String taskName,
            @RequestParam(value = "taskType", required = false) String taskType,
            @RequestParam(value = "taskDetail", required = false) String taskDetail) {
        log.info("AI 识别作业提交：taskName={}, taskType={}, fileSize={}", taskName, taskType, file.getSize());
        if (file == null || file.isEmpty()) {
            return Result.error("请上传作业文件");
        }
        Map<String, Object> result = aIService.verifyTaskSubmission(file, taskName, taskType, taskDetail);
        if (Boolean.TRUE.equals(result.get("completed"))) {
            String studentId = currentUser.requiredStudentId();
            String normalizedType = taskType == null || taskType.isBlank()
                    ? "WRITING" : taskType.trim().toUpperCase();
            int score = result.get("score") instanceof Number number ? number.intValue() : 0;

            LearningRecord record = new LearningRecord();
            record.setStudentId(studentId);
            record.setTaskType(normalizedType);
            record.setContent(taskName == null || taskName.isBlank() ? "作业验收" : taskName);
            record.setScore(Math.max(0, Math.min(100, score)));
            record.setAiFeedback(result.get("feedback") == null ? null : result.get("feedback").toString());
            learningRecordService.insert(record);

            try {
                planReflectionService.updateFromTaskResult(studentId, normalizedType, record.getScore());
            } catch (Exception e) {
                log.warn("作业验收后学情更新失败（不影响验收结果）: {}", e.getMessage());
            }
        }
        return Result.success(result);
    }


}
