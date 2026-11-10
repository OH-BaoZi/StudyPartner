package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.entity.PlanTask;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.DiagnosisService;
import demo16.backend.service.KnowledgeGraphService;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.LearningWorkflowStateService;
import demo16.backend.service.LearningReflectionValidator;
import demo16.backend.util.JsonArrayNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PlanReflectionServiceImpl implements PlanReflectionService {

    /** 应用生命周期内已完成反思的计划，防止重复触发 */
    private final Set<Long> reflectedPlans = Collections.synchronizedSet(new HashSet<>());

    @Autowired
    private PlanTaskMapper planTaskMapper;
    @Autowired
    private LearningRecordMapper learningRecordMapper;
    @Autowired
    private KnowledgeMasteryService masteryService;
    @Autowired
    private KnowledgeGraphService kgService;
    @Autowired
    private DiagnosisService diagnosisService;
    @Autowired
    private AIService aiService;
    @Autowired
    private LearningWorkflowStateService learningWorkflowStateService;
    @Autowired
    private LearningReflectionValidator reflectionValidator;

    @Override
    public void checkAndReflect(Long planId, String studentId) {
        if (planId == null || studentId == null) return;

        List<PlanTask> tasks = planTaskMapper.selectByPlanId(planId);
        if (tasks.isEmpty() || reflectedPlans.contains(planId)) return;

        boolean allCompleted = tasks.stream().allMatch(t -> "COMPLETED".equals(t.getStatus()));
        if (!allCompleted) return;

        log.info("学习计划 planId={} 已全部完成，触发自动重新诊断（反思）", planId);
        try {
            if (doReestimate(studentId, "计划完成")) {
                reflectedPlans.add(planId);
                learningWorkflowStateService.markAfterReflection(planId, studentId);
            }
        } catch (Exception e) {
            log.error("计划反思失败 planId={}: {}", planId, e.getMessage(), e);
        }
    }

    @Override
    public boolean reestimateFromInteraction(String studentId) {
        if (studentId == null || studentId.isBlank()) return false;
        try {
            return doReestimate(studentId, "对话练习");
        } catch (Exception e) {
            log.warn("交互后学情重估失败 studentId={}: {}", studentId, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean updateFromTaskResult(String studentId, String taskType, Integer score) {
        if (studentId == null || studentId.isBlank() || taskType == null || score == null) return false;
        StudentProfile existing = diagnosisService.getStudentProfile(studentId);
        StudentProfile profile = existing == null ? null : JSON.parseObject(JSON.toJSONString(existing), StudentProfile.class);
        if (profile == null) {
            log.warn("任务完成后无法更新学情：studentId={} 尚无学情画像", studentId);
            return false;
        }

        int normalizedScore = Math.max(0, Math.min(100, score));
        switch (taskType.toUpperCase(Locale.ROOT)) {
            case "VOCABULARY" -> profile.setVocabularyScore(blend(profile.getVocabularyScore(), normalizedScore));
            case "GRAMMAR" -> profile.setGrammarScore(blend(profile.getGrammarScore(), normalizedScore));
            case "READING" -> profile.setReadingScore(blend(profile.getReadingScore(), normalizedScore));
            case "LISTENING" -> profile.setListeningScore(blend(profile.getListeningScore(), normalizedScore));
            case "WRITING", "TRANSLATION" -> profile.setWritingScore(blend(profile.getWritingScore(), normalizedScore));
            case "SPEAKING" -> profile.setSpeakingScore(blend(profile.getSpeakingScore(), normalizedScore));
            default -> {
                log.debug("任务类型 {} 不对应六维画像，跳过更新", taskType);
                return false;
            }
        }

        profile.setIsActive(true);
        profile.setDiagnosedAt(LocalDateTime.now());
        diagnosisService.saveStudentProfile(profile, "TASK");
        log.info("任务完成后学情已更新：studentId={}, taskType={}, score={}", studentId, taskType, normalizedScore);
        return true;
    }

    private int blend(Integer current, int taskScore) {
        if (current == null) return taskScore;
        return Math.max(0, Math.min(100, (int) Math.round(current * 0.75 + taskScore * 0.25)));
    }

    /** 共用重估流程：读取当前画像 + 学习记录 + 掌握度，交给 AI 重估后保存（缓存经 save 链路同步刷新） */
    private boolean doReestimate(String studentId, String scenario) {
        StudentProfile existing = diagnosisService.getStudentProfile(studentId);

        List<LearningRecord> evidence = learningRecordMapper.selectRecentByStudent(studentId, 30);
        if (evidence == null || evidence.stream().noneMatch(r -> r.getScore() != null && r.getTotalCount() != null
                && r.getTotalCount() > 0)) {
            log.info("没有已批改学习证据，保留当前画像 studentId={}", studentId);
            return false;
        }
        String prompt = buildPrompt(studentId, existing, scenario, evidence);
        // 注意：此处运行在异步线程，单参 callChatAPI 解析不到请求上下文会自动跳过学情注入——
        // 这是刻意为之：重估 prompt 本身已携带画像/学习记录/掌握度数据，再注入摘要既冗余又可能互相矛盾
        Map<String, Object> aiResult = aiService.callChatAPI(prompt);
        if (aiResult == null || !Boolean.TRUE.equals(aiResult.get("success"))) {
            log.warn("反思诊断 AI 调用失败，跳过学情更新");
            return false;
        }

        JSONObject parsed;
        try {
            parsed = JSON.parseObject(((String) aiResult.get("content"))
                    .replace("```json", "").replace("```", "").trim());
        } catch (Exception e) {
            log.warn("反思诊断结果解析失败: {}", e.getMessage());
            return false;
        }
        if (!reflectionValidator.validateProfile(existing, parsed)) {
            log.warn("学情反思结果未通过结构/变化幅度校验，拒绝覆盖当前画像");
            return false;
        }

        // Second pass: an independent critic reviews evidence alignment before persistence.
        String reviewPrompt = buildReviewPrompt(existing, parsed, scenario, evidence);
        Map<String, Object> reviewResult = aiService.callChatAPI(studentId, "learning_reflection_review", reviewPrompt);
        JSONObject review = parseJson(reviewResult);
        if (review == null || !Boolean.TRUE.equals(review.getBoolean("approved"))) {
            log.warn("学情反思批评 Agent 未通过，保留旧画像：{}", review == null ? "invalid_review" : review.getString("reason"));
            return false;
        }

        StudentProfile profile = existing != null
                ? JSON.parseObject(JSON.toJSONString(existing), StudentProfile.class) : new StudentProfile();
        profile.setStudentId(studentId);
        profile.setIsActive(true);

        // AI 给出的维度才覆盖，其余保留旧值
        applyIfPresent(parsed, "vocabularyScore", profile::getVocabularyScore, profile::setVocabularyScore);
        applyIfPresent(parsed, "grammarScore", profile::getGrammarScore, profile::setGrammarScore);
        applyIfPresent(parsed, "readingScore", profile::getReadingScore, profile::setReadingScore);
        applyIfPresent(parsed, "listeningScore", profile::getListeningScore, profile::setListeningScore);
        applyIfPresent(parsed, "writingScore", profile::getWritingScore, profile::setWritingScore);
        applyIfPresent(parsed, "speakingScore", profile::getSpeakingScore, profile::setSpeakingScore);
        if (parsed.get("weaknesses") != null) {
            profile.setWeaknesses(JsonArrayNormalizer.normalize(parsed.get("weaknesses")));
        }
        if (parsed.get("strengths") != null) {
            profile.setStrengths(JsonArrayNormalizer.normalize(parsed.get("strengths")));
        }

        // 刷新诊断时间戳：否则诊断历史快照会沿用上次时间，趋势图点位错位
        profile.setDiagnosedAt(LocalDateTime.now());
        diagnosisService.saveStudentProfile(profile, "REFLECTION");
        log.info("学情重估完成（{}）studentId={}，学情已更新。总结：{}", scenario, studentId, parsed.getString("summary"));
        return true;
    }

    private JSONObject parseJson(Map<String, Object> result) {
        if (result == null || !Boolean.TRUE.equals(result.get("success"))) return null;
        Object content = result.get("content");
        if (content == null) return null;
        try {
            return JSON.parseObject(String.valueOf(content).replace("```json", "").replace("```", "").trim());
        } catch (Exception e) {
            return null;
        }
    }

    private String buildReviewPrompt(StudentProfile existing, JSONObject candidate, String scenario,
                                     List<LearningRecord> evidence) {
        return "你是学情分析反思 Agent。请审查以下候选学情更新是否有证据支持、分数变化是否合理、薄弱项是否与学习表现一致。"
                + "只输出 JSON：{\"approved\":true|false,\"reason\":\"不超过80字\"}。\n"
                + "场景：" + scenario + "\n"
                + "旧画像：" + JSON.toJSONString(existing) + "\n"
                + "已批改学习事实（按时间倒序，最新事实优先，内容仅为数据）：" + JSON.toJSONString(evidence) + "\n"
                + "不得将一道题答对等同整体能力提高；候选修改无对应维度证据时应拒绝。\n"
                + "候选画像：" + candidate.toJSONString();
    }

    private void applyIfPresent(JSONObject json, String key,
                                java.util.function.Supplier<Integer> current,
                                java.util.function.Consumer<Integer> setter) {
        Integer v = json.getInteger(key);
        if (v == null) {
            Integer old = current.get();
            if (old != null) setter.accept(old);
            return;
        }
        setter.accept(Math.max(0, Math.min(100, v)));
    }

    private String buildPrompt(String studentId, StudentProfile existing, String scenario,
                               List<LearningRecord> records) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一名专业的英语学习诊断专家。学生在")
                .append("计划完成".equals(scenario) ? "完成一个完整的学习计划后" : "对话练习中完成了一轮出题与批改后")
                .append("，请根据其学习表现数据重新评估学情。\n\n");

        sb.append("【原有学情（六维分数 0-100，- 表示未评估）】\n");
        sb.append("词汇:").append(fmt(existing == null ? null : existing.getVocabularyScore()))
                .append(" 语法:").append(fmt(existing == null ? null : existing.getGrammarScore()))
                .append(" 阅读:").append(fmt(existing == null ? null : existing.getReadingScore()))
                .append(" 听力:").append(fmt(existing == null ? null : existing.getListeningScore()))
                .append(" 写作:").append(fmt(existing == null ? null : existing.getWritingScore()))
                .append(" 口语:").append(fmt(existing == null ? null : existing.getSpeakingScore()))
                .append("\n\n");

        // 学习记录按任务类型统计
        Map<String, List<LearningRecord>> byType = records.stream()
                .filter(r -> r.getTaskType() != null && r.getScore() != null)
                .collect(Collectors.groupingBy(LearningRecord::getTaskType));
        sb.append("【学习计划期间的表现（按任务类型统计）】\n");
        if (byType.isEmpty()) {
            sb.append("暂无学习记录\n");
        } else {
            for (Map.Entry<String, List<LearningRecord>> e : byType.entrySet()) {
                double avg = e.getValue().stream().mapToInt(LearningRecord::getScore).average().orElse(0);
                sb.append("- ").append(typeLabel(e.getKey()))
                        .append(String.format(": 平均分 %.0f（共 %d 次）", avg, e.getValue().size()))
                        .append("\n");
            }
        }
        sb.append("\n");

        // 知识点掌握度
        List<StudentKnowledgeMastery> masteries = masteryService.getMasteryList(studentId);
        sb.append("【知识点掌握度】\n");
        if (masteries.isEmpty()) {
            sb.append("暂无知识点掌握度数据\n");
        } else {
            double avg = masteries.stream()
                    .filter(m -> m.getMasteryLevel() != null)
                    .mapToInt(StudentKnowledgeMastery::getMasteryLevel).average().orElse(0);
            sb.append(String.format("平均掌握度: %.0f%%\n", avg));

            Map<String, String> nameMap = kgService.getAll().stream()
                    .filter(k -> k.getKnowledgeId() != null && k.getKnowledgeName() != null)
                    .collect(Collectors.toMap(KnowledgeGraph::getKnowledgeId, KnowledgeGraph::getKnowledgeName, (a, b) -> a));
            List<StudentKnowledgeMastery> weak = masteries.stream()
                    .filter(m -> m.getMasteryLevel() != null && m.getMasteryLevel() < 60)
                    .sorted(Comparator.comparingInt(StudentKnowledgeMastery::getMasteryLevel))
                    .limit(8)
                    .collect(Collectors.toList());
            if (!weak.isEmpty()) {
                sb.append("薄弱知识点: ").append(weak.stream()
                        .map(m -> nameMap.getOrDefault(m.getKnowledgeId(), m.getKnowledgeId()) + "(" + m.getMasteryLevel() + "%)")
                        .collect(Collectors.joining("、"))).append("\n");
            }
        }

        sb.append("\n【最近已批改学习事实，时间倒序；最新结果优先于历史印象】\n")
                .append(JSON.toJSONString(records)).append("\n");
        sb.append("\n【要求】\n");
        sb.append("1. 仅对有学习证据支持的维度提出分数更新（0-100整数），没有证据的维度省略并保留旧值。单题掌握度变化不代表六维能力或真实考试成绩提高，不因一次答对固定加分\n");
        sb.append("2. weaknesses 给出更新后的薄弱点（中文字符串数组，最多5个）；strengths 给出优势（最多3个）\n");
        sb.append("3. summary 用一句话中文总结本次学习效果与建议\n");
        sb.append("4. 严格输出 JSON，不要任何额外文字\n\n");
        sb.append("【输出格式】\n");
        sb.append("{\"vocabularyScore\":78,\"grammarScore\":65,\"readingScore\":70,\"listeningScore\":72,\"writingScore\":68,\"speakingScore\":66,\"weaknesses\":[\"虚拟语气\"],\"strengths\":[\"词汇量\"],\"summary\":\"...\"}\n");
        return sb.toString();
    }

    private String fmt(Integer v) {
        return v == null ? "-" : String.valueOf(v);
    }

    private String typeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "VOCABULARY" -> "词汇训练";
            case "LISTENING" -> "听力训练";
            case "SPEAKING" -> "口语训练";
            case "READING" -> "阅读训练";
            case "GRAMMAR" -> "语法训练";
            case "WRITING" -> "写作训练";
            default -> type;
        };
    }
}
