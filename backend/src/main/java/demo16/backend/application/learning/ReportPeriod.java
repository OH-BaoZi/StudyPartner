package demo16.backend.application.learning;

import java.time.LocalDate;
import java.util.Locale;

public enum ReportPeriod {
    DAY("今日学习报告", "今天", "明日学习建议"),
    WEEK("每周学习报告", "近 7 天", "下一周学习建议"),
    ALL("总体学习报告", "全部学习记录", "下一阶段学习建议");

    final String title;
    final String label;
    final String nextTitle;

    ReportPeriod(String title, String label, String nextTitle) {
        this.title = title;
        this.label = label;
        this.nextTitle = nextTitle;
    }

    LocalDate startDate(LocalDate today) {
        return switch (this) {
            case DAY -> today;
            case WEEK -> today.minusDays(6);
            case ALL -> null;
        };
    }

    public static ReportPeriod parse(String value) {
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("报告范围仅支持 DAY、WEEK 或 ALL");
        }
    }
}
