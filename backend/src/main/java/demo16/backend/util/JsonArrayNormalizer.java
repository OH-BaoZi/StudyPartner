package demo16.backend.util;

import com.alibaba.fastjson2.JSON;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Converts AI/user values into valid JSON arrays for MySQL JSON columns. */
public final class JsonArrayNormalizer {

    private JsonArrayNormalizer() {
    }

    public static String normalize(Object value) {
        if (value == null) {
            return "[]";
        }
        if (value instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty()) {
                return "[]";
            }
            try {
                Object parsed = JSON.parse(trimmed);
                if (parsed instanceof Collection<?>) {
                    return JSON.toJSONString(parsed);
                }
            } catch (Exception ignored) {
                // Plain text is handled as one array item below.
            }
            return JSON.toJSONString(List.of(trimmed));
        }
        if (value instanceof Collection<?>) {
            return JSON.toJSONString(value);
        }
        if (value.getClass().isArray()) {
            List<Object> items = new ArrayList<>();
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                items.add(Array.get(value, i));
            }
            return JSON.toJSONString(items);
        }
        return JSON.toJSONString(List.of(value));
    }
}
