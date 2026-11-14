package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.dto.GeneratePlanDTO;
import demo16.backend.entity.ProfileUpdate;
import demo16.backend.dto.DiagnosisFlowDTO;
import demo16.backend.entity.DiagnosisSession;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.StudentProfile;
import demo16.backend.common.DiagnosisState;
import demo16.backend.mapper.DiagnosisSessionMapper;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.service.AI.AiService4Diagnosis;
import demo16.backend.service.DiagnosisFlowService;
import demo16.backend.service.DiagnosisService;
import demo16.backend.service.PlanService;
import demo16.backend.util.JsonArrayNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
public class DiagnosisFlowServiceImpl implements DiagnosisFlowService {

    @Autowired
    private DiagnosisSessionMapper sessionMapper;

    @Autowired
    private AiService4Diagnosis aiService4Diagnosis;

    @Autowired
    private DiagnosisService diagnosisService;

    @Autowired
    private PlanService planService;

    @Autowired
    private StudentProfileMapper studentProfileMapper;

    @Override
    public ChatResponseDTO processDiagnosisStep(ChatRequestDTO dto) {
        String sessionId = dto.getSessionId() != null && !dto.getSessionId().isEmpty()
                ? dto.getSessionId() : UUID.randomUUID().toString();

        // 1. 加载/创建会话
        DiagnosisSession session = loadOrCreateSession(dto.getStudentId(), sessionId);

        // 2. 当前状态
        DiagnosisState currentState = DiagnosisState.valueOf(session.getCurrentState());
        Map<String, Object> collected = parseCollectedData(session.getCollectedData());

        // 3. 用户输入提取
        boolean hasInput = dto.getContent() != null && !dto.getContent().trim().isEmpty();
        if (hasInput) {
            // CONFIRM 状态特殊处理
            if (currentState == DiagnosisState.CONFIRM) {
                String input = dto.getContent().trim();
                if (input.equals("确认") || input.equalsIgnoreCase("OK")
                        || input.equals("yes") || input.equals("是")) {
                    // 推到 COMPLETED
                    session.setCurrentState(DiagnosisState.COMPLETED.name());
                    session.setIsCompleted(true);
                    saveSession(session);

                    // 闭环：保存画像 + 生成计划
                    StudentProfile profile = completeDiagnosis(dto.getStudentId(), sessionId);
                    collected.put("profileId", profile.getId());

                    LearningPlan plan = null;
                    try {
                        plan = autoGeneratePlan(profile, collected);
                        collected.put("planId", plan.getId());
                        collected.put("planName", plan.getPlanName());
                    } catch (Exception e) {
                        log.error("自动生成计划失败", e);
                    }

                    String reply = String.format(
                        "🎉 诊断完成！您的学情画像已保存。\n" +
                        "%s\n\n" +
                        "接下来我会根据您的学情自动生成学习计划...",
                        plan != null ? "✅ 学习计划《" + plan.getPlanName() + "》已生成！" : "⚠️ 计划生成遇到问题，请稍后重试。"
                    );

                    DiagnosisFlowDTO flow = new DiagnosisFlowDTO(
                        DiagnosisState.COMPLETED.name(), 100, collected,
                        reply, true, profile.getId(),
                        plan != null ? plan.getId() : null,
                        plan != null ? plan.getPlanName() : null
                    );
                    return buildResponse(sessionId, reply, flow);
                } else {
                    // 用户想修改，回到第一阶段
                    session.setCurrentState(DiagnosisState.ASK_EXAM_TYPE.name());
                    saveSession(session);
                    String reply = "好的，那我们重新梳理一下。\n" +
                            aiService4Diagnosis.buildDiagnosisQuestion(DiagnosisState.ASK_EXAM_TYPE, new HashMap<>());
                    DiagnosisFlowDTO flow = new DiagnosisFlowDTO(
                            DiagnosisState.ASK_EXAM_TYPE.name(), 10, collected, reply, false, null, null, null);
                    return buildResponse(sessionId, reply, flow);
                }
            }

            // 正常状态：调 AI 提取字段
            Map<String, Object> aiResult = aiService4Diagnosis.extractDiagnosisFields(currentState, dto.getContent());
            if (Boolean.TRUE.equals(aiResult.get("success"))) {
                Object extractedObj = aiResult.get("extracted");
                if (extractedObj instanceof Map) {
                    mergeFields(collected, (Map<String, Object>) extractedObj);
                }
            } else {
                // 提取失败，提示用户重新回答
                String reply = (String) aiResult.getOrDefault("userReply",
                        "我没理解您的意思，能换个说法再回答一次吗？");
                DiagnosisFlowDTO flow = new DiagnosisFlowDTO(
                        currentState.name(), calcProgress(currentState), collected, reply, false, null, null, null);
                return buildResponse(sessionId, reply, flow);
            }
        }

        // 4. 推进状态：仅在用户有有效回答时推进；首次进入（无输入）保持当前状态，让 AI 先发问
        DiagnosisState nextState = hasInput ? advanceState(currentState, collected) : currentState;

        // 5. 生成回复
        String reply = aiService4Diagnosis.buildDiagnosisQuestion(nextState, collected);

        // 6. 更新会话
        session.setCurrentState(nextState.name());
        session.setCollectedData(JSON.toJSONString(collected));
        saveSession(session);

        // 7. 返回
        DiagnosisFlowDTO flow = new DiagnosisFlowDTO(
            nextState.name(), calcProgress(nextState), collected, reply, false, null, null, null);
        return buildResponse(sessionId, reply, flow);
    }

