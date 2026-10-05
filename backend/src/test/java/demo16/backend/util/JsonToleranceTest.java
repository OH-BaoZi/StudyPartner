package demo16.backend.util;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LLM 返回 JSON 容错解析单测。
 * 模型常见输出形态：干净 JSON / ```json 围栏包裹 / 带解释文字 / 纯垃圾。
 */
class JsonToleranceTest {

    @Test
    @DisplayName("干净 JSON 直接解析")
    void cleanObject() {
        JSONObject obj = JsonTolerance.tryParseObject("{\"isCorrect\":true,\"score\":80}");
        assertEquals(Boolean.TRUE, obj.getBoolean("isCorrect"));
        assertEquals(80, obj.getIntValue("score"));
    }

    @Test
    @DisplayName("```json 围栏包裹可解析")
    void fencedObject() {
        String raw = "```json\n{\"isCorrect\": false, \"errorType\": \"时态误用\"}\n```";
        JSONObject obj = JsonTolerance.tryParseObject(raw);
        assertEquals(Boolean.FALSE, obj.getBoolean("isCorrect"));
        assertEquals("时态误用", obj.getString("errorType"));
    }

    @Test
    @DisplayName("无语言标记的 ``` 围栏也可解析")
    void plainFence() {
        String raw = "```\n[{\"stem\":\"If I were you\"}]\n```";
        JSONArray arr = JsonTolerance.tryParseArray(raw);
        assertEquals(1, arr.size());
        assertEquals("If I were you", arr.getJSONObject(0).getString("stem"));
    }

    @Test
    @DisplayName("带前后解释文字的对象解析失败返回 null（由调用方降级）")
    void textWrappedFailsSafe() {
        assertNull(JsonTolerance.tryParseObject("好的，以下是批改结果：\n{\"isCorrect\":true}\n希望有帮助"));
    }

    @Test
    @DisplayName("垃圾输入/空输入返回 null 而不抛异常")
    void garbageReturnsNull() {
        assertNull(JsonTolerance.tryParseObject("这不是JSON"));
        assertNull(JsonTolerance.tryParseObject(""));
        assertNull(JsonTolerance.tryParseObject(null));
        assertNull(JsonTolerance.tryParseArray("random text"));
    }

    @Test
    @DisplayName("stripFences 只剥围栏不碰内容")
    void stripFencesOnly() {
        assertEquals("{\"a\":1}", JsonTolerance.stripFences("```json\n{\"a\":1}\n```"));
        assertEquals("{\"a\":1}", JsonTolerance.stripFences("{\"a\":1}"));
        assertEquals("", JsonTolerance.stripFences(null));
    }

    @Test
    @DisplayName("数组内容含中文与嵌套结构可正常解析")
    void arrayWithNestedContent() {
        String raw = "[{\"stem\":\"选C\",\"options\":[\"A. am\",\"B. were\"],\"knowledgePoint\":\"虚拟语气\"}]";
        JSONArray arr = JsonTolerance.tryParseArray(raw);
        JSONObject first = arr.getJSONObject(0);
        assertEquals("虚拟语气", first.getString("knowledgePoint"));
        assertEquals(2, first.getJSONArray("options").size());
        assertTrue(first.containsKey("stem"));
    }
}
