package demo16.backend.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 难度加权掌握度公式单测。
 *
 * <p>公式：new = old + (result − old) × α × w，α=0.4，w=0.6+难度×0.1。
 * 中等难度 3 → 步长 0.36。
 */
class MasteryFormulaTest {

    @Test
    @DisplayName("首次记录：直接取本次结果（与旧公式行为一致）")
    void firstRecordTakesResult() {
        assertEquals(100, MasteryFormula.nextMastery(null, 1, 1, 3));
        assertEquals(0, MasteryFormula.nextMastery(null, 0, 1, 3));
        assertEquals(50, MasteryFormula.nextMastery(null, 1, 2, 3));
    }

    @Test
    @DisplayName("中等难度：全对从 0 拉到 36（0 + 100×0.36）")
    void mediumDifficultyStepUp() {
        assertEquals(36, MasteryFormula.nextMastery(0, 1, 1, 3));
    }

    @Test
    @DisplayName("中等难度：全错从 100 掉到 64（100 − 100×0.36）")
    void mediumDifficultyStepDown() {
        assertEquals(64, MasteryFormula.nextMastery(100, 0, 1, 3));
    }

    @Test
    @DisplayName("难度越高步长越大：同样全对，难度5(0.44)比难度1(0.28)涨得多")
    void higherDifficultyMovesMore() {
        int easy = MasteryFormula.nextMastery(50, 1, 1, 1);   // 50 + 50×0.28 = 64
        int hard = MasteryFormula.nextMastery(50, 1, 1, 5);   // 50 + 50×0.44 = 72
        assertEquals(64, easy);
        assertEquals(72, hard);
        assertTrue(hard > easy);
    }

    @Test
    @DisplayName("难度未知按中等难度 3 处理：与显式传 3 结果一致")
    void nullDifficultyEqualsMedium() {
        assertEquals(MasteryFormula.nextMastery(40, 0, 1, 3),
                MasteryFormula.nextMastery(40, 0, 1, null));
        assertEquals(MasteryFormula.nextMastery(40, 1, 1, 3),
                MasteryFormula.nextMastery(40, 1, 1, null));
    }

    @Test
    @DisplayName("结果恒在 [0,100]：极端旧值 + 极端结果也不越界")
    void alwaysClamped() {
        int up = MasteryFormula.nextMastery(100, 1, 1, 5);
        int down = MasteryFormula.nextMastery(0, 0, 1, 5);
        assertTrue(up <= 100);
        assertTrue(down >= 0);
        assertEquals(100, MasteryFormula.nextMastery(120, 1, 1, 1));
        assertEquals(0, MasteryFormula.nextMastery(-20, 0, 1, 1));
    }

    @Test
    @DisplayName("批量作答按正确率作为 result：2 题对 1 题 = result 50")
    void batchUsesFraction() {
        // 50 + (50−50)×0.36 = 50 不动；换一个可观测的：old=0 → 0 + 50×0.36 = 18
        assertEquals(18, MasteryFormula.nextMastery(0, 1, 2, 3));
    }

    @Test
    @DisplayName("total=0：原值保持，不产生更新")
    void zeroTotalKeepsOld() {
        assertEquals(77, MasteryFormula.nextMastery(77, 1, 0, 3));
        assertEquals(77, MasteryFormula.nextMastery(77, 0, 0, null));
    }

    @Test
    @DisplayName("步长上限 0.6：难度再高也不会一次拉满")
    void stepCapped() {
        // 理论最大步长 0.4×1.1=0.44 < 0.6，此处验证常量与函数一致
        assertEquals(0.44, MasteryFormula.stepFor(5), 1e-9);
        assertEquals(0.28, MasteryFormula.stepFor(1), 1e-9);
        assertTrue(MasteryFormula.MAX_STEP >= MasteryFormula.stepFor(5));
    }

    @Test
    @DisplayName("难度归一：越界值按 3 处理")
    void difficultyNormalized() {
        assertEquals(3, MasteryFormula.difficultyOrDefault(null));
        assertEquals(3, MasteryFormula.difficultyOrDefault(0));
        assertEquals(3, MasteryFormula.difficultyOrDefault(9));
        assertEquals(1, MasteryFormula.difficultyOrDefault(1));
        assertEquals(5, MasteryFormula.difficultyOrDefault(5));
    }
}
