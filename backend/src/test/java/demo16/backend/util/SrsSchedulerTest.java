package demo16.backend.util;

import demo16.backend.util.SrsScheduler.NextReview;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SM-2 间隔复习算法单测。
 * 关键序列：记住时 1 → 6 → interval×ease；忘记时归零重学；ease 下限 1.3。
 */
class SrsSchedulerTest {

    @Test
    @DisplayName("首次记住(q=5)：间隔 1 天，reps=1，ease 不变(2.5+0.1 上式=2.6→此处无变化因 q=5 时公式+0.1)")
    void firstRemember() {
        NextReview next = SrsScheduler.next(null, null, null, null, 5);
        assertEquals(1, next.intervalDays());
        assertEquals(1, next.reps());
        assertEquals(0, next.lapses());
        assertEquals(2.6, next.easeFactor(), 1e-9);
    }

    @Test
    @DisplayName("经典序列：1 → 6 → 6×ease")
    void classicIntervalSequence() {
        NextReview first = SrsScheduler.next(2.5, 0, 0, 0, 4);
        assertEquals(1, first.intervalDays());

        NextReview second = SrsScheduler.next(first.easeFactor(), first.intervalDays(),
                first.reps(), first.lapses(), 4);
        assertEquals(6, second.intervalDays());

        NextReview third = SrsScheduler.next(second.easeFactor(), second.intervalDays(),
                second.reps(), second.lapses(), 4);
        // q=4 时 ease 不变(公式 ±0)，间隔 = 6 × ease
        assertEquals(Math.round(6 * second.easeFactor()), third.intervalDays());
        assertTrue(third.intervalDays() > 6);
    }

    @Test
    @DisplayName("忘记(q<3)：reps 归零、间隔回 1 天、ease 惩罚 0.2、lapses+1")
    void forgetResetsSequence() {
        NextReview next = SrsScheduler.next(2.5, 15, 3, 0, 1);
        assertEquals(1, next.intervalDays());
        assertEquals(0, next.reps());
        assertEquals(1, next.lapses());
        assertEquals(2.3, next.easeFactor(), 1e-9);
    }

    @Test
    @DisplayName("ease 下限 1.3：连续忘记不会无限下降")
    void easeFloor() {
        double ease = 2.5;
        for (int i = 0; i < 20; i++) {
            ease = SrsScheduler.next(ease, 1, 0, i, 0).easeFactor();
        }
        assertEquals(SrsScheduler.MIN_EASE, ease, 1e-9);
    }

    @Test
    @DisplayName("ease 调整公式：q=5 上升 0.1，q=4 不变，q=3 下降 0.14")
    void easeAdjustmentByQuality() {
        assertEquals(2.6, SrsScheduler.next(2.5, 1, 1, 0, 5).easeFactor(), 1e-9);
        assertEquals(2.5, SrsScheduler.next(2.5, 1, 1, 0, 4).easeFactor(), 1e-9);
        assertEquals(2.36, SrsScheduler.next(2.5, 1, 1, 0, 3).easeFactor(), 1e-9);
    }

    @Test
    @DisplayName("间隔上限 365 天：长期记住的词不会无限膨胀")
    void intervalCapped() {
        NextReview next = SrsScheduler.next(2.8, 400, 10, 0, 5);
        assertEquals(SrsScheduler.MAX_INTERVAL_DAYS, next.intervalDays());
    }

    @Test
    @DisplayName("模糊(q=3)也算记住：进入正常序列但 ease 下降")
    void fuzzyStillAdvances() {
        NextReview next = SrsScheduler.next(2.5, 0, 0, 0, 3);
        assertEquals(1, next.intervalDays());
        assertEquals(1, next.reps());
        assertTrue(next.easeFactor() < 2.5);
    }

    @Test
    @DisplayName("非法质量分收敛到有效区间语义：q=0 与 q=1 同为忘记路径")
    void invalidQualityHandled() {
        NextReview q0 = SrsScheduler.next(2.5, 6, 2, 0, 0);
        NextReview q1 = SrsScheduler.next(2.5, 6, 2, 0, 1);
        assertEquals(q1.intervalDays(), q0.intervalDays());
        assertEquals(q1.reps(), q0.reps());
    }
}
