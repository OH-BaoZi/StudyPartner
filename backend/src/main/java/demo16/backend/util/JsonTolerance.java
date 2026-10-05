package demo16.backend.util;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;

/**
 * LLM 返回 JSON 的容错解析（纯函数）。
 *
 * <p>模型经常把 JSON 包在 ```json 围栏里、或前后带解释文字。
 * 这里统一做围栏剥离 + 宽松解析，解析失败返回 null 而不是抛异常，
 * 由调用方走「把原文交回模型自行纠正」的降级路径。
 */
@Slf4j
public final class JsonTolerance {

    private JsonTolerance() {
    }

    /** 剥离 markdown 代码围栏（```json ... ```）并 trim */
    public static String stripFences(String content) {
        if (content == null) {
            return "";
        }
        return content.replaceAll("(?s)```json\\s*", "")
                .replaceAll("(?s)```\\s*", "")
                .trim();
    }

    /** 宽松解析 JSON 对象；失败返回 null */
    public static JSONObject tryParseObject(String content) {
        String cleaned = stripFences(content);
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return JSON.parseObject(cleaned);
        } catch (Exception e) {
            log.debug("JSON 对象解析失败：{}", e.getMessage());
            return null;
        }
    }

    /** 宽松解析 JSON 数组；失败返回 null */
    public static JSONArray tryParseArray(String content) {
        String cleaned = stripFences(content);
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return JSON.parseArray(cleaned);
        } catch (Exception e) {
            log.debug("JSON 数组解析失败：{}", e.getMessage());
            return null;
        }
    }
}
