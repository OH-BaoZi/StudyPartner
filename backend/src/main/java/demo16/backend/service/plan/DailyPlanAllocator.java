package demo16.backend.service.plan;

import com.alibaba.fastjson2.JSON;
import demo16.backend.entity.StudentProfile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

/** 模型提供训练内容，服务端保证今日覆盖范围和按最新画像分配的训练量。 */
@Component
public class DailyPlanAllocator {
    private static final List<String> TYPES = List.of("VOCABULARY", "GRAMMAR", "READING", "LISTENING", "WRITING", "SPEAKING");
    private static final List<String> LABELS = List.of("词汇", "语法", "阅读", "听力", "写作", "口语");
    private static final List<String> DAYS = List.of("周一", "周二", "周三", "周四", "周五", "周六", "周日");

    public record Allocation(String type, String label, String level, boolean extra, int duration) {}

    public List<Allocation> allocations(StudentProfile profile) {
        Integer[] scores = {profile.getVocabularyScore(), profile.getGrammarScore(), profile.getReadingScore(),
                profile.getListeningScore(), profile.getWritingScore(), profile.getSpeakingScore()};
        double average = Arrays.stream(scores).filter(Objects::nonNull).mapToInt(Integer::intValue).average().orElse(0);
        List<Allocation> result = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        for (int i = 0; i < TYPES.size(); i++) {
            Integer score = scores[i];
            // 百分制低于60分或明显低于本人均值时加练；80分以上或明显领先时减量。
            boolean weak = score != null && (score < 60 || (score < 80 && score <= average - 10));
            boolean strong = score != null && !weak && (score >= 80 || (score >= 60 && score >= average + 10));
            String level = score == null ? "未评估" : weak ? "薄弱加练" : strong ? "优势保持" : "常规巩固";
            result.add(new Allocation(TYPES.get(i), LABELS.get(i), level, false, 1));
            weights.add(strong ? 1 : 3);
            if (weak) {
                result.add(new Allocation(TYPES.get(i), LABELS.get(i), level, true, 1));
                weights.add(2);
            }
        }
        int requested = profile.getDailyMinutes() == null || profile.getDailyMinutes() <= 0 ? 90 : profile.getDailyMinutes();
        int budget = Math.max(result.size(), Math.min(requested, 1440));
        // 每项至少1分钟；按权重分配剩余时间，始终满足单项1至240分钟的业务约束。
        for (int minute = result.size(); minute < budget; minute++) {
            int chosen = -1;
            for (int i = 0; i < result.size(); i++) {
                if (result.get(i).duration() >= 240) continue;
                if (chosen < 0 || (result.get(i).duration() + 1.0) / weights.get(i)
                        < (result.get(chosen).duration() + 1.0) / weights.get(chosen)) chosen = i;
            }
            Allocation task = result.get(chosen);
            result.set(chosen, new Allocation(task.type(), task.label(), task.level(), task.extra(), task.duration() + 1));
        }
        return result;
    }

    public String promptRequirements(StudentProfile profile, LocalDate today) {
        StringBuilder text = new StringBuilder("【今日训练分配（必须遵守）】\n");
        text.append("今天是 ").append(today).append("（").append(day(today)).append("），属于计划第1周。\n");
        text.append("今天必须覆盖词汇、语法、阅读、听力、写作、口语六个维度；优势项缩短，薄弱项增加一项不同内容的加练，各项任务数和时长无需一致。\n");
        text.append("未评估的能力安排基础训练，不视为0分或薄弱项。按以下分配生成今天的任务，其他日期按计划周期安排：\n");
        for (Allocation task : allocations(profile)) {
            text.append("- ").append(task.type()).append("：").append(task.level())
                    .append(task.extra() ? "（额外一项）" : "（基础一项）")
                    .append("，").append(task.duration()).append("分钟\n");
        }
        return text.toString();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> allocateToday(Map<String, Object> candidate, StudentProfile profile, LocalDate today) {
        // 不修改模型原始结果或调用方传入的不可变集合。
        Map<String, Object> plan = JSON.parseObject(JSON.toJSONString(candidate));
        List<Map<String, Object>> weeks = (List<Map<String, Object>>) plan.get("weeklyPlans");
        Map<String, Object> first = weeks.stream().filter(week -> ((Number) week.get("week")).intValue() == 1)
                .findFirst().orElse(null);
        if (first == null) {
            first = new LinkedHashMap<>();
            first.put("week", 1);
            first.put("tasks", new ArrayList<>());
            weeks.add(0, first);
        }
        List<Map<String, Object>> tasks = (List<Map<String, Object>>) first.get("tasks");
        Map<String, Deque<Map<String, Object>>> available = new HashMap<>();
        for (Map<String, Object> task : tasks) {
            if (!isToday(task.get("day"), today)) continue;
            String type = Objects.toString(task.get("type"), "");
            if ("TRANSLATION".equals(type)) type = "WRITING";
            available.computeIfAbsent(type, key -> new ArrayDeque<>()).add(task);
        }
        tasks.removeIf(task -> isToday(task.get("day"), today));
        for (Allocation allocation : allocations(profile)) {
            Deque<Map<String, Object>> choices = available.get(allocation.type());
            Map<String, Object> task = choices == null || choices.isEmpty()
                    ? new LinkedHashMap<>() : new LinkedHashMap<>(choices.removeFirst());
            task.put("day", day(today));
            task.putIfAbsent("type", allocation.type());
            if (task.get("detail") == null && task.get("taskTitle") == null)
                task.put("detail", defaultDetail(allocation));
            task.put("duration", allocation.duration());
            tasks.add(task);
        }
        return plan;
    }

    private String defaultDetail(Allocation task) {
        String content = switch (task.type()) {
            case "VOCABULARY" -> task.extra() ? "易混词辨析与词汇运用加练" : "核心词汇词义与例句";
            case "GRAMMAR" -> task.extra() ? "时态与从句变式加练" : "基础句式与时态应用";
            case "READING" -> task.extra() ? "短文推断与主旨概括加练" : "短文阅读与信息定位";
            case "LISTENING" -> task.extra() ? "短文关键信息复听加练" : "短文精听与信息理解";
            case "WRITING" -> task.extra() ? "短段句式改写加练" : "短段写作与篇章组织";
            case "SPEAKING" -> task.extra() ? "短文转述与话题表达加练" : "短文朗读与转写文本表达";
            default -> throw new IllegalArgumentException("未知训练维度");
        };
        return "完成" + task.label() + "训练（" + content + "）";
    }

    private boolean isToday(Object value, LocalDate today) {
        return day(today).equals(value) || (today.getDayOfWeek().getValue() == 7 && "周天".equals(value));
    }

    private String day(LocalDate date) {
        return DAYS.get(date.getDayOfWeek().getValue() - 1);
    }
}
