package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import demo16.backend.util.LearningTaskMode;

import java.util.*;

@Slf4j
@Component
public class SpeakingTool implements LearningTool {

    @Autowired
    private AIService aiService;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        log.info("准备口语任务: {}", task.getId());

        TaskResultDTO result = new TaskResultDTO();
        result.setTaskId(task.getId());
        result.setTaskType(task.getTaskType());
        result.setTaskTitle(task.getTaskTitle());
        result.setEstimatedMinutes(task.getEstimatedMinutes());

        String taskTitle = task.getTaskTitle() != null ? task.getTaskTitle() : "";
        boolean isReading = taskTitle.contains("朗读") || taskTitle.contains("read") || taskTitle.contains("Read");

        if (isReading) {
            // 朗读模式：生成一段英文短文供朗读
            String passage = generateReadingPassage(task, profile);
            result.setMaterial(passage);
            result.setInstruction("请朗读以下英文短文，完成录音后系统将自动评测你的发音、流利度和准确性");
        } else {
            // 话题讨论模式：生成口语话题
            Map<String, Object> topicData = generateTopicWithProfile(taskTitle, profile);
            result.setMaterial(topicData.get("topic"));
            result.setInstruction("请根据以下话题进行口语练习，完成录音后系统将自动评测你的发音、流利度和语法");
        }

