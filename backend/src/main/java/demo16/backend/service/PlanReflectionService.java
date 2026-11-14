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

    /**
     * Agent 对话练习后的学情重估：汇总学习记录与知识点掌握度，
     * 调用 AI 重新评估六维分数与薄弱项并更新学情档案（缓存同步刷新）。
     *
     * @return true 表示重估完成并已保存；false 表示跳过或失败（调用方仅记日志，不影响对话）
     */
    boolean reestimateFromInteraction(String studentId);
    record ReflectionResult(boolean updated, String reasonCode, String message) {}
    default ReflectionResult reestimateDetailed(String studentId) {
        boolean updated = reestimateFromInteraction(studentId);
        return new ReflectionResult(updated, updated ? "UPDATED" : "REVIEW_REJECTED", updated ? "学情审核通过，画像已更新" : "审核未通过，已保留原画像");
    }

    /**
     * A completed learning task updates its matching ability dimension immediately and
     * writes a TASK history snapshot for the learning report.
     */
    boolean updateFromTaskResult(String studentId, String taskType, Integer score);
}
