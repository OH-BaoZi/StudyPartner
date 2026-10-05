package demo16.backend.util;

/**
 * 掌握度计算公式（纯函数，无 Spring 依赖，方便单元测试）。
 *
 * <p>由旧的「累计正确率」公式升级为<b>难度加权 EMA</b>：
 * {@code new = old + (result − old) × α × w}，其中
 * result = 本次正确率（0-100），α = 0.4 基础步长，
 * w = 0.6 + 难度 × 0.1（难度 1-5 → 权重 0.7-1.1，难题权重高）。
 *
 * <p>该形式天然向 result 收敛、结果有界，再统一 clamp 到 [0,100]。
 * 首次记录（无旧值）时直接取 result，与旧公式行为一致。
 * 下游（薄弱点 Top8、KG 可视化、agent 注入）仍是 0-100 语义，零改动兼容。
 */
public final class MasteryFormula {

    /** 基础步长 α：每次更新向本次结果收敛的比例 */
    public static final double ALPHA = 0.4;

    /** 步长上限：单次更新最多拉动 60 分，防止一次批改把掌握度拉满/打穿 */
    public static final double MAX_STEP = 0.6;

    private MasteryFormula() {
    }

    /** 难度归一：null 或越界一律按中等难度 3 处理 */
    public static int difficultyOrDefault(Integer difficulty) {
        if (difficulty == null || difficulty < 1 || difficulty > 5) {
            return 3;
        }
        return difficulty;
    }

    /** 难度权重：1-5 → 0.7-1.1，难题答对加得多、答错掉得也多 */
    public static double weightForDifficulty(int difficulty) {
        return 0.6 + difficultyOrDefault(difficulty) * 0.1;
    }

    /** 实际步长：α × w，限制在 (0, 0.6]，保证更新方向正确且不过激 */
    public static double stepFor(int difficulty) {
        double step = ALPHA * weightForDifficulty(difficulty);
        if (step <= 0) {
            return 0.05;
        }
        return Math.min(step, MAX_STEP);
    }

    /**
     * 计算更新后的掌握度。
     *
     * @param oldMastery 旧掌握度（null 表示首次记录）
     * @param correct    本次做对数
     * @param total      本次总题数（&gt;0）
     * @param difficulty 题目难度 1-5，未知传 null
     * @return 新掌握度（0-100 整数）
     */
    public static int nextMastery(Integer oldMastery, int correct, int total, Integer difficulty) {
        int safeTotal = Math.max(0, total);
        if (safeTotal == 0) {
            return clampMastery(oldMastery);
        }
        int safeCorrect = Math.max(0, Math.min(correct, safeTotal));
        double result = safeCorrect * 100.0 / safeTotal;
        if (oldMastery == null) {
            // 首次记录：直接取本次结果，与旧公式行为一致
            return clamp((int) Math.round(result));
        }
        int old = clampMastery(oldMastery);
        int d = difficultyOrDefault(difficulty);
        double next = old + (result - old) * stepFor(d);
        return clamp((int) Math.round(next));
    }

    private static int clampMastery(Integer value) {
        return value == null ? 0 : clamp(value);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
