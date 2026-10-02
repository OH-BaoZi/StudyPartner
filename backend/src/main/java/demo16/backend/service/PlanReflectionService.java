package demo16.backend.service;

/**
 * 学习计划反思闭环：计划全部任务完成后，基于学习表现自动重新诊断学情
 */
public interface PlanReflectionService {

    /**
     * 任务提交后调用：若该计划所有任务已完成，则汇总学习记录与知识点掌握度，
     * 调用 AI 重新评估六维分数并更新学情档案（历史留痕 source=REFLECTION）
     */
    void checkAndReflect(Long planId, String studentId);
}
