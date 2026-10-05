package demo16.backend.util;

/**
 * SM-2 间隔复习算法（SuperMemo-2，纯函数，无 Spring 依赖）。
 *
 * <p>质量分 q：0-5（项目内映射：认识=5 / 模糊=3 / 不认识=1）。
 * 规则：
 * <ul>
 *   <li>q &lt; 3（未记住）：reps 归零，间隔重置为 1 天，ease 下降 0.2（下限 1.3）——重新学</li>
 *   <li>q ≥ 3（记住）：ease 按 SM-2 公式调整，间隔序列 1 → 6 → interval × ease</li>
 *   <li>ease 下限 1.3；间隔上限 365 天</li>
 * </ul>
 * 选 SM-2 而非 FSRS：参数少、可向评委逐条讲解，对当前题量足够。
 */
public final class SrsScheduler {

    /** ease 下限 */
    public static final double MIN_EASE = 1.3;
    /** 间隔上限（天） */
    public static final int MAX_INTERVAL_DAYS = 365;

    /** 质量分常量：与前端训练结果的三态映射对应 */
    public static final int QUALITY_UNKNOWN = 1;
    public static final int QUALITY_FUZZY = 3;
    public static final int QUALITY_KNOWN = 5;

    private SrsScheduler() {
    }

    /**
     * 一次复习后的调度状态。
     *
     * @param easeFactor  新的难度系数
     * @param intervalDays 下次间隔（天）
     * @param reps        连续记住次数（q&lt;3 归零）
     * @param lapses      累计遗忘次数
     */
    public record NextReview(double easeFactor, int intervalDays, int reps, int lapses) {
    }

    /**
     * 计算 SM-2 下一次调度。
     *
     * @param easeFactor   当前难度系数（null 视为 2.5）
     * @param intervalDays 当前间隔天数（null/负 视为 0）
     * @param reps         当前连续记住次数
     * @param lapses       当前累计遗忘次数
     * @param quality      本次质量分 0-5
     */
    public static NextReview next(Double easeFactor, Integer intervalDays, Integer reps,
                                  Integer lapses, int quality) {
        double ease = easeFactor == null ? 2.5 : Math.max(MIN_EASE, easeFactor);
        int interval = intervalDays == null || intervalDays < 0 ? 0 : intervalDays;
        int currentReps = reps == null || reps < 0 ? 0 : reps;
        int currentLapses = lapses == null || lapses < 0 ? 0 : lapses;

        if (quality < 3) {
            // 未记住：重置序列，ease 惩罚
            double newEase = Math.max(MIN_EASE, ease - 0.2);
            return new NextReview(newEase, 1, 0, currentLapses + 1);
        }

        // SM-2 ease 调整公式：EF' = EF + (0.1 − (5−q) × (0.08 + (5−q) × 0.02))
        double newEase = ease + (0.1 - (5 - quality) * (0.08 + (5 - quality) * 0.02));
        newEase = Math.max(MIN_EASE, newEase);

        int newReps = currentReps + 1;
        int newInterval;
        if (newReps == 1) {
            newInterval = 1;
        } else if (newReps == 2) {
            newInterval = 6;
        } else {
            newInterval = (int) Math.round(interval * newEase);
        }
        newInterval = Math.max(1, Math.min(MAX_INTERVAL_DAYS, newInterval));
        return new NextReview(newEase, newInterval, newReps, currentLapses);
    }
}
