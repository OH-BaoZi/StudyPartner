package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.util.LearningTaskMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Type;
import java.util.*;

@Slf4j
@Component
public class GrammarTool implements LearningTool {

    @Autowired
    private AIService aiService;

    @Autowired
    private demo16.backend.ai.context.PromptContextService promptContextService;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        log.info("AI 生成语法题目: taskId={}", task.getId());

        List<Map<String, Object>> questions = generateQuestions(task.getTaskTitle(), profile);
        Map<String, Object> material = new HashMap<>();
        material.put("title", task.getTaskTitle());
        material.put("type", "GRAMMAR");

        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(task.getId());
        result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle());
        result.setMaterial(material);
        result.setQuestions(questions);
        result.setEstimatedMinutes(task.getEstimatedMinutes());
        result.setInstruction("选择每道语法题的正确答案");
        return result;
    }

    @Override
    public Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto) {
        log.info("评估语法结果: taskId={}", task.getId());

        int correct = 0;
        int total = 0;
        if (dto.getAnswers() != null) {
            total = dto.getAnswers().size();
            for (Map<String, Object> ans : dto.getAnswers()) {
                String studentAnswer = String.valueOf(ans.getOrDefault("answer", "")).trim().toUpperCase();
                String correctAnswer = String.valueOf(ans.getOrDefault("correctAnswer", "")).trim().toUpperCase();
                if (studentAnswer.equals(correctAnswer)) correct++;
            }
        }
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;

        String aiFeedback = generateAIFeedback(dto.getStudentId(), task.getTaskTitle(), correct, total, score);
        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", extractWeakPoints(aiFeedback));
        result.put("aiFeedback", aiFeedback);
        return result;
    }

    // ==================== 自由模式公开方法 ====================

    public List<Map<String, Object>> generateQuestions(String topic) {
        return generateQuestions(topic, (StudentProfile) null);
    }

    public List<Map<String, Object>> generateQuestions(String topic, StudentProfile profile) {
        return generateQuestions(topic, profile, topic);
    }

    public List<Map<String, Object>> generateQuestions(String topic, StudentProfile profile, String taskName) {
        String mode = LearningTaskMode.resolve("GRAMMAR", taskName);
        String prompt = "你是一位专业的英语语法老师。请根据以下主题生成8道语法选择题，严格返回JSON数组格式：\n" +
                "[{\"questionId\":1,\"stem\":\"题干\",\"options\":[\"A. xx\",\"B. xx\",\"C. xx\",\"D. xx\"],\"answer\":\"A\",\"explanation\":\"解析\",\"knowledgePoint\":\"知识点\"}]\n\n" +
                "学生水平：" + ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null) + "\n" +
                "要求：\n" +
                "1. 题目覆盖不同难度，但总体必须严格匹配学生水平；小学阶段只出基础语法，禁止虚拟语气、复杂从句等四六级考点\n" +
                "2. 题干中英文均可，以英文题干为主\n" +
                "3. 每道题的4个选项语法结构一致，有且仅有一个正确答案\n" +
                "4. 选项标签用 A. B. C. D.\n" +
                "5. 解析用中文简要说明\n" +
                "6. 只返回JSON数组，不要任何其他文字\n\n" +
                "题目主题：" + (topic != null ? topic : "英语语法综合练习") + "\n" +
                "【任务模式】" + mode + "\n" + LearningTaskMode.instructions("GRAMMAR", mode) + "\n" +
                "模式是强制约束，不能生成其他知识点的题目。";

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt);
            Object contentObj = resp.get("content");
            if (contentObj == null) return getFallbackQuestions(mode);

            String content = contentObj.toString()
                    .replace("```json", "").replace("```", "").trim();
            List<Map<String, Object>> parsed = JSON.parseArray(content, (Type) Map.class);
            return parsed == null || parsed.isEmpty() ? getFallbackQuestions(mode) : parsed;
        } catch (Exception e) {
            log.error("AI 生成语法题目失败: {}", e.getMessage());
            return getFallbackQuestions(mode);
        }
    }

    public Map<String, Object> evaluateAnswers(String studentId, List<Map<String, Object>> questions, List<String> answers) {
        List<Map<String, Object>> safeQuestions = questions == null ? Collections.emptyList() : questions;
        int correct = 0;
        int total = safeQuestions.size();
        if (answers != null) {
            for (int i = 0; i < Math.min(safeQuestions.size(), answers.size()); i++) {
                String studentAnswer = String.valueOf(answers.get(i)).trim().toUpperCase();
                Map<String, Object> question = safeQuestions.get(i);
                if (question == null) continue;
                String correctAnswer = String.valueOf(question.getOrDefault("answer", "")).trim().toUpperCase();
                if (studentAnswer.equals(correctAnswer)) correct++;
            }
        }
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;

        String aiFeedback = generateAIFeedback(studentId, "语法练习", correct, total, score);
        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", extractWeakPoints(aiFeedback));
        result.put("aiFeedback", aiFeedback);
        return result;
    }

    // ==================== 私有方法 ====================

    /** 反馈结合学生六维画像做对比（画像简报来自 PromptContextService 唯一出口） */
    private String generateAIFeedback(String studentId, String topic, int correct, int total, int score) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一位专业的英语语法教练。请根据学生的答题情况给出个性化反馈和建议。\n\n");
        String brief = promptContextService.buildProfileBrief(studentId);
        if (!brief.isEmpty()) {
            prompt.append("【该学生学情】").append(brief).append("\n");
            prompt.append("请把本次成绩与学生平时水平对比，指出是进步还是退步。\n\n");
        }
        prompt.append(String.format("【题目主题】%s\n", topic));
        prompt.append(String.format("【成绩】正确 %d/%d，得分 %d 分\n", correct, total, score));
        prompt.append("\n【要求】\n");
        prompt.append("1. 给出简短评价（1-2句话）\n");
        prompt.append("2. 指出可能的语法薄弱点\n");
        prompt.append("3. 给出下一步学习建议\n");
        prompt.append("\n请直接输出反馈内容，不要加标题或格式符号。");

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt.toString());
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                return resp.get("content").toString();
            }
        } catch (Exception e) {
            log.warn("AI 生成反馈失败: {}", e.getMessage());
        }
        return "语法正确率 " + score + "%，建议针对错题涉及的知识点进行专项复习";
    }

    private String extractWeakPoints(String aiFeedback) {
        if (aiFeedback == null || aiFeedback.isEmpty()) return "[]";
        List<String> weak = new ArrayList<>();
        if (aiFeedback.contains("时态") || aiFeedback.contains("tense")) weak.add("时态");
        if (aiFeedback.contains("从句") || aiFeedback.contains("clause")) weak.add("从句");
        if (aiFeedback.contains("非谓语") || aiFeedback.contains("non-finite")) weak.add("非谓语");
        if (aiFeedback.contains("虚拟") || aiFeedback.contains("subjunctive")) weak.add("虚拟语气");
        if (aiFeedback.contains("主谓一致") || aiFeedback.contains("agreement")) weak.add("主谓一致");
        if (aiFeedback.contains("介词") || aiFeedback.contains("preposition")) weak.add("介词搭配");
        return weak.isEmpty() ? "[]" : JSON.toJSONString(weak);
    }

    private List<Map<String, Object>> getFallbackQuestions() {
        List<Map<String, Object>> qs = new ArrayList<>();
        qs.add(Map.of("questionId", 1, "stem", "If I _____ you, I would accept the offer.",
                "options", List.of("A. am", "B. was", "C. were", "D. be"),
                "answer", "C", "explanation", "虚拟语气中 be 动词统一用 were。", "knowledgePoint", "虚拟语气"));
        qs.add(Map.of("questionId", 2, "stem", "She has been studying English _____ three years.",
                "options", List.of("A. since", "B. for", "C. in", "D. at"),
                "answer", "B", "explanation", "for 后接时间段，since 后接时间点。", "knowledgePoint", "介词搭配"));
        qs.add(Map.of("questionId", 3, "stem", "Neither the teacher nor the students _____ in the classroom.",
                "options", List.of("A. is", "B. are", "C. was", "D. be"),
                "answer", "B", "explanation", "neither...nor 遵循就近原则，students 是复数用 are。", "knowledgePoint", "主谓一致"));
        qs.add(Map.of("questionId", 4, "stem", "The book _____ on the desk is mine.",
                "options", List.of("A. lying", "B. lay", "C. laid", "D. lies"),
                "answer", "A", "explanation", "现在分词 lying 作后置定语修饰 the book。", "knowledgePoint", "非谓语"));
        qs.add(Map.of("questionId", 5, "stem", "By the time he arrives, we _____ for two hours.",
                "options", List.of("A. will wait", "B. will have waited", "C. waited", "D. have waited"),
                "answer", "B", "explanation", "by the time + 将来时，主句用将来完成时。", "knowledgePoint", "时态"));
        qs.add(Map.of("questionId", 6, "stem", "I don't know _____ he will come or not.",
                "options", List.of("A. that", "B. what", "C. whether", "D. which"),
                "answer", "C", "explanation", "whether...or not 表示'是否'，引导宾语从句。", "knowledgePoint", "从句"));
        qs.add(Map.of("questionId", 7, "stem", "It is essential that every student _____ the rules.",
                "options", List.of("A. follow", "B. follows", "C. followed", "D. following"),
                "answer", "A", "explanation", "It is essential that 后用虚拟语气，动词用原形。", "knowledgePoint", "虚拟语气"));
        qs.add(Map.of("questionId", 8, "stem", "He insisted that he _____ nothing wrong.",
                "options", List.of("A. did", "B. had done", "C. do", "D. does"),
                "answer", "B", "explanation", "insist 表示'坚持认为'时不用虚拟语气，用正常时态。", "knowledgePoint", "虚拟语气"));
        return qs;
    }

    private List<Map<String, Object>> getFallbackQuestions(String mode) {
        List<Map<String, Object>> all = getFallbackQuestions();
        if ("MIXED".equals(mode)) return all;
        String keyword = switch (mode) {
            case "SUBJUNCTIVE" -> "虚拟";
            case "TENSE" -> "时态";
            case "CLAUSE" -> "从句";
            case "CLOZE" -> "填空";
            default -> "";
        };
        if (keyword.isBlank()) return all;
        List<Map<String, Object>> filtered = all.stream()
                .filter(q -> String.valueOf(q.get("knowledgePoint")).contains(keyword))
                .toList();
        return filtered.isEmpty() ? all : filtered;
    }
}
