package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.ExamTypeUtil;
import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.AI.AIService;
import demo16.backend.ai.metrics.AiGenerationMetricsService;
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
    @Autowired(required = false)
    private AiGenerationMetricsService generationMetrics;

    @Override
    public TaskResultDTO prepare(PlanTask task, StudentProfile profile) {
        var trace = AiGenerationMetricsService.begin(generationMetrics, "practice.speaking_material");
        try {
            TaskResultDTO result = trace.phase("generate_material", () -> prepareInternal(task, profile));
            trace.success();
            return result;
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    private TaskResultDTO prepareInternal(PlanTask task, StudentProfile profile) {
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
            result.setInstruction("请朗读以下英文短文，完成录音后AI 仅根据转写文本反馈语法、词汇和表达组织");
        } else {
            // 话题讨论模式：生成口语话题
            Map<String, Object> topicData = generateTopicWithProfile(taskTitle, profile);
            result.setMaterial(topicData.get("topic"));
            result.setInstruction("请根据以下话题进行口语练习，完成录音后AI 仅根据转写文本反馈语法、词汇和表达组织");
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

        // 计划任务和自由练习共用文本评价；服务不可用时保留任务供重试。
        Map<String, Object> evaluation = evaluateByAI(task, transcript);
        if (Boolean.TRUE.equals(evaluation.get("degraded"))) {
            throw new IllegalStateException("文本评价服务暂时不可用，请保留回答并稍后重试");
        }
        Map<String, Object> result = new HashMap<>(evaluation);
        result.put("score", evaluation.get("overallScore"));
        result.put("correctCount", null);
        result.put("totalCount", null);
        result.put("weakPoints", "[]");
        result.put("aiFeedback", evaluation.get("suggestion"));
        return result;
    }

    /**
     * 对外暴露的方法：根据话题生成口语题目（供自由模式使用）
     */
    public String generateTopic(String category) {
        var trace = AiGenerationMetricsService.begin(generationMetrics, "practice.speaking_topic");
        try {
            String result = trace.phase("generate_topic", () -> generateTopicInternal(category));
            trace.success();
            return result;
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    private String generateTopicInternal(String category) {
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
        throw new IllegalStateException("口语题目生成暂不可用，请保留当前内容后重试");
    }

    /**
     * 结合学生学情和任务名称，智能生成口语题目
     */
    public Map<String, Object> generateTopicWithProfile(String taskTitle, StudentProfile profile) {
        var trace = AiGenerationMetricsService.begin(generationMetrics, "practice.speaking_topic");
        try {
            Map<String, Object> result = trace.phase("generate_and_validate", () ->
                    generateTopicWithProfileInternal(taskTitle, profile));
            trace.success();
            return result;
        } catch (RuntimeException e) {
            trace.failure(e);
            throw e;
        } finally {
            trace.close();
        }
    }

    private Map<String, Object> generateTopicWithProfileInternal(String taskTitle, StudentProfile profile) {
        String mode = LearningTaskMode.resolve("SPEAKING", taskTitle);
        if ("READ_ALOUD".equals(mode)) {
            PlanTask task = new PlanTask(); task.setTaskTitle(taskTitle);
            return Map.of("topic", generateReadingPassage(task, profile), "translation", "请朗读并核对转写文本，评价只依据文本。", "mode", mode);
        }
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
        throw new IllegalStateException("口语题目生成暂不可用，请保留当前内容后重试");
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
        if (transcript == null || transcript.isBlank()) throw new IllegalArgumentException("请先输入或转写英文回答");
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是英语表达老师。仅有转写文本，无法评价发音、语调、停顿或声学流利度。请只评价文本表达。\n\n");
        prompt.append("【话题】").append(topic != null ? topic : "未指定").append("\n");
        prompt.append("【录音时长】").append(durationSeconds != null ? durationSeconds + "秒" : "未知").append("\n");
        prompt.append("【学生口语转写文本】\n").append(transcript != null && !transcript.trim().isEmpty() ? transcript : "(无语音内容)").append("\n\n");

        prompt.append("【评分维度与输出格式（严格JSON）】\n");
        prompt.append("{\n");
        prompt.append("  \"pronunciation\": null,\n");
        prompt.append("  \"fluency\": 0-100整数（文本连贯性，只考察衔接和组织，不能评价声音）,\n");
        prompt.append("  \"grammar\": 0-100整数（语法正确性，考虑时态、句式、用词）,\n");
        prompt.append("  \"vocabulary\": 0-100整数（词汇丰富度，考虑用词多样性）,\n");
        prompt.append("  \"overallScore\": 0-100整数（文本表达评分，不含发音）,\n");
        prompt.append("  \"suggestion\": \"详细中文建议（80-200字），指出优缺点并给出改进方向\"\n");
        prompt.append("}\n");

        try {
            Map<String, Object> aiResult = aiService.callChatAPI(prompt.toString());
            if (aiResult != null && Boolean.TRUE.equals(aiResult.get("success"))) {
                Map<String, Object> parsed = parseSpeakingEvaluation((String) aiResult.get("content"));
                if (parsed != null) return parsed;
            }
        } catch (demo16.backend.common.StreamCancelledException e) {
            throw e;
        } catch (Exception e) {
            log.warn("文本评价不可用: {}", e.getClass().getSimpleName());
        }
        return getFallbackSpeakingEvaluation();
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
        prompt.append("2. 内容连贯有意义，必须是完整短文，至少八十个英文单词和三个完整句子，不能返回提问、练习要求或话题提示\n");
        prompt.append("3. 包含多种语音现象（连读、重音、语调变化）\n");
        prompt.append("4. 只返回短文文本，不要任何额外说明或标题\n");

        try {
            Map<String, Object> resp = aiService.callChatAPI(prompt.toString());
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                String content = resp.get("content").toString().trim();
                if (content.split("\\s+").length >= 80 && content.split("[.!?]+").length >= 3
                        && !content.contains("?") && !content.contains("？")) return content;
            }
        } catch (Exception e) {
            log.warn("AI 生成朗读短文失败: {}", e.getMessage());
        }
        throw new IllegalStateException("朗读短文生成未通过完整性检查，请重新生成");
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
            result.put("pronunciation", null);
            result.put("assessmentScope", "TRANSCRIPT_ONLY");
            for (String field : List.of("fluency", "grammar", "vocabulary", "overallScore")) {
                Object value = obj.get(field);
                if (!(value instanceof Number number) || number.doubleValue() < 0 || number.doubleValue() > 100
                        || number.doubleValue() != number.intValue()) return null;
                result.put(field, number.intValue());
            }
            String suggestion = obj.getString("suggestion");
            if (suggestion == null || suggestion.isBlank()) return null;
            result.put("suggestion", suggestion);
            return result;
        } catch (Exception e) {
            log.error("解析AI口语评估失败: {}", e.getMessage());
            return null;
        }
    }

    private Map<String, Object> getFallbackSpeakingEvaluation() {
        Map<String, Object> result = new HashMap<>();
        result.put("assessmentScope", "TRANSCRIPT_ONLY");
        result.put("degraded", true);
        for (String field : List.of("pronunciation", "fluency", "grammar", "vocabulary", "overallScore")) result.put(field, null);
        result.put("suggestion", "文本评价服务暂时不可用，已保留你的回答，可稍后重试；没有生成评分。");
        return result;
    }
}
