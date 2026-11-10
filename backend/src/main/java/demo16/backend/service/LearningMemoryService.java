package demo16.backend.service;

import demo16.backend.entity.LearningMemory;

import java.util.List;

public interface LearningMemoryService {
    LearningMemory recordTaskSummary(String studentId, Long taskId, String taskType,
                                     Integer score, String feedback, String weakPoints);

    LearningMemory recordPracticeSummary(String studentId, String practiceId, String knowledgeName,
                                         boolean correct, java.util.Map<String, Object> result);

    LearningMemory recordSessionSummary(String studentId, String sessionId, String summary, int messageCount);

    List<LearningMemory> recent(String studentId, int limit);

    List<LearningMemory> recentSessionSummaries(String studentId, String sessionId, int limit);

    String buildPromptMemory(String studentId, int limit);

    String buildSessionPromptMemory(String studentId, String sessionId, int limit);
}
