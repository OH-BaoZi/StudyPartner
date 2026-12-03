package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
import demo16.backend.service.PlanService;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.service.LearningReflectionValidator;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.service.plan.DailyPlanAllocator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class PlanServiceImpl implements PlanService {

    @Autowired
    private StudentProfileService studentProfileService;
    @Autowired
    private AIService aIService;
    @Autowired
    private LearningPlanMapper learningPlanMapper;
    @Autowired
    private LearningPlanCacheService learningPlanCacheService;
    @Autowired
    private LearningWorkflowStateService learningWorkflowStateService;
    @Autowired
    private LearningReflectionValidator reflectionValidator;
    @Autowired
    private demo16.backend.service.plan.PlanUpdateService planUpdates;
    @Autowired
    private demo16.backend.service.plan.PlanContentValidator planValidator;
    @Autowired
    private DailyPlanAllocator dailyPlanAllocator;
    @Autowired private demo16.backend.mapper.PlanTaskMapper planTasks;
    @Autowired(required = false)
    private AiGenerationMetricsService generationMetrics;

    //生成学习计划
    @Override
    @Transactional
    public LearningPlan generatePlan(GeneratePlanDTO dto) {
        boolean manual = dto.getSchedule() != null;
        var trace = AiGenerationMetricsService.begin(manual ? null : generationMetrics, "plan.generate");
        try {
            log.info("开始为学生{}生成学习计划, requestId={}", dto.getStudentId(), trace.requestId());

            LearningPlan plan;
            if (manual) {
                plan = trace.phase("parse_manual_schedule", () -> parsePlanFromSchedule(dto.getStudentId(), dto));
            } else {
                // 生成时读取最新持久化画像，和计划页六维的来源保持一致。
                StudentProfile profile = trace.phase("load_profile", () ->
                        studentProfileService.getLatestByStudentId(dto.getStudentId()));
                if (profile == null) {
                    log.info("学生画像不存在:{}, requestId={}", dto.getStudentId(), trace.requestId());
                    throw new RuntimeException("学生画像不存在,请先进行学情诊断");
                }

                Map<String, Object> generatedPlan = trace.phase("ai_generate_plan", () ->
                        aIService.createLearningPlans(profile, dto));
                trace.phase("validate_plan", () -> {
                    if (!reflectionValidator.validatePlan(generatedPlan)) {
                        throw new IllegalStateException("AI 学习计划未通过结构化反思校验");
                    }
                    planValidator.validate(generatedPlan);
                });
                Map<String, Object> allocatedPlan = trace.phase("allocate_today", () ->
                        dailyPlanAllocator.allocateToday(generatedPlan, profile, java.time.LocalDate.now()));
                plan = trace.phase("parse_ai_result", () ->
                        parsePlanFromAIResult(dto.getStudentId(), allocatedPlan));
            }

            LearningPlan preparedPlan = plan;
            trace.phase("initialize_workflow", () -> learningWorkflowStateService.initialize(preparedPlan));
            LearningPlan saved = trace.phase("persist_plan", () -> planUpdates.replaceActive(preparedPlan, manual));
            trace.success();
            return saved;
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    //获取历史计划
    @Override
    public List<LearningPlan> getHistoryPlans(String studentId) {
        log.info("查询学生():{},",studentId);
        List<LearningPlan> plans = learningPlanMapper.selectHistoryPlan(studentId);
        return plans;
    }

    //获取计划详情
    @Override
    public LearningPlan getPlanDetailById(Long planId, String studentId) {
        log.info("查询计划详情:{},",planId);
        LearningPlan plan = learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) throw new ResourceNotFoundException("学习计划不存在");
        return plan;
    }

    //更新计划进度
    @Override
    @Transactional
    public void updatePlanProgress(Long planId, String studentId, Integer progress) {
        log.info("更新计划进度:{},",planId,progress);
        if (progress == null || progress < 0 || progress > 100) {
            throw new IllegalArgumentException("进度值必须在 0-100 之间");
        }
        if (learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId)==null) throw new ResourceNotFoundException("学习计划不存在");
        var tasks = planTasks.selectByPlanId(planId).stream().filter(t -> !"SKIPPED".equals(t.getStatus())).toList();
        int actual = tasks.isEmpty() ? 0 : (int)(tasks.stream().filter(t -> "COMPLETED".equals(t.getStatus())).count()*100/tasks.size());
        if (learningPlanMapper.updatePlanProgressOwned(planId, studentId, actual) == 0) {
            throw new ResourceNotFoundException("学习计划不存在");
        }
        learningPlanCacheService.evictLearningPlan(studentId);
        log.info("计划更新成功:{},",planId);
    }

    //调整计划内容
    @Override
    @Transactional
    public LearningPlan adjustPlan(Long planId, String studentId, AdjustPlanDTO dto) {
        log.info("调整计划内容:{},",planId,dto.getReason());
        LearningPlan plan = learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) {
            throw new ResourceNotFoundException("学习计划不存在");
        }

        if (dto.getAdjustments() == null || dto.getAdjustments().isBlank()) throw new IllegalArgumentException("手动调整内容不能为空");
        Map<String, Object> changes;
        try { changes = JSON.parseObject(dto.getAdjustments()); }
        catch (Exception e) { throw new IllegalArgumentException("手动调整须为有效的JSON对象"); }
        return planUpdates.revise(planId, studentId, plan.getPlanJson(), changes, true);
    }

    //重新生成计划
    @Override
    @Transactional
    public LearningPlan regeneratePlan(String studentId, GeneratePlanDTO dto) {
        var trace = AiGenerationMetricsService.begin(
                dto.getSchedule() == null ? generationMetrics : null, "plan.regenerate");
        try {
            log.info("重新生成计划，学生ID: {}, requestId={}", studentId, trace.requestId());
            dto.setStudentId(studentId);
            LearningPlan plan = trace.phase("generate_plan", () -> generatePlan(dto));
            trace.success();
            return plan;
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    //删除计划
    @Override
    public void deletePlan(Long planId, String studentId) {
        log.info("删除计划，计划ID: {}", planId);

        // 先查询学生ID（用于清除缓存）
        LearningPlan plan = learningPlanMapper.selectDetailByIdAndStudentId(planId, studentId);
        if (plan == null) throw new ResourceNotFoundException("学习计划不存在");

        // 软删除
        if (learningPlanMapper.deactivatePlanOwned(planId, studentId) == 0) {
            throw new ResourceNotFoundException("学习计划不存在");
        }

        // 清除缓存
        if (studentId != null) {
            learningPlanCacheService.evictLearningPlan(studentId);
        }

        log.info("计划已删除");
    }

    //获取今日学习计划
    @Override
    public LearningPlan getTodayPlan(String studentId) {
        log.info("获取今日学习计划,学生ID: {}", studentId);
        return learningPlanMapper.selectPlanByStudentId(studentId);
    }


    //解析ai返回的json文件
    private LearningPlan parsePlanFromAIResult(String studentId, Map<String, Object> planResult) {
        if (planResult == null) {
            log.error("AI 返回结果为空");
            throw new RuntimeException("AI 生成失败");
        }

        LearningPlan plan = new LearningPlan();
        plan.setStudentId(studentId);

        // 解析计划名称
        if(planResult.get("planName") != null) {
            plan.setPlanName(planResult.get("planName").toString());
        }else plan.setPlanName("我的学习计划");

        //解析长期计划
        if (planResult.get("longTermGoal") != null){
            plan.setLongTermGoal(planResult.get("longTermGoal").toString());
        }

        // 解析里程碑
        if (planResult.get("milestones") != null) {
            plan.setMilestones(JSON.toJSONString(planResult.get("milestones")));
        }

        // 完整计划 JSON
        plan.setPlanJson(JSON.toJSONString(planResult));

        // 默认值
        plan.setIsActive(true);
        plan.setProgress(0);
        plan.setStartDate(java.time.LocalDate.now());

        // 结束日期
        if (planResult.get("endDate") != null) {
            try {
                plan.setEndDate(java.time.LocalDate.parse(planResult.get("endDate").toString()));
            } catch (Exception e) {
                plan.setEndDate(java.time.LocalDate.now().plusMonths(3));
            }
        } else {
            plan.setEndDate(java.time.LocalDate.now().plusMonths(3));
        }

        log.info("AI 结果解析完成，计划名称: {}", plan.getPlanName());
        return plan;
    }

    //根据手动拖拽编排的 schedule 构建学习计划（不调用 AI）
    private LearningPlan parsePlanFromSchedule(String studentId, GeneratePlanDTO dto) {
        planValidator.validate(Map.of("schedule", dto.getSchedule()));
        LearningPlan plan = new LearningPlan();
        plan.setStudentId(studentId);
        plan.setPlanName("我的学习计划");
        plan.setIsActive(true);
        plan.setProgress(0);
        plan.setStartDate(java.time.LocalDate.now());
        plan.setEndDate(java.time.LocalDate.now().plusMonths(3));

        Map<String, Object> data = new HashMap<>();
        data.put("planName", plan.getPlanName());
        data.put("schedule", dto.getSchedule());
        plan.setPlanJson(JSON.toJSONString(data));

        log.info("手动编排计划保存完成，任务数: {}", dto.getSchedule().size());
        return plan;
    }

}