    @Override
    @Transactional
    public StudentProfile completeDiagnosis(String studentId, String sessionId) {
        DiagnosisSession session = sessionMapper.selectBySessionId(sessionId);
        if (session == null || !Objects.equals(studentId, session.getStudentId())) {
            throw new IllegalArgumentException("诊断会话不存在或无权访问");
        }

        Map<String, Object> collected = parseCollectedData(session.getCollectedData());
        StudentProfile existing = diagnosisService.getStudentProfile(studentId);

        // 构建 StudentProfile
        StudentProfile profile = new StudentProfile();
        profile.setStudentId(studentId);
        profile.setExamType((String) collected.get("examType"));
        profile.setTargetScore(toInt(collected.get("targetScore")));
        profile.setDeadline(toLocalDate(collected.get("deadline")));
        profile.setVocabularyCount(toInt(collected.get("vocabularyCount")));
        // 再次对话诊断只覆盖本次提供的能力分数；首次缺失项沿用 0 分起点。
        profile.setVocabularyScore(abilityScore(collected.get("vocabularyScore"),
                existing == null ? Integer.valueOf(0) : existing.getVocabularyScore()));
        profile.setGrammarScore(abilityScore(collected.get("grammarScore"),
                existing == null ? Integer.valueOf(0) : existing.getGrammarScore()));
        profile.setReadingScore(abilityScore(collected.get("readingScore"),
                existing == null ? Integer.valueOf(0) : existing.getReadingScore()));
        profile.setListeningScore(abilityScore(collected.get("listeningScore"),
                existing == null ? Integer.valueOf(0) : existing.getListeningScore()));
        profile.setWritingScore(abilityScore(collected.get("writingScore"),
                existing == null ? Integer.valueOf(0) : existing.getWritingScore()));
        profile.setSpeakingScore(abilityScore(collected.get("speakingScore"),
                existing == null ? Integer.valueOf(0) : existing.getSpeakingScore()));
        profile.setDailyMinutes(toInt(collected.getOrDefault("dailyMinutes", 30)));
        profile.setWeeklyDays(toInt(collected.getOrDefault("weeklyDays", 5)));
        Object weaknesses = collected.get("weaknesses");
        Object strengths = collected.get("strengths");
        profile.setWeaknesses(JsonArrayNormalizer.normalize(weaknesses));
        profile.setStrengths(JsonArrayNormalizer.normalize(strengths));
        profile.setProfileJson(JSON.toJSONString(collected));
        profile.setIsActive(true);
        profile.setDiagnosedAt(LocalDateTime.now());

        // 保存（通过 diagnosisService 以保证缓存清理）
        diagnosisService.saveStudentProfile(profile);
        return profile;
    }

    // ===================== 私有方法 =====================