        return result;
    }

    @Override
    public Map<String, Object> evaluate(PlanTask task, SubmitTaskDTO dto) {
        log.info("评估口语结果: taskId={}", task.getId());

        // 从答案中提取转写文本
        String transcript = "";
        if (dto.getAnswers() != null && !dto.getAnswers().isEmpty()) {
            Map<String, Object> firstAnswer = dto.getAnswers().get(0);
            if (firstAnswer != null) {
                Object transcriptObj = firstAnswer.get("transcript");
                if (transcriptObj != null) {
                    transcript = transcriptObj.toString();
                }
            }
        }

        // 使用 AI 评估口语
        Map<String, Object> evaluation = evaluateByAI(task, transcript);
        if (evaluation != null) {
            return evaluation;
        }

        // 备用评估
        Map<String, Object> result = new HashMap<>();
        result.put("score", 70);
        result.put("correctCount", 0);
        result.put("totalCount", 0);
        result.put("weakPoints", "[]");
        result.put("aiFeedback", "口语评分功能暂时不可用");
        return result;
    }

    /**
     * 对外暴露的方法：根据话题生成口语题目（供自由模式使用）
     */
    public String generateTopic(String category) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语考官。请为以下类别生成一个英语口语话题。\n\n");
        prompt.append("【类别】").append(category != null ? category : "CET4").append("\n\n");
        prompt.append("【要求】\n");
        prompt.append("1. 话题贴近日常生活或校园场景\n");
        prompt.append("2. 用英文提问，难度与 ").append(category != null ? category : "CET4").append(" 水平匹配\n");
        prompt.append("3. 话题应能让考生说1-2分钟\n");
        prompt.append("4. 只返回话题文本，不要任何额外说明\n\n");
        prompt.append("例如：\n");
        prompt.append("- Describe a memorable trip you have taken. Explain why it was memorable.\n");
        prompt.append("- What are the advantages and disadvantages of studying online?\n");

        Map<String, Object> aiResult = aiService.callChatAPI(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            if (content != null && !content.trim().isEmpty()) {
                return content.trim();
            }
        }
        return "Describe your favorite hobby and explain why you enjoy it. Include details about when you started, how often you do it, and what makes it special to you.";
    }

    /**
     * 结合学生学情和任务名称，智能生成口语题目
     */
    public Map<String, Object> generateTopicWithProfile(String taskTitle, StudentProfile profile) {
        String mode = LearningTaskMode.resolve("SPEAKING", taskTitle);
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语考官。请根据学生学情和任务要求生成一个英语口语话题，并给出准确的中文翻译。\n\n");

        prompt.append("【任务要求】\n");
        prompt.append("- 任务名称：").append(taskTitle != null ? taskTitle : "口语练习").append("\n");
        prompt.append("- 任务模式：").append(mode).append("（强制执行）\n");
        prompt.append(LearningTaskMode.instructions("SPEAKING", mode)).append("\n");

        prompt.append("\n【学生学情】\n");
        if (profile == null) {
            prompt.append("- 无学情数据，请出通用难度题目\n");
        } else {
            prompt.append("- 考试类型：").append(profile.getExamType() != null ? profile.getExamType() : "未指定").append("\n");
            prompt.append("- 目标分数：").append(profile.getTargetScore() != null ? profile.getTargetScore() : "未指定").append("\n");
            prompt.append("- 口语水平(0-100)：").append(profile.getSpeakingScore() != null ? profile.getSpeakingScore() : "未评估").append("\n");
            if (profile.getWeaknesses() != null && !profile.getWeaknesses().trim().isEmpty()) {
                prompt.append("- 薄弱点：").append(profile.getWeaknesses()).append("\n");
            }
            if (profile.getStrengths() != null && !profile.getStrengths().trim().isEmpty()) {
                prompt.append("- 优势：").append(profile.getStrengths()).append("\n");
            }
        }

        prompt.append("\n【出题要求】\n");
        prompt.append("1. 根据口语水平出题（低于60分出基础话题，60-80出中等话题，80以上出思辨性话题）\n");
        prompt.append("2. 话题贴近日常生活或校园场景\n");
        prompt.append("3. 话题应能让考生说1-2分钟\n");
        prompt.append("4. 严格依据任务名称出题，尤其要执行任务名称括号内描述的具体形式或内容\n");
        prompt.append("   例如“看图描述并录音”应出图片/场景描述类口语题，而不是普通的观点讨论题\n");
        prompt.append("5. 输出严格 JSON，不要任何额外说明或 Markdown 代码块\n");
        prompt.append("   格式：{\"topic\":\"英文话题文本\",\"translation\":\"该话题的中文翻译\"}\n\n");
        prompt.append("例如：\n");
        prompt.append("{\"topic\":\"Describe a memorable trip you have taken. Explain why it was memorable.\",\"translation\":\"描述一次你难忘的旅行，并解释它为什么令你难忘。\"}\n");
        prompt.append("{\"topic\":\"What are the advantages and disadvantages of studying online?\",\"translation\":\"在线学习有哪些优点和缺点？\"}\n");

        String fallbackTopic = "Describe your favorite hobby and explain why you enjoy it. Include details about when you started, how often you do it, and what makes it special to you.";
        String fallbackTranslation = "描述你最喜欢的爱好，并解释你为什么喜欢它。请说明你是什么时候开始的、多久做一次，以及它为什么对你很特别。";
        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt.toString());
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                String content = resp.get("content").toString().trim();
                if (!content.isEmpty()) {
                    Map<String, Object> parsed = parseTopicWithTranslation(content, mode);
                    if (parsed != null) return parsed;
                }
            }
        } catch (Exception e) {
            log.warn("AI 生成口语话题失败: {}", e.getMessage());
        }
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("topic", fallbackTopic);
        fallback.put("translation", fallbackTranslation);
        fallback.put("mode", mode);
        return fallback;
    }

    private Map<String, Object> parseTopicWithTranslation(String content, String mode) {
        try {
            String clean = content
                    .replace("```json", "")
                    .replace("```", "")
                    .trim();
            JSONObject obj = JSON.parseObject(clean);
            String topic = obj.getString("topic");
            String translation = obj.getString("translation");
            if (topic == null || topic.isBlank()) return null;

            Map<String, Object> result = new HashMap<>();
            result.put("topic", topic.trim());
            result.put("translation", translation != null ? translation.trim() : "");
            result.put("mode", mode);
            return result;
        } catch (Exception e) {
            log.warn("解析AI口语话题JSON失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 对外暴露的方法：评估口语转写文本（供自由模式使用）
     */
    public Map<String, Object> evaluateTranscript(String transcript, String topic, Integer durationSeconds) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语考官。请根据以下学生口语转写文本进行评分。\n\n");
        prompt.append("【话题】").append(topic != null ? topic : "未指定").append("\n");
        prompt.append("【录音时长】").append(durationSeconds != null ? durationSeconds + "秒" : "未知").append("\n");
        prompt.append("【学生口语转写文本】\n").append(transcript != null && !transcript.trim().isEmpty() ? transcript : "(无语音内容)").append("\n\n");

        prompt.append("【评分维度与输出格式（严格JSON）】\n");
        prompt.append("{\n");
        prompt.append("  \"pronunciation\": 0-100整数（发音准确度，考虑语音语调）,\n");
        prompt.append("  \"fluency\": 0-100整数（流利度，考虑语速、停顿、重复）,\n");
        prompt.append("  \"grammar\": 0-100整数（语法正确性，考虑时态、句式、用词）,\n");
        prompt.append("  \"vocabulary\": 0-100整数（词汇丰富度，考虑用词多样性）,\n");
        prompt.append("  \"overallScore\": 0-100整数（综合评分）,\n");
        prompt.append("  \"suggestion\": \"详细中文建议（80-200字），指出优缺点并给出改进方向\"\n");
        prompt.append("}\n");

        Map<String, Object> aiResult = aiService.callChatAPI(prompt.toString());
        if (Boolean.TRUE.equals(aiResult.get("success"))) {
            String content = (String) aiResult.get("content");
            Map<String, Object> parsed = parseSpeakingEvaluation(content);
            if (parsed != null) {
                return parsed;
            }
        }

        // 备用评估
        return getFallbackSpeakingEvaluation(transcript, durationSeconds);
    }

    // ==================== 私有方法 ====================

    private String generateTopicByAI(PlanTask task) {
        String category = task.getTaskTitle() != null ? task.getTaskTitle() : "CET4";
        return generateTopic(category);
    }

    private String generateReadingPassage(PlanTask task, StudentProfile profile) {
        String taskTitle = task.getTaskTitle() != null ? task.getTaskTitle() : "英语朗读练习";
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的英语口语老师。请生成一段适合学生朗读的英文短文。\n\n");
        prompt.append("【任务主题】").append(taskTitle).append("\n\n");
        prompt.append("【学生水平】").append(ExamTypeUtil.displayName(profile != null ? profile.getExamType() : null)).append("\n\n");
        prompt.append("【要求】\n");
        prompt.append("1. 短文长度和词汇难度必须严格匹配上述学生水平，小学阶段使用简单句和基础词汇，不要出现四六级难度表达\n");
        prompt.append("2. 内容连贯有意义（可以是故事片段、观点论述、场景描述等）\n");
        prompt.append("3. 包含多种语音现象（连读、重音、语调变化）\n");
        prompt.append("4. 只返回短文文本，不要任何额外说明或标题\n");

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt.toString());
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                String content = resp.get("content").toString().trim();
                if (!content.isEmpty()) return content;
            }
        } catch (Exception e) {
            log.warn("AI 生成朗读短文失败: {}", e.getMessage());
        }
        return "Technology has changed the way we live and work. From smartphones to artificial intelligence, new innovations appear every day. Many people believe that these changes make life easier, while others worry about their impact on jobs and privacy. However, one thing is clear: we must learn to adapt to this rapidly changing world. By staying curious and open-minded, we can make the most of what technology has to offer.";
    }

    private Map<String, Object> evaluateByAI(PlanTask task, String transcript) {
        String topic = task.getTaskTitle() != null ? task.getTaskTitle() : "英语口语练习";
        return evaluateTranscript(transcript, topic, null);
    }

    private Map<String, Object> parseSpeakingEvaluation(String content) {
        try {
            content = content.replace("```json", "").replace("```", "").trim();
            JSONObject obj = JSON.parseObject(content);
            Map<String, Object> result = new HashMap<>();
            result.put("pronunciation", obj.getIntValue("pronunciation"));
            result.put("fluency", obj.getIntValue("fluency"));
            result.put("grammar", obj.getIntValue("grammar"));
            result.put("vocabulary", obj.getIntValue("vocabulary"));
            result.put("overallScore", obj.getIntValue("overallScore"));
            result.put("suggestion", obj.getString("suggestion"));
            return result;
        } catch (Exception e) {
            log.error("解析AI口语评估失败: {}", e.getMessage());
            return null;
        }
    }

    private Map<String, Object> getFallbackSpeakingEvaluation(String transcript, Integer durationSeconds) {
        int words = transcript != null ? transcript.trim().split("\\s+").length : 0;
        int duration = durationSeconds != null ? durationSeconds : 0;
        double wpm = duration > 0 ? (double) words / duration * 60 : 0;

        int pron = 60, flu = 60, gram = 60, voc = 60, overall = 60;
        String suggestion = "请继续练习，多说多练是提高口语的关键。";

        if (words == 0) {
            pron = 0; flu = 0; gram = 0; voc = 0; overall = 0;
            suggestion = "未检测到语音内容，请确保麦克风正常工作并再次尝试。";
        } else if (words < 5) {
            pron = 40; flu = 45; gram = 50; voc = 40; overall = 45;
            suggestion = "说话内容过短，建议尝试说更长的句子来练习口语。";
        } else if (wpm < 60) {
            pron = 70; flu = 55; gram = 65; voc = 60; overall = 62;
            suggestion = "语速偏慢，建议加强流利度练习，多朗读英文材料。";
        } else if (wpm <= 130) {
            pron = 80; flu = 82; gram = 75; voc = 72; overall = 78;
            suggestion = "语速适中，表达流畅。建议继续扩大词汇量，尝试更复杂的话题。";
        } else {
            pron = 75; flu = 68; gram = 70; voc = 65; overall = 70;
            suggestion = "语速偏快，注意保持发音清晰度，适当放慢语速有助于提高准确性。";
        }

        Map<String, Object> result = new HashMap<>();
        result.put("pronunciation", pron);
        result.put("fluency", flu);
        result.put("grammar", gram);
        result.put("vocabulary", voc);
        result.put("overallScore", overall);
        result.put("suggestion", suggestion);
        return result;
    }
}
