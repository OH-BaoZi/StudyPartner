package demo16.backend.service.impl;

import com.alibaba.fastjson2.JSON;
import demo16.backend.entity.LearningMemory;
import demo16.backend.mapper.LearningMemoryMapper;
import demo16.backend.service.LearningMemoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LearningMemoryServiceImpl implements LearningMemoryService {
    private final LearningMemoryMapper mapper;

    @Override
    public LearningMemory recordTaskSummary(String studentId, Long taskId, String taskType,
                                            Integer score, String feedback, String weakPoints) {
        if (studentId == null || studentId.isBlank()) return null;
        int safeScore = score == null ? 0 : Math.max(0, Math.min(100, score));
        String type = taskType == null || taskType.isBlank() ? "UNKNOWN" : taskType;
        String summary = "完成" + type + "学习任务，得分" + safeScore + "分。"
                + (weakPoints == null || weakPoints.isBlank() ? "" : "需要关注：" + weakPoints + "。");
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("taskType", type);
        facts.put("score", safeScore);
        facts.put("feedback", feedback);
        facts.put("weakPoints", weakPoints);
        LearningMemory memory = new LearningMemory();
        memory.setStudentId(studentId);
        memory.setMemoryType("TASK_SUMMARY");
        memory.setSourceType("TASK");
        memory.setSourceId(taskId == null ? null : String.valueOf(taskId));
        memory.setSummary(summary);
        memory.setFacts(JSON.toJSONString(facts));
        memory.setCreatedAt(LocalDateTime.now());
        mapper.insert(memory);
        return memory;
    }

    @Override
    public LearningMemory recordPracticeSummary(String studentId, String practiceId, String knowledgeName,
                                                boolean correct, Map<String, Object> result) {
        LearningMemory memory = new LearningMemory();
        memory.setStudentId(studentId);
        memory.setMemoryType("PRACTICE_RESULT");
        memory.setSourceType("PRACTICE");
        memory.setSourceId(practiceId);
        memory.setSummary("最新练习 " + practiceId + "（" + (knowledgeName == null ? "知识点未匹配" : knowledgeName)
                + "）：" + (correct ? "本次答对" : "本次答错")
                + "。这是一道题的表现；不能据此声称六维能力或考试成绩提高。");
        memory.setFacts(JSON.toJSONString(result));
        memory.setCreatedAt(LocalDateTime.now());
        if (mapper.insert(memory) != 1) throw new IllegalStateException("练习记忆保存失败");
        return memory;
    }

    @Override
    public LearningMemory recordSessionSummary(String studentId, String sessionId, String summary, int messageCount) {
        if (studentId == null || studentId.isBlank() || sessionId == null || sessionId.isBlank()
                || summary == null || summary.isBlank()) return null;
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("sessionId", sessionId);
        facts.put("messageCount", Math.max(0, messageCount));
        LearningMemory memory = new LearningMemory();
        memory.setStudentId(studentId);
        memory.setMemoryType("SESSION_SUMMARY");
        memory.setSourceType("CHAT");
        memory.setSourceId(sessionId);
        memory.setSummary(summary.trim());
        memory.setFacts(JSON.toJSONString(facts));
        memory.setCreatedAt(LocalDateTime.now());
        mapper.insert(memory);
        return memory;
    }

    @Override
    public List<LearningMemory> recent(String studentId, int limit) {
        if (studentId == null || studentId.isBlank()) return List.of();
        return mapper.selectRecent(studentId, null, null, Math.max(1, Math.min(limit, 50)));
    }

    @Override
    public List<LearningMemory> recentSessionSummaries(String studentId, String sessionId, int limit) {
        if (studentId == null || studentId.isBlank() || sessionId == null || sessionId.isBlank()) return List.of();
        return mapper.selectRecent(studentId, "SESSION_SUMMARY", sessionId, Math.max(1, Math.min(limit, 10)));
    }

    @Override
    public String buildPromptMemory(String studentId, int limit) {
        List<LearningMemory> memories = recent(studentId, limit);
        if (memories.isEmpty()) return "";
        StringBuilder out = new StringBuilder("【长期学习记忆（任务后摘要）】\n");
        for (LearningMemory memory : memories) {
            out.append("- ").append(memory.getSummary()).append("（")
                    .append(memory.getCreatedAt() == null ? "" : memory.getCreatedAt().toLocalDate())
                    .append(")\n");
        }
        out.append("以上是历史经验摘要，只能作为参考；与本次实时数据冲突时以实时数据为准。\n");
        return out.toString();
    }

    @Override
    public String buildSessionPromptMemory(String studentId, String sessionId, int limit) {
        List<LearningMemory> memories = recentSessionSummaries(studentId, sessionId, limit);
        if (memories.isEmpty()) return "";
        StringBuilder out = new StringBuilder("【会话压缩摘要】\n");
        for (LearningMemory memory : memories) {
            out.append("- ").append(memory.getSummary()).append("\n");
        }
        out.append("以上是本会话较早内容的压缩摘要；最近消息优先级更高。\n");
        return out.toString();
    }
}
