package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.dto.AdjustPlanDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.PlanService;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.service.LearningReflectionValidator;
import demo16.backend.service.cache.LearningPlanCacheService;
import demo16.backend.service.cache.ProfileCacheService;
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
    private ProfileCacheService profileCacheService;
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
    private demo16.backend.service.RecommendationEvidenceService recommendationEvidenceService;

    //生成学习计划
    @Override
    @Transactional
    public LearningPlan generatePlan(GeneratePlanDTO dto) {
        log.info("开始为学生{}生成学习计划,",dto.getStudentId());

        LearningPlan plan;
        //手动拖拽编排的 schedule：直接保存，不调用 AI（保证学习中心展示用户最新编排）
        if (dto.getSchedule() != null && !dto.getSchedule().isEmpty()) {
            plan = parsePlanFromSchedule(dto.getStudentId(), dto);
        } else {
            //从redis中获取学生画像
            StudentProfile profile = profileCacheService.getProfileWithCache(dto.getStudentId());
            if (profile == null) {
                log.info("学生画像不存在:{},",dto.getStudentId());
                throw new RuntimeException("学生画像不存在,请先进行学情诊断");
            }
            //调用ai生成计划
            Map<String, Object> planResult = aIService.createLearningPlans(profile,dto);
            if (!reflectionValidator.validatePlan(planResult)) {
                throw new IllegalStateException("AI 学习计划未通过结构化反思校验");
            }

            //解析json
            plan = parsePlanFromAIResult(dto.getStudentId(),planResult);
        }
        learningWorkflowStateService.initialize(plan);

        //停用旧计划，保证同一时间只有一份使用中的计划
        LearningPlan oldPlan = learningPlanMapper.selectPlanByStudentId(dto.getStudentId());
        recommendationEvidenceService.attach(plan, oldPlan, dto.getSchedule() != null && !dto.getSchedule().isEmpty());
        if (oldPlan != null) {
            learningPlanMapper.deactivatePlan(oldPlan.getId());
            log.info("已停用旧计划，计划ID: {}", oldPlan.getId());
        }

        //保存到数据库
        learningPlanMapper.insertPlan(plan);

        //清除redis
        learningPlanCacheService.evictLearningPlan(dto.getStudentId());

        return plan;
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
        if (progress < 0 || progress > 100) {
            throw new IllegalArgumentException("进度值必须在 0-100 之间");
        }
        if (learningPlanMapper.updatePlanProgressOwned(planId, studentId, progress) == 0) {
            throw new ResourceNotFoundException("学习计划不存在");
        }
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

        LearningPlan previous = JSON.parseObject(JSON.toJSONString(plan), LearningPlan.class);
        plan.setPlanJson(mergeAdjustments(plan.getPlanJson(), dto.getAdjustments()));
        recommendationEvidenceService.attach(plan, previous, true);
        if (learningPlanMapper.updatePlanJsonOwned(planId, studentId, plan.getPlanJson()) == 0) {
            throw new ResourceNotFoundException("学习计划不存在");
        }

        //清除缓存
        learningPlanCacheService.evictLearningPlan(plan.getStudentId());

        log.info("计划调整成功");
        return plan;
    }

    //重新生成计划
    @Override
    @Transactional
    public LearningPlan regeneratePlan(String studentId, GeneratePlanDTO dto) {
        log.info("重新生成计划，学生ID: {}", studentId);

        // 先完成候选校验，再由 generatePlan 的同一事务切换生效计划。
        dto.setStudentId(studentId);
        return generatePlan(dto);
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
        if (planResult.get("longTerGoal") != null){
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

    //将调整数据合并到原始计划数据中
    public String mergeAdjustments(String originalPlanJson,String adjustments){
        try {
            Map<String, Object> originalPlan = JSON.parseObject(originalPlanJson, Map.class);
            Map<String, Object> adjustmentMap = JSON.parseObject(adjustments, Map.class);

            originalPlan.putAll(adjustmentMap);

            return JSON.toJSONString(originalPlan);
        } catch (Exception e) {
            log.warn("合并调整失败，返回原始计划: {}", e.getMessage());
            return originalPlanJson;
        }
    }
}
