package demo16.backend.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import demo16.backend.application.student.StudentProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.OffsetDateTime;
import java.util.*;

/** 从持久化事实生成可追溯快照，不增加模型请求，不把数值变化解释为成绩提高。 */
@Service
@RequiredArgsConstructor
public class RecommendationEvidenceService {
    private final StudentProfileService profiles;
    private final LearningRecordMapper records;
    private final StudentKnowledgeMasteryMapper masteries;
    private final KnowledgeGraphMapper knowledge;

    public void attach(LearningPlan plan, LearningPlan previous, boolean manual) {
        JSONObject data = JSON.parseObject(plan.getPlanJson());
        StudentProfile profile = profiles.getLatestByStudentId(plan.getStudentId());
        List<Map<String, Object>> facts = new ArrayList<>();
        if (profile != null) {
            String[] types = {"VOCABULARY", "GRAMMAR", "READING", "LISTENING", "WRITING", "SPEAKING"};
            String[] names = {"词汇", "语法", "阅读", "听力", "写作", "口语"};
            Integer[] scores = {profile.getVocabularyScore(), profile.getGrammarScore(), profile.getReadingScore(),
                    profile.getListeningScore(), profile.getWritingScore(), profile.getSpeakingScore()};
            for (int i = 0; i < types.length; i++) if (scores[i] != null) {
                Map<String, Object> fact = fact("PROFILE", types[i], names[i] + "能力画像 " + scores[i] + "/100");
                fact.put("profileId", profile.getId()); fact.put("recordedAt", profile.getUpdatedAt());
                fact.put("value", scores[i]); facts.add(fact);
            }
        }
        Map<String, KnowledgeGraph> nodes = new HashMap<>();
        for (KnowledgeGraph node : knowledge.selectAll()) nodes.put(node.getKnowledgeId(), node);
        for (StudentKnowledgeMastery mastery : masteries.selectByStudent(plan.getStudentId())) {
            KnowledgeGraph node = nodes.get(mastery.getKnowledgeId());
            String name = node == null ? mastery.getKnowledgeId() : node.getKnowledgeName();
            Map<String, Object> fact = fact("MASTERY", node == null ? "UNKNOWN" : node.getKnowledgeType(),
                    name + " 掌握度 " + mastery.getMasteryLevel() + "%，累计练习 " + mastery.getAttemptCount() + " 次");
            fact.put("knowledgeId", mastery.getKnowledgeId()); fact.put("recordedAt", mastery.getLastPracticedAt());
            fact.put("value", mastery.getMasteryLevel()); facts.add(fact);
        }
        for (LearningRecord record : records.selectRecentByStudent(plan.getStudentId(), 5)) {
            Map<String, Object> fact = fact("PRACTICE", record.getTaskType(), "学习记录 #" + record.getId()
                    + (record.getCorrectCount() == null || record.getTotalCount() == null ? "：未记录题数" : "：" + record.getCorrectCount() + "/" + record.getTotalCount() + " 题正确"));
            fact.put("recordId", record.getId()); fact.put("recordedAt", record.getCreatedAt());
            facts.add(fact);
        }
        List<Map<String, Object>> tasks = tasks(data);
        for (Map<String, Object> task : tasks) {
            String type = Objects.toString(task.get("type"), Objects.toString(task.get("category"), ""));
            String canonical = canonical(type);
            List<Map<String, Object>> matched = facts.stream().filter(f -> canonical.equals(canonical(Objects.toString(f.get("category"), "")))).toList();
            task.put("recommendationEvidence", Map.of("status", manual ? "MANUAL" : matched.isEmpty() ? "MISSING" : "AVAILABLE",
                    "summary", manual ? "由你编排的任务" : matched.isEmpty() ? "暂无与本任务直接匹配的学情记录，可通过诊断和练习补充" : "本任务对应的真实学情（生成时快照）",
                    "facts", matched));
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("capturedAt", OffsetDateTime.now().toString());
        snapshot.put("status", profile == null ? "MISSING_PROFILE" : "AVAILABLE");
        snapshot.put("summary", profile == null ? "尚无能力画像，请完成诊断；已有练习单独列示" : "参考生成时的能力画像、知识点掌握度和最近5条学习记录");
        snapshot.put("facts", facts);
        snapshot.put("source", manual ? "MANUAL" : "AI");
        snapshot.put("previousPlanId", previous == null ? null : previous.getId());
        List<Map<String, Object>> old = previous == null ? List.of() : tasks(JSON.parseObject(previous.getPlanJson()));
        Set<String> oldNames = new HashSet<>(); old.forEach(t -> oldNames.add(taskName(t)));
        List<String> retained = tasks.stream().map(this::taskName).filter(oldNames::contains).toList();
        snapshot.put("retainedTasks", retained);
        snapshot.put("addedTasks", tasks.stream().map(this::taskName).filter(n -> !oldNames.contains(n)).toList());
        Set<String> currentNames = new HashSet<>(); tasks.forEach(t -> currentNames.add(taskName(t)));
        snapshot.put("removedTasks", old.stream().map(this::taskName).filter(n -> !currentNames.contains(n)).toList());
        snapshot.put("changeReason", manual ? "你确认保存了新的编排；调整由用户决定" : "你确认生成并保存了新计划；以下为生成时可核对的学情，不能推断模型内部决策");
        data.put("recommendationEvidence", snapshot);
        plan.setPlanJson(data.toJSONString());
    }

    private Map<String, Object> fact(String type, String category, String description) {
        Map<String, Object> fact = new LinkedHashMap<>();
        fact.put("type", type); fact.put("category", category); fact.put("description", description); return fact;
    }
    private String canonical(String type) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "vocab", "vocabulary", "词汇" -> "VOCABULARY";
            case "grammar", "语法" -> "GRAMMAR";
            case "read", "reading", "阅读" -> "READING";
            case "listen", "listening", "听力" -> "LISTENING";
            case "write", "writing", "translation", "写作", "翻译" -> "WRITING";
            case "speak", "speaking", "口语" -> "SPEAKING";
            default -> type.toUpperCase(Locale.ROOT);
        };
    }
    private String taskName(Map<String, Object> task) {
        return Objects.toString(task.get("detail"), Objects.toString(task.get("name"), Objects.toString(task.get("taskTitle"), "学习任务")));
    }
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> tasks(Map<String, Object> data) {
        List<Map<String, Object>> tasks = new ArrayList<>();
        for (String key : List.of("schedule", "tasks")) if (data.get(key) instanceof List<?> list)
            for (Object task : list) if (task instanceof Map<?, ?> map) tasks.add((Map<String, Object>) map);
        if (data.get("weeklyPlans") instanceof List<?> weeks)
            for (Object week : weeks) if (week instanceof Map<?, ?> map) tasks.addAll(tasks((Map<String, Object>) map));
        return tasks;
    }
}
