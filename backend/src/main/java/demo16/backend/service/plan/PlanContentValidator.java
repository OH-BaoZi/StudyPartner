package demo16.backend.service.plan;

import org.springframework.stereotype.Component;
import java.util.*;

/** 在停用原计划前校验候选；模型和浏览器均不能写入流程/推荐依据。 */
@Component
public class PlanContentValidator {
    private static final Set<String> CATEGORIES = Set.of("vocab", "listen", "speak", "read", "grammar", "write");

    public void validate(Map<String, Object> data) {
        if (data == null || data.isEmpty()) throw new IllegalArgumentException("计划内容不能为空");
        if (List.of("schedule", "weeklyPlans", "tasks").stream().filter(data::containsKey).count() > 1)
            throw new IllegalArgumentException("计划只能使用一种任务结构");
        if (data.containsKey("schedule")) {
            List<?> tasks = list(data.get("schedule"), 100);
            for (Object task : tasks) {
                Map<?, ?> t = task(task);
                if (!(t.get("time") instanceof String time) || !time.matches("(?:[01]\\d|2[0-3]):[0-5]\\d")) throw new IllegalArgumentException("任务时间必须为有效的HH:mm");
                if (!CATEGORIES.contains(t.get("category"))) throw new IllegalArgumentException("任务类型无效");
                text(t.get("moduleId"), 128, "任务模块"); text(t.get("name"), 500, "任务名称");
                duration(t.get("duration"));
            }
            return;
        }
        if (data.containsKey("weeklyPlans")) {
            Set<Integer> weeks = new HashSet<>();
            for (Object item : list(data.get("weeklyPlans"), 52)) {
                Map<?, ?> week = task(item); int number = integer(week.get("week"), 1, 52, "计划周次");
                if (!weeks.add(number)) throw new IllegalArgumentException("计划周次重复");
                for (Object value : list(week.get("tasks"), 100)) {
                    Map<?, ?> t = task(value);
                    if (!Set.of("周一","周二","周三","周四","周五","周六","周日","周天").contains(t.get("day"))) throw new IllegalArgumentException("任务星期无效");
                    validateTask(t);
                }
            }
            return;
        }
        for (Object t : list(data.get("tasks"), 100)) validateTask(task(t));
    }

    private void validateTask(Map<?, ?> t) {
        if (!Set.of("VOCABULARY","LISTENING","SPEAKING","READING","GRAMMAR","WRITING","TRANSLATION").contains(t.get("type"))) throw new IllegalArgumentException("任务类型无效");
        text(t.get("detail") != null ? t.get("detail") : t.get("taskTitle"), 500, "任务描述");
        duration(t.get("duration"));
    }
    private void duration(Object value) { integer(value, 1, 240, "任务时长（1至240分钟）"); }
    private int integer(Object value, int min, int max, String label) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() != n.intValue() || n.intValue() < min || n.intValue() > max)
            throw new IllegalArgumentException(label + "无效");
        return n.intValue();
    }
    private void text(Object value, int max, String label) {
        if (!(value instanceof String s) || s.isBlank() || s.length() > max) throw new IllegalArgumentException(label + "无效");
    }
    private List<?> list(Object value, int max) {
        if (!(value instanceof List<?> values) || values.isEmpty() || values.size() > max) throw new IllegalArgumentException("计划任务列表为空或过长");
        return values;
    }
    private Map<?, ?> task(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException("任务格式无效");
        return map;
    }
}
