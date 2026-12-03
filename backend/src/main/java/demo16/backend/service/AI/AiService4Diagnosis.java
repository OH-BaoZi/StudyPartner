package demo16.backend.service.AI;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.DiagnosisState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Slf4j
@Service
public class AiService4Diagnosis {

    @Autowired
    @Qualifier("aiWebClient")
    private WebClient webClient;

    @Value("${ai.deepseek.model}")
    private String model;

    @Value("${ai.deepseek.learning-diagnosis-thinking-enabled:true}")
    private boolean learningDiagnosisThinkingEnabled = true;

    @Autowired
    private AIService aiService;

    //字段提取：把用户输入转成结构化JSON,用于实现引导式提问学情
    public Map<String, Object> extractDiagnosisFields(DiagnosisState currentState, String Input) {

        StringBuilder prompt = new StringBuilder();

        //角色确认
        prompt.append("你是一个英语学习诊断信息提取助手");
        //问题背景
        prompt.append("当前正在询问的字段是：").append(currentState.name()).append("\n");

        prompt.append("用户输入：").append(Input).append("\n");
        prompt.append("【任务】根据当前状态，从用户输入中提取相关信息，严格按JSON返回。\n");
        prompt.append("【规则】\n");
        prompt.append("六项能力分数中，用户未提及或明确表示不知道、不清楚、没有概念、不想提供的维度必须填null或省略，不得填0，也不得为补齐六维推测分数。只有用户明确给出该项0分时才填0。再次诊断时，未提及的能力不做修改。\n");
        prompt.append("除六项能力分数外，其他数值字段在用户明确表示不知道、不清楚、没有概念或不想提供时填0。\n");
        prompt.append("尽量理解用户口语化表达，如[六级] => CET6，[四级] => CET4，[小学] => PRIMARY，[初中/中考] => JUNIOR，[高中/高考] => SENIOR\n");
        prompt.append("数字类型用int，日期以YYYY-MM-DD\n");
        prompt.append("如果用户明确给出整体平均分或试卷平均分（如「平均60分」「试卷平均考70分」「整体大概65」），把 averageScore 填为该分值，服务端用它补齐本次未提供的分项，用户明确给出的分项分数优先。不得将某一项能力的分数当作整体平均分\n\n");
        prompt.append("【返回JSON】\n");
        prompt.append("{\n");
        prompt.append("  \"success\": true|false,\n");
        prompt.append("  \"extracted\": {\n");
        prompt.append("    \"examType\": \"PRIMARY|JUNIOR|SENIOR|CET4|CET6|IELTS|TOEFL 或 null\",\n");
        prompt.append("    \"targetScore\": 数字或 null,\n");
        prompt.append("    \"deadline\": \"YYYY-MM-DD 或 null\",\n");
        prompt.append("    \"averageScore\": 0-100 或 null,\n");
        prompt.append("    \"vocabularyCount\": 数字或 null,\n");
        prompt.append("    \"vocabularyScore\": 0-100 或 null,\n");
        prompt.append("    \"grammarScore\": 0-100 或 null,\n");
        prompt.append("    \"readingScore\": 0-100 或 null,\n");
        prompt.append("    \"listeningScore\": 0-100 或 null,\n");
        prompt.append("    \"writingScore\": 0-100 或 null,\n");
        prompt.append("    \"speakingScore\": 0-100 或 null,\n");
        prompt.append("    \"weaknesses\": [\"...\"] 或 null,\n");
        prompt.append("    \"strengths\": [\"...\"] 或 null,\n");
        prompt.append("    \"dailyMinutes\": 数字或 null,\n");
        prompt.append("    \"weeklyDays\": 数字或 null\n");
        prompt.append("  },\n");
        prompt.append("  \"userReply\": \"对用户友好的简短确认（如'好的，您要考六级，目标600分'）\"\n");
        prompt.append("}\n");

        Map<String, Object> result = callDSAPI(prompt.toString());
        expandAverageScore(result);
        normalizeUnknownFields(currentState, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    private void normalizeUnknownFields(DiagnosisState state, Map<String, Object> result) {
        if (result == null || !(result.get("extracted") instanceof Map)) return;
        Map<String, Object> extracted = (Map<String, Object>) result.get("extracted");
        switch (state) {
            case ASK_TARGET_SCORE -> putZeroIfMissing(extracted, "targetScore");
            case ASK_CURRENT_LEVEL -> {
                putZeroIfMissing(extracted, "vocabularyCount");
            }
            case ASK_DAILY_TIME -> {
                putZeroIfMissing(extracted, "dailyMinutes");
                putZeroIfMissing(extracted, "weeklyDays");
            }
            default -> { }
        }
    }

    private void putZeroIfMissing(Map<String, Object> values, String key) {
        Object value = values.get(key);
        if (value == null || value.toString().isBlank()
                || "不知道".equals(value) || "不清楚".equals(value)) {
            values.put(key, 0);
        }
    }

    // 平均分展开：用户只给整体平均分时，填充到各分项缺失的分数
    private void expandAverageScore(Map<String, Object> result) {
        try {
            Object extractedObj = result.get("extracted");
            if (!(extractedObj instanceof Map)) return;
            Map<String, Object> extracted = (Map<String, Object>) extractedObj;
            Integer avg = toInt(extracted.get("averageScore"));
            if (avg == null) return;
            String[] keys = {"vocabularyScore", "grammarScore", "readingScore", "listeningScore", "writingScore", "speakingScore"};
            for (String k : keys) {
                if (extracted.get(k) == null) {
                    extracted.put(k, avg);
                }
            }
            extracted.remove("averageScore");
        } catch (Exception e) {
            log.warn("平均分展开失败：{}", e.getMessage());
        }
    }

    private Integer toInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(o.toString()); } catch (Exception e) { return null; }
    }