    private DiagnosisSession loadOrCreateSession(String studentId, String sessionId) {
        DiagnosisSession session = sessionMapper.selectBySessionId(sessionId);
        if (session != null) {
            if (!Objects.equals(studentId, session.getStudentId())) {
                throw new IllegalArgumentException("诊断会话不存在或无权访问");
            }
            return session;
        }

        session = new DiagnosisSession();
        session.setStudentId(studentId);
        session.setSessionId(sessionId);
        session.setCurrentState(DiagnosisState.ASK_EXAM_TYPE.name());
        session.setCollectedData("{}");
        session.setIsCompleted(false);
        sessionMapper.insert(session);
        return session;
    }

    private void saveSession(DiagnosisSession session) {
        if (session.getId() == null) {
            sessionMapper.insert(session);
        } else {
            sessionMapper.update(session);
        }
    }

    private Map<String, Object> parseCollectedData(String json) {
        if (json == null || json.isEmpty()) return new HashMap<>();
        try {
            return JSON.parseObject(json, Map.class);
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private void mergeFields(Map<String, Object> target, Map<String, Object> source) {
        if (source == null) return;
        for (Map.Entry<String, Object> e : source.entrySet()) {
            // 只覆盖非 null 值
            if (e.getValue() != null) {
                target.put(e.getKey(), e.getValue());
            }
        }
    }

    private DiagnosisState advanceState(DiagnosisState current, Map<String, Object> collected) {
        if (current == DiagnosisState.INIT) return DiagnosisState.ASK_EXAM_TYPE;
        if (current == DiagnosisState.ASK_EXAM_TYPE) return DiagnosisState.ASK_TARGET_SCORE;
        if (current == DiagnosisState.ASK_TARGET_SCORE) return DiagnosisState.ASK_DEADLINE;
        if (current == DiagnosisState.ASK_DEADLINE) return DiagnosisState.ASK_CURRENT_LEVEL;
        if (current == DiagnosisState.ASK_CURRENT_LEVEL) return DiagnosisState.ASK_WEAKNESSES;
        if (current == DiagnosisState.ASK_WEAKNESSES) return DiagnosisState.ASK_DAILY_TIME;
        if (current == DiagnosisState.ASK_DAILY_TIME) return DiagnosisState.CONFIRM;
        if (current == DiagnosisState.CONFIRM) return DiagnosisState.CONFIRM;
        return DiagnosisState.COMPLETED;
    }

    private int calcProgress(DiagnosisState state) {
        switch (state) {
            case INIT: return 0;
            case ASK_EXAM_TYPE: return 10;
            case ASK_TARGET_SCORE: return 25;
            case ASK_DEADLINE: return 40;
            case ASK_CURRENT_LEVEL: return 55;
            case ASK_WEAKNESSES: return 70;
            case ASK_DAILY_TIME: return 85;
            case CONFIRM: return 95;
            case COMPLETED: return 100;
            default: return 0;
        }
    }

    private boolean isAllRequiredFilled(Map<String, Object> collected) {
        return collected.get("examType") != null && collected.get("targetScore") != null;
    }

    private LearningPlan autoGeneratePlan(StudentProfile profile, Map<String, Object> collected) {
        GeneratePlanDTO dto = new GeneratePlanDTO();
        dto.setStudentId(profile.getStudentId());
        dto.setTargetExam(profile.getExamType());
        dto.setTargetScore(profile.getTargetScore());
        if (profile.getDeadline() != null) {
            dto.setDeadline(profile.getDeadline().toString());
        }
        return planService.generatePlan(dto);
    }

    private ChatResponseDTO buildResponse(String sessionId, String content, DiagnosisFlowDTO flow) {
        ChatResponseDTO resp = new ChatResponseDTO();
        resp.setSessionId(sessionId);
        resp.setContent(content);
        resp.setDiagnosisFlow(flow);
        return resp;
    }

    private Integer abilityScore(Object value, Integer previous) {
        Integer score = toInt(value);
        return score == null ? previous : score;
    }

    private Integer toInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(o.toString()); } catch (Exception e) { return null; }
    }

    private LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        try { return LocalDate.parse(o.toString()); } catch (Exception e) { return null; }
    }
}
