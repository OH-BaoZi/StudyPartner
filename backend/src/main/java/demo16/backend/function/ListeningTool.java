package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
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

import java.util.*;

@Slf4j
@Component
public class ListeningTool implements LearningTool {

    @Autowired
    private AIService aiService;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        log.info("准备听力任务: {}", task.getId());

        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(task.getId());
        result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle());
        result.setEstimatedMinutes(task.getEstimatedMinutes());
        result.setInstruction("请听取音频后完成题目，AI会根据你的答案给出详细反馈");

        // 使用 AI 生成听力题目
        List<Map<String, Object>> questions = generateQuestionsByAI(task, profile);
        result.setQuestions(questions);
        result.setMaterial("AI已根据任务生成听力题目，共 " + (questions != null ? questions.size() : 0) + " 题");

        return result;
    }

    @Override
    public Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto) {
        log.info("评估听力结果: taskId={}", task.getId());

        // 使用 AI 进行详细评估
        Map<String, Object> evaluation = evaluateByAI(task, dto);
        if (evaluation != null) {
            return evaluation;
        }

        // AI 评估失败时的备用方案
        int correct = dto.getCorrectCount() != null ? dto.getCorrectCount() : 0;
        int total = dto.getTotalCount() != null ? dto.getTotalCount() : 5;
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;

        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", "[]");
        result.put("aiFeedback", "听力正确率 " + score + "%");
        return result;
    }

    /**
     * 对外暴露的方法：根据材料信息生成听力题目（供自由模式使用）
     */
    public List<Map<String, Object>> generateQuestionsForMaterial(String title, String category) {
        return generateQuestionsForMaterial(title, category, null);
    }

    public List<Map<String, Object>> generateQuestionsForMaterial(String title, String category, String examType) {
        return generateQuestionsForMaterial(title, category, examType, title);
    }

    public List<Map<String, Object>> generateQuestionsForMaterial(String title, String category, String examType, String taskName) {
        String mode = LearningTaskMode.resolve("LISTENING", taskName);
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语听力出题专家。请根据以下信息生成8道听力选择题。\n\n");
        prompt.append("【材料信息】\n");
        prompt.append("- 标题：").append(title != null ? title : "英语听力练习").append("\n");
        prompt.append("- 类别：").append(category != null ? category : "CET4").append("\n\n");
        prompt.append("- 学生水平：").append(ExamTypeUtil.displayName(examType)).append("\n");
        prompt.append("- 任务名称：").append(taskName).append("\n");
        prompt.append("- 任务模式：").append(mode).append("（强制执行）\n");
        prompt.append(LearningTaskMode.instructions("LISTENING", mode)).append("\n");
        prompt.append("【要求】\n");
        prompt.append("1. 每道题4个选项（A/B/C/D），标注正确答案\n");
        prompt.append("2. 题型：主旨题、细节题、推断题、态度题各2道\n");
        prompt.append("3. 难度必须严格匹配学生水平，禁止直接使用四六级难度题目\n");
        prompt.append("4. 输出严格JSON数组，不要任何额外文字\n\n");
        prompt.append("【输出格式】\n");
        prompt.append("[\n");
        prompt.append("  {\"questionId\": 1, \"stem\": \"...\", \"options\": [\"A. xxx\", \"B. xxx\", \"C. xxx\", \"D. xxx\"], \"answer\": \"A\"},\n");
        prompt.append("  ...\n");
        prompt.append("]\n");

        Map<String, Object> aiResult = aiService.callChatAPI(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            List<Map<String, Object>> questions = parseQuestions(content);
            if (!questions.isEmpty()) {
                return questions;
            }
        }
        return getFallbackQuestions();
    }

    /**
     * 对外暴露的方法：评估听力答案（供自由模式使用）
     */
    public Map<String, Object> evaluateAnswers(List<Map<String, Object>> questions, List<String> studentAnswers) {
        // 自由模式允许客户端省略题目或答案；统一按空列表处理，避免备用评分阶段越界/空指针。
        List<Map<String, Object>> safeQuestions = questions == null ? Collections.emptyList() : questions;
        List<String> safeStudentAnswers = studentAnswers == null ? Collections.emptyList() : studentAnswers;
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语听力评分专家。请根据以下题目和答案进行评分。\n\n");
        prompt.append("【题目与正确答案】\n");
        for (int i = 0; i < safeQuestions.size(); i++) {
            Map<String, Object> q = safeQuestions.get(i);
            if (q == null) {
                continue;
            }
            prompt.append("第").append(i + 1).append("题：").append(q.get("stem")).append("\n");
            prompt.append("  正确答案：").append(q.get("answer")).append("\n");
            prompt.append("  学生答案：").append(i < safeStudentAnswers.size() ? safeStudentAnswers.get(i) : "未作答").append("\n\n");
        }

        prompt.append("【输出格式（严格JSON）】\n");
        prompt.append("{\n");
        prompt.append("  \"score\": 0-100整数,\n");
        prompt.append("  \"correctCount\": 正确题数,\n");
        prompt.append("  \"totalCount\": 总题数,\n");
        prompt.append("  \"weakPoints\": [\"薄弱点1\", \"薄弱点2\"],\n");
        prompt.append("  \"aiFeedback\": \"详细中文反馈（50-150字），指出错误类型并给出改进建议\"\n");
        prompt.append("}\n");

        Map<String, Object> aiResult = aiService.callChatAPI(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            Map<String, Object> parsed = parseEvaluation(content);
            if (parsed != null) {
                return parsed;
            }
        }

        // 备用
        int correct = 0;
        int total = safeQuestions.size();
        for (int i = 0; i < safeQuestions.size() && i < safeStudentAnswers.size(); i++) {
            Map<String, Object> question = safeQuestions.get(i);
            if (question == null) {
                continue;
            }
            String correctAnswer = (String) question.get("answer");
            String studentAnswer = safeStudentAnswers.get(i);
            if (correctAnswer != null && correctAnswer.equalsIgnoreCase(studentAnswer != null ? studentAnswer.replaceFirst("^[A-D]\\.\\s*", "").trim() : "")) {
                correct++;
            }
        }
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;
        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", "[]");
        result.put("aiFeedback", "正确率 " + score + "%（" + correct + "/" + total + "）");
        return result;
    }

    // ==================== 私有方法 ====================

    private List<Map<String, Object>> generateQuestionsByAI(PlanTask task, StudentProfile profile) {
        String prompt = buildQuestionPrompt(task, profile);
        Map<String, Object> aiResult = aiService.callChatAPI(prompt);
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            List<Map<String, Object>> questions = parseQuestions(content);
            if (!questions.isEmpty()) {
                return questions;
            }
        }
        log.warn("AI生成听力题目失败，使用备用题目");
        return getFallbackQuestions();
    }

    private Map<String, Object> evaluateByAI(PlanTask task, SubmitTaskDTO dto) {
        String prompt = buildEvaluationPrompt(task, dto);
        Map<String, Object> aiResult = aiService.callChatAPI(prompt);
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            Map<String, Object> parsed = parseEvaluation(content);
            if (parsed != null) {
                return parsed;
            }
        }
        log.warn("AI评估听力失败，使用备用评估");
        return null;
    }

    private String buildQuestionPrompt(PlanTask task, StudentProfile profile) {
        String mode = LearningTaskMode.resolve("LISTENING", task.getTaskTitle());
        return "你是一名专业的英语听力出题专家。请根据以下任务信息生成8道听力选择题。\n\n"
                + "【任务信息】\n"
                + "- 标题：" + (task.getTaskTitle() != null ? task.getTaskTitle() : "听力练习") + "\n"
                + "- 学生水平：" + ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null) + "\n"
                + "- 任务模式：" + mode + "（强制执行）\n"
                + LearningTaskMode.instructions("LISTENING", mode) + "\n"
                + (task.getTaskDesc() != null ? "- 描述：" + task.getTaskDesc() + "\n" : "")
                + "\n【要求】\n"
                + "1. 每道题4个选项（A/B/C/D），标注正确答案\n"
                + "2. 题型包括：主旨题、细节题、推断题、态度题\n"
                + "3. 难度必须严格匹配学生水平，小学阶段只使用基础词汇和短句，禁止出现四六级难度题目\n"
                + "4. 严格输出JSON数组，不要任何额外文字\n\n"
                + "【输出格式】\n"
                + "[\n"
                + "  {\"questionId\": 1, \"stem\": \"...\", \"options\": [\"A. xxx\", \"B. xxx\", \"C. xxx\", \"D. xxx\"], \"answer\": \"A\"},\n"
                + "  ...\n"
                + "]\n";
    }

    private String buildEvaluationPrompt(PlanTask task, SubmitTaskDTO dto) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语听力评分专家。请根据学生的答题情况给出详细评估。\n\n");
        prompt.append("【任务信息】\n");
        prompt.append("- 标题：").append(task.getTaskTitle() != null ? task.getTaskTitle() : "听力练习").append("\n\n");
        prompt.append("【学生答题情况】\n");
        if (dto.getAnswers() != null && !dto.getAnswers().isEmpty()) {
            for (int i = 0; i < dto.getAnswers().size(); i++) {
                Map<String, Object> ans = dto.getAnswers().get(i);
                prompt.append("第").append(i + 1).append("题：").append(ans.get("answer")).append("\n");
            }
        }
        prompt.append("\n【输出格式（严格JSON）】\n");
        prompt.append("{\n");
        prompt.append("  \"score\": 0-100整数,\n");
        prompt.append("  \"correctCount\": 正确题数,\n");
        prompt.append("  \"totalCount\": 总题数,\n");
        prompt.append("  \"weakPoints\": [\"薄弱点1\", \"薄弱点2\"],\n");
        prompt.append("  \"aiFeedback\": \"详细中文反馈（50-150字）\"\n");
        prompt.append("}\n");
        return prompt.toString();
    }

    private List<Map<String, Object>> parseQuestions(String content) {
        try {
            content = content.replace("```json", "").replace("```", "").trim();
            JSONArray arr = JSON.parseArray(content);
            List<Map<String, Object>> questions = new ArrayList<>();
            for (int i = 0; i < arr.size(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                Map<String, Object> q = new HashMap<>();
                q.put("questionId", obj.getInteger("questionId"));
                q.put("stem", obj.getString("stem"));
                q.put("options", obj.getList("options", String.class));
                q.put("answer", obj.getString("answer"));
                questions.add(q);
            }
            return questions;
        } catch (Exception e) {
            log.error("解析AI听力题目失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private Map<String, Object> parseEvaluation(String content) {
        try {
            content = content.replace("```json", "").replace("```", "").trim();
            JSONObject obj = JSON.parseObject(content);
            Map<String, Object> result = new HashMap<>();
            result.put("score", obj.getIntValue("score"));
            result.put("correctCount", obj.getIntValue("correctCount"));
            result.put("totalCount", obj.getIntValue("totalCount"));
            result.put("weakPoints", obj.getString("weakPoints"));
            result.put("aiFeedback", obj.getString("aiFeedback"));
            return result;
        } catch (Exception e) {
            log.error("解析AI评估失败: {}", e.getMessage());
            return null;
        }
    }

    private List<Map<String, Object>> getFallbackQuestions() {
        List<Map<String, Object>> list = new ArrayList<>();
        String[][] data = {
            {"What is the main topic of the conversation?", "A. Education", "B. Technology", "C. Environment", "D. Economy", "A"},
            {"What does the speaker suggest about the current situation?", "A. It is improving", "B. It remains unchanged", "C. It is getting worse", "D. It is unpredictable", "C"},
            {"What action should be taken according to the passage?", "A. Immediate measures", "B. Further research", "C. Public discussion", "D. International cooperation", "A"},
            {"What is the speaker's attitude towards the issue?", "A. Optimistic", "B. Pessimistic", "C. Neutral", "D. Concerned", "D"},
            {"What can be inferred from the passage?", "A. The problem is easily solved", "B. More resources are needed", "C. The situation is unique", "D. Everyone agrees", "B"},
            {"Why does the speaker mention the example?", "A. To illustrate a point", "B. To provide evidence", "C. To make a comparison", "D. To raise a question", "A"},
            {"What does the speaker expect to happen in the future?", "A. Significant changes", "B. Minor adjustments", "C. No change at all", "D. Uncertain outcomes", "D"},
            {"What is the most important factor according to the passage?", "A. Time", "B. Money", "C. People", "D. Technology", "C"}
        };
        for (int i = 0; i < data.length; i++) {
            Map<String, Object> q = new HashMap<>();
            q.put("questionId", i + 1);
            q.put("stem", data[i][0]);
            q.put("options", Arrays.asList(data[i][1], data[i][2], data[i][3], data[i][4]));
            q.put("answer", data[i][5]);
            list.add(q);
        }
        return list;
    }
}
