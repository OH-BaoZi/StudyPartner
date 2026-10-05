package demo16.backend.ai.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.util.JsonTolerance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 智谱视觉模型客户端（glm-4.6v-flash），用于「拍照录错题」的题目识别。
 *
 * <p>输入图片 base64，输出结构化草稿 JSON：
 * {stem, options[], correctAnswer, knowledgePoint, difficulty, analysis}，
 * 看不清/不确定的字段为 null——防幻觉约束写进了 prompt，调用方再让用户确认后入库。
 * 视觉模型不参与对话主链路，独立于 AiModelClient 体系。
 */
@Slf4j
@Component
public class GlmVisionClient {

    private static final String RECOGNIZE_PROMPT = """
            你是英语题目识别助手。请从图片中提取英语题目，严格只返回 JSON 对象，不要任何解释文字，格式：
            {"stem":"题干原文（含完整句子）","options":["A. 选项原文","B. 选项原文","C. 选项原文","D. 选项原文"],"correctAnswer":"正确答案字母或答案原文","knowledgePoint":"考查的知识点名称","difficulty":1到5的整数,"analysis":"解析（仅当图中可见时填写）"}
            要求：
            1. 只依据图片中实际可见的内容，看不清或不确定的字段一律填 null，严禁编造或猜测；
            2. options 按图中原文逐项提取，非选择题填 null；
            3. correctAnswer 仅当图中可见（如已批改的勾叉/标准答案）时填写，否则 null；
            4. 图片中没有英语题目时返回 {"stem": null}。
            """;

    private final WebClient visionWebClient;

    @Value("${ai.vision.model:glm-4.6v-flash}")
    private String model;

    @Value("${ai.vision.timeout-seconds:60}")
    private long timeoutSeconds;

    public GlmVisionClient(@Qualifier("visionWebClient") WebClient visionWebClient) {
        this.visionWebClient = visionWebClient;
    }

    /**
     * 识别图片中的题目。
     *
     * @param imageBase64 不含 data: 前缀的纯 base64
     * @param mimeType    image/jpeg / image/png 等
     * @return 识别草稿；各字段可能为 null；识别失败抛异常由调用方兜底
     */
    public JSONObject recognizeQuestion(String imageBase64, String mimeType) {
        Map<String, Object> imageUrl = new LinkedHashMap<>();
        imageUrl.put("url", "data:" + (mimeType == null ? "image/jpeg" : mimeType)
                + ";base64," + imageBase64);
        Map<String, Object> imagePart = new LinkedHashMap<>();
        imagePart.put("type", "image_url");
        imagePart.put("image_url", imageUrl);
        Map<String, Object> textPart = new LinkedHashMap<>();
        textPart.put("type", "text");
        textPart.put("text", RECOGNIZE_PROMPT);

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", List.of(imagePart, textPart));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("messages", List.of(message));

        String raw = visionWebClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .block();

        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("视觉模型返回为空");
        }
        JSONObject resp = JSON.parseObject(raw);
        JSONArray choices = resp == null ? null : resp.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            throw new IllegalStateException("视觉模型返回缺少 choices");
        }
        String content = choices.getJSONObject(0)
                .getJSONObject("message")
                .getString("content");
        JSONObject draft = JsonTolerance.tryParseObject(content);
        if (draft == null || draft.getString("stem") == null || draft.getString("stem").isBlank()) {
            throw new IllegalStateException("未能从图片中识别出题目，请拍得更清晰一些");
        }
        return draft;
    }
}
