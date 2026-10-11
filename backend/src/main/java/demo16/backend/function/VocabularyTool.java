package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.entity.Word;
import demo16.backend.mapper.WordMapper;
import demo16.backend.service.AI.AIService;
import demo16.backend.util.LearningTaskMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.IllegalFormatCodePointException;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class VocabularyTool implements LearningTool{

    @Autowired
    private WordMapper wordMapper;
    @Autowired
    private AIService aiService;

    @Autowired
    private demo16.backend.ai.context.PromptContextService promptContextService;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        log.info("准备背单词任务：{}", task.getId());
        String category = ExamTypeUtil.materialCategory(profile != null ? profile.getExamType() : null);
        int count = 10;

        if (task.getTaskData() != null){
            try{
                Map<String , Object> data = JSON.parseObject(task.getTaskData(), Map.class);
                if (data.get("category")!=null) category = data.get("category").toString();
                if (data.get("count")!=null) count = Integer.parseInt(data.get("count").toString());
            } catch (Exception e) {
                log.warn("解析 taskData 失败:{}",e.getMessage());
            }
        }

        List<Word> words = wordMapper.selectRandomByCategory(category,count);

        //构建查询结果
        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(task.getId());
        result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle());
        result.setMaterial(words);
        result.setEstimatedMinutes(task.getEstimatedMinutes());
        String mode = LearningTaskMode.resolve("VOCABULARY", task.getTaskTitle());
        result.setInstruction(LearningTaskMode.instructions("VOCABULARY", mode)
                + " 请完成以下单词训练，完成后进入测试环节");
        return result;
    }

    @Override
    public Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto) {
        log.info("评估背单词结果: taskId={}", task.getId());

        int correct = dto.getCorrectCount() != null ? dto.getCorrectCount() : 0;
        int total = dto.getTotalCount() != null ? dto.getTotalCount() : 10;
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

    private String generateAIFeedback(PlanTask task,SubmitTaskDTO dto,int correct,int total,int score){
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一位专业的英语词汇老师。请根据学生的情况给出个性化反馈和建议");
        prompt.append(String.format("【任务】%s\n", task.getTaskTitle()));
        String mode = LearningTaskMode.resolve("VOCABULARY", task.getTaskTitle());
        prompt.append("【任务模式】").append(mode).append("\n")
                .append(LearningTaskMode.instructions("VOCABULARY", mode)).append("\n");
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
        prompt.append("2. 指出可能的薄弱点（如：近义词混淆、词根词缀不熟悉等）\n");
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
        return "本次背诵正确率 " + score + "%，" + (score >= 80 ? "掌握良好！" : "建议明天复习这些单词");
    }

    private String extractWeakPoints(String aiFeedback){
        if (aiFeedback == null || aiFeedback.isEmpty()) return "[]";
        if (aiFeedback.contains("混淆") || aiFeedback.contains("记不牢")) return "[\"词汇辨析能力\"]";
        if (aiFeedback.contains("拼写")) return "[\"拼写\"]";
        return "[]";
    }

}
