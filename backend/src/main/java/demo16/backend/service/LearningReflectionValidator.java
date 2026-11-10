package demo16.backend.service;

import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.StudentProfile;
import org.springframework.stereotype.Service;

import java.util.List;

/** Deterministic guardrail used after AI analysis and before profile/plan persistence. */
@Service
public class LearningReflectionValidator {
    public boolean validateProfile(StudentProfile previous, JSONObject candidate) {
        if (candidate == null || candidate.isEmpty()) return false;
        boolean hasScore = false;
        for (String key : List.of("vocabularyScore", "grammarScore", "readingScore",
                "listeningScore", "writingScore", "speakingScore")) {
            Object raw = candidate.get(key);
            if (raw != null && !(raw instanceof Integer || raw instanceof Long)) return false;
            if (raw instanceof Number n && (n.longValue() < 0 || n.longValue() > 100)) return false;
            Integer next = candidate.getInteger(key);
            hasScore |= next != null;
            if (next != null && (next < 0 || next > 100)) return false;
            Integer old = oldScore(previous, key);
            if (next != null && old != null && Math.abs(next - old) > 25) return false;
        }
        return hasScore && arraySize(candidate.get("weaknesses"), 8) && arraySize(candidate.get("strengths"), 8);
    }

    public boolean validatePlan(java.util.Map<String, Object> plan) {
        if (plan == null || plan.isEmpty()) return false;
        Object weekly = plan.get("weeklyPlans");
        return plan.get("planName") != null && weekly instanceof List && !((List<?>) weekly).isEmpty();
    }

    private boolean arraySize(Object value, int max) {
        return value == null || (value instanceof List && ((List<?>) value).size() <= max
                && ((List<?>) value).stream().allMatch(v -> v instanceof String && !((String) v).isBlank()));
    }

    private Integer oldScore(StudentProfile p, String key) {
        if (p == null) return null;
        return switch (key) {
            case "vocabularyScore" -> p.getVocabularyScore();
            case "grammarScore" -> p.getGrammarScore();
            case "readingScore" -> p.getReadingScore();
            case "listeningScore" -> p.getListeningScore();
            case "writingScore" -> p.getWritingScore();
            case "speakingScore" -> p.getSpeakingScore();
            default -> null;
        };
    }
}
