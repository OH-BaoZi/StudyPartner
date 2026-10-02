package demo16.backend.common;

/**
 * 考试类型 / 学习阶段统一解析工具。
 * 避免各个出题模块硬编码 CET4/CET6，确保小学、初中等学情能进入 AI 出题 prompt。
 */
public final class ExamTypeUtil {

    private ExamTypeUtil() {
    }

    public static String resolveExamType(String examType, String fallback) {
        if (examType != null && !examType.isBlank()) {
            return examType.trim();
        }
        return fallback != null && !fallback.isBlank() ? fallback.trim() : "通用";
    }

    public static String displayName(String examType) {
        String value = examType != null ? examType.trim() : "";
        return switch (value.toUpperCase()) {
            case "PRIMARY" -> "小学英语（PRIMARY）";
            case "JUNIOR" -> "初中英语（JUNIOR）";
            case "SENIOR" -> "高中英语（SENIOR）";
            case "CET4" -> "英语四级（CET4）";
            case "CET6" -> "英语六级（CET6）";
            case "IELTS" -> "雅思（IELTS）";
            case "TOEFL" -> "托福（TOEFL）";
            default -> value.isBlank() ? "通用英语" : value;
        };
    }

    public static String materialCategory(String examType) {
        String value = examType != null ? examType.trim().toUpperCase() : "";
        return switch (value) {
            case "PRIMARY", "JUNIOR", "SENIOR" -> "K12";
            case "CET4", "CET6", "IELTS", "TOEFL" -> value;
            default -> value.isBlank() ? "CET4" : value;
        };
    }
}
