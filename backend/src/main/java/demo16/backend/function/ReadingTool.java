package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.LearningMaterialMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.util.LearningTaskMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class ReadingTool implements LearningTool {

    @Autowired
    private LearningMaterialMapper materialMapper;
    @Autowired
    private AIService aiService;

    @Autowired
    private demo16.backend.ai.context.PromptContextService promptContextService;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        log.info("准备阅读任务: {}", task.getId());

        String materialType = "GRAMMAR".equals(task.getTaskType()) ? "GRAMMAR" : "READING";
        List<LearningMaterial> materials = materialMapper.selectByTypeAndDifficulty(materialType, 3, 1);
        LearningMaterial material = materials.isEmpty() ? null : materials.get(0);

        if (material != null) {
            materialMapper.incrementUsageCount(material.getId());
        }

        List<Map<String, Object>> questions = generateQuestions(material, task.getTaskTitle(), profile);

        // 如果 AI 生成了阅读材料（无数据库材料时），构建 material 信息
        if (material == null) {
            Map<String, Object> aiMaterial = new HashMap<>();
            aiMaterial.put("title", task.getTaskTitle());
            aiMaterial.put("content", "AI 根据任务主题生成的阅读材料");
            aiMaterial.put("type", "READING");
            material = new LearningMaterial();
            material.setTitle(task.getTaskTitle());
            material.setContent("AI 根据任务主题生成的阅读材料");
        }

        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(task.getId());
        result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle());
        result.setMaterial(material);
        result.setQuestions(questions);
        result.setEstimatedMinutes(task.getEstimatedMinutes());
        result.setInstruction("阅读材料后完成下方题目");
        return result;
    }

    @Override
    public Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto) {
        log.info("评估阅读结果: taskId={}", task.getId());

        int correct = dto.getCorrectCount() != null ? dto.getCorrectCount() : 0;
        int total = dto.getTotalCount() != null ? dto.getTotalCount() : 5;
        int score = total > 0 ? (int) (correct * 100.0 / total) : 0;

        String aiFeedback = generateAIFeedback(task, dto, correct, total, score);

        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("correctCount", correct);
        result.put("totalCount", total);
        result.put("weakPoints", extractWeakPoints(aiFeedback));
        result.put("aiFeedback", aiFeedback);
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> generateQuestions(LearningMaterial material, String taskTitle, StudentProfile profile) {
        String mode = LearningTaskMode.resolve("READING", taskTitle);
        // 有材料时：基于材料出题
        if (material != null && material.getContent() != null && !material.getContent().isBlank()) {
            String prompt = "请根据以下阅读材料生成5道选择题，严格返回JSON数组格式：\n" +
                    "[{\"question\":\"题目\",\"options\":[\"A. xx\",\"B. xx\",\"C. xx\",\"D. xx\"],\"answer\":\"A\",\"explanation\":\"解析\"}]\n\n" +
                    "任务主题：" + taskTitle + "\n" +
                    "任务模式：" + mode + "（强制执行）\n" + LearningTaskMode.instructions("READING", mode) + "\n" +
                    "学生水平：" + ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null) + "\n" +
                    "题目难度必须严格匹配学生水平，小学阶段不要出现四六级难度表达。\n" +
                    "材料：" + material.getContent();

            try {
                Map<String, Object> resp = aiService.callChatAPI(prompt);
                Object contentObj = resp.get("content");
                if (contentObj != null) {
                    String content = contentObj.toString()
                            .replace("```json", "").replace("```", "").trim();
                    return JSON.parseArray(content, (Type) Map.class);
                }
            } catch (Exception e) {
                log.error("AI 生成题目失败: {}", e.getMessage());
            }
        }

        // 无材料时：AI 根据任务标题生成阅读材料 + 题目
        log.info("无阅读材料，AI 根据任务标题生成: {}", taskTitle);
        String prompt = "你是一名专业的英语阅读出题老师。请根据以下任务主题，首先生成一段150-250词的英文阅读材料，然后基于材料出5道阅读理解选择题。\n\n"
                + "【任务主题】" + taskTitle + "\n"
                + "【任务模式】" + mode + "（强制执行）\n"
                + LearningTaskMode.instructions("READING", mode) + "\n\n"
                + "【学生水平】" + ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null) + "\n\n"
                + "【难度要求】文章和题目必须严格匹配学生水平，小学阶段只使用简单句和基础词汇，禁止四六级难度。\n\n"
                + "【输出格式（严格JSON）】\n"
                + "{\n"
                + "  \"passage\": \"英文阅读材料全文\",\n"
                + "  \"questions\": [\n"
                + "    {\"question\":\"题目\",\"options\":[\"A. xx\",\"B. xx\",\"C. xx\",\"D. xx\"],\"answer\":\"A\",\"explanation\":\"中文解析\"}\n"
                + "  ]\n"
                + "}\n";

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt);
            Object contentObj = resp.get("content");
            if (contentObj != null) {
                String content = contentObj.toString()
                        .replace("```json", "").replace("```", "").trim();
                Map<String, Object> parsed = JSON.parseObject(content, Map.class);
                if (parsed != null && parsed.containsKey("questions")) {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> questions = (List<Map<String, Object>>) parsed.get("questions");
                    return questions;
                }
            }
        } catch (Exception e) {
            log.error("AI 根据 taskTitle 生成题目失败: {}", e.getMessage());
        }

        return Collections.emptyList();
    }

    private String generateAIFeedback(PlanTask task, SubmitTaskDTO dto, int correct, int total, int score) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一位专业的英语阅读教练。请根据学生的答题情况给出个性化反馈和建议。\n\n");
        prompt.append(String.format("【任务】%s\n", task.getTaskTitle()));
        prompt.append(String.format("【成绩】正确 %d/%d，得分 %d 分\n", correct, total, score));
        // 学情简报来自 PromptContextService 唯一出口，让反馈与学生平时水平对比
        String brief = promptContextService.buildProfileBrief(dto.getStudentId());
        if (!brief.isEmpty()) {
            prompt.append("【该学生学情】").append(brief).append("\n");
            prompt.append("请把本次表现与学生平时水平对比。\n");
        }
        if (dto.getFeedback() != null) {
            prompt.append(String.format("【学生反馈】%s\n", dto.getFeedback()));
        }
        prompt.append("\n【要求】\n");
        prompt.append("1. 给出简短评价（1-2句话）\n");
        prompt.append("2. 指出可能的薄弱点（如：主旨题易错、细节题定位不准等）\n");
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
        return "阅读正确率 " + score + "%，建议精读错题对应段落";
    }

    private String extractWeakPoints(String aiFeedback) {
        if (aiFeedback == null || aiFeedback.isEmpty()) return "[]";
        if (aiFeedback.contains("主旨") || aiFeedback.contains("中心")) return "[\"主旨理解\"]";
        if (aiFeedback.contains("细节") || aiFeedback.contains("定位")) return "[\"细节定位\"]";
        return "[]";
    }
}