    //根据状态生成下一个问题
    public String buildDiagnosisQuestion(DiagnosisState state,Map<String,Object> collected){
        switch (state){
            case INIT:
            case ASK_EXAM_TYPE:
                return "👋 欢迎使用包你学会智能学伴！\n请告诉我，您要备考哪种英语考试？\n(小学英语 / 初中英语 / 高中英语 / CET4 / CET6 / IELTS / TOEFL)";
            case ASK_TARGET_SCORE:
                return "好的，那您的目标分数是多少分？";
            case ASK_DEADLINE:
                return "您计划什么时候参加考试？（如：2026-12-01 或 3个月后）";
            case ASK_CURRENT_LEVEL:
                return "现在请告诉我您当前的英语水平，可以从这几个方面描述：\n- 词汇量大概多少？\n- 听力/阅读/写作/口语/语法，各项大概什么水平？(0-100分)\n（不知道可以只说您最有把握的几项；再次诊断时，未提及的能力不做修改）";
            case ASK_WEAKNESSES:
                return "您觉得自己最薄弱的方面是什么？\n（可多选：听力、口语、阅读、写作、语法、词汇）";
            case ASK_DAILY_TIME:
                return "您每天大概能抽出多少分钟学习？每周能学几天？";
            case CONFIRM:
                return buildConfirmMessage(collected);
            default:
                return "请继续。";
        }
    }

    private String buildConfirmMessage(Map<String, Object> collected) {
        StringBuilder sb = new StringBuilder();
        sb.append("请确认以下诊断信息：\n\n");
        if (collected.get("examType") != null) sb.append("- 考试类型：").append(collected.get("examType")).append("\n");
        if (collected.get("targetScore") != null) sb.append("- 目标分数：").append(collected.get("targetScore")).append("\n");
        if (collected.get("deadline") != null) sb.append("- 截止日期：").append(collected.get("deadline")).append("\n");
        if (collected.get("vocabularyCount") != null) sb.append("- 词汇量：").append(collected.get("vocabularyCount")).append("\n");
        if (collected.get("vocabularyScore") != null) sb.append("- 词汇：").append(collected.get("vocabularyScore")).append("分\n");
        if (collected.get("listeningScore") != null) sb.append("- 听力：").append(collected.get("listeningScore")).append("分\n");
        if (collected.get("readingScore") != null) sb.append("- 阅读：").append(collected.get("readingScore")).append("分\n");
        if (collected.get("grammarScore") != null) sb.append("- 语法：").append(collected.get("grammarScore")).append("分\n");
        if (collected.get("writingScore") != null) sb.append("- 写作：").append(collected.get("writingScore")).append("分\n");
        if (collected.get("speakingScore") != null) sb.append("- 口语：").append(collected.get("speakingScore")).append("分\n");
        if (collected.get("weaknesses") != null) sb.append("- 薄弱项：").append(collected.get("weaknesses")).append("\n");
        if (collected.get("dailyMinutes") != null) sb.append("- 每日学习：").append(collected.get("dailyMinutes")).append("分钟\n");
        if (collected.get("weeklyDays") != null) sb.append("- 每周学习：").append(collected.get("weeklyDays")).append("天\n");
        sb.append("\n再次诊断时，未提及的能力不做修改。\n确认无误请回复「确认」或「OK」，需要修改请直接告诉我。");
        return sb.toString();
    }

    //调用 DeepSeek API
    private Map<String, Object> callDSAPI(String prompt) {
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);
            requestBody.put("messages", List.of(
                    Map.of("role", "system", "content", "你是一位专业的英语学习诊断专家。请先在内部逐步分析字段和约束，再输出结果；不要输出详细思维链，只输出要求的JSON。"),
                    Map.of("role", "user", "content", prompt)
            ));
            requestBody.put("temperature", 0.7);
            requestBody.put("thinking", Map.of("type", learningDiagnosisThinkingEnabled ? "enabled" : "disabled"));
            requestBody.put("response_format", Map.of("type", "json_object"));

            log.info("调用 DeepSeek API，模型：{}", model);

            String response = webClient.post()
                    .uri("/v1/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            log.info("DeepSeek API 响应成功");

            JSONObject jsonResponse = JSON.parseObject(response);
            String content = jsonResponse
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");

            return extractJSON(content);

        } catch (Exception e) {
            log.error("DeepSeek API 调用失败：{}", e.getMessage(), e);
            return getDefaultResult();
        }
    }

    //解析 JSON 响应
    private Map<String, Object> extractJSON(String content) {
        try {
            content = content.replace("```json", "").replace("```", "").trim();
            return JSON.parseObject(content, Map.class);
        } catch (Exception e) {
            log.error("JSON 解析失败：{}", e.getMessage());
            return getDefaultResult();
        }
    }

    //默认返回结果
    private Map<String, Object> getDefaultResult() {
        Map<String, Object> result = new HashMap<>();
        result.put("success", false);
        result.put("vocabularyScore", 50);
        result.put("grammarScore", 50);
        result.put("readingScore", 50);
        result.put("listeningScore", 50);
        result.put("writingScore", 50);
        result.put("speakingScore", 50);
        result.put("weaknesses", List.of("暂无分析结果"));
        result.put("strengths", List.of("暂无分析结果"));
        return result;
    }
}
