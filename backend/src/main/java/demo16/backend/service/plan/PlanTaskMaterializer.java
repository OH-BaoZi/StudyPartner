package demo16.backend.service.plan;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.LearningPlan;
import demo16.backend.entity.PlanTask;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.mapper.StudentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** JSON 是计划内容，plan_task 是执行事实；修订只调整未开始任务，保留历史记录。 */
@Service
@RequiredArgsConstructor
public class PlanTaskMaterializer {
    private final PlanTaskMapper tasks;
    private final LearningPlanMapper plans;
    private final StudentMapper students;
    private final LearningRecordMapper records;
    private static final Map<String, String> TYPES = Map.of("vocab", "VOCABULARY", "listen", "LISTENING",
            "speak", "SPEAKING", "read", "READING", "grammar", "GRAMMAR", "write", "WRITING");

    public List<PlanTask> expand(LearningPlan plan) {
        JSONObject data = JSON.parseObject(plan.getPlanJson());
        LocalDate start = plan.getStartDate() == null ? LocalDate.now() : plan.getStartDate();
        LocalDate end = plan.getEndDate() == null ? start.plusDays(29) : plan.getEndDate();
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 366) throw new IllegalArgumentException("计划日期范围须为一年以内");
        LocalDate monday = start.minusDays(start.getDayOfWeek().getValue()-1);
        List<PlanTask> result = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            int week = (int) ChronoUnit.WEEKS.between(monday, date.minusDays(date.getDayOfWeek().getValue()-1)) + 1;
            List<JSONObject> dayTasks = new ArrayList<>();
            if (data.getJSONArray("schedule") != null) dayTasks.addAll(data.getJSONArray("schedule").toJavaList(JSONObject.class));
            else if (data.getJSONArray("weeklyPlans") != null) {
                for (JSONObject w : data.getJSONArray("weeklyPlans").toJavaList(JSONObject.class)) {
                    if (w.getIntValue("week") != week) continue;
                    for (JSONObject t : w.getJSONArray("tasks").toJavaList(JSONObject.class))
                        if (weekday(t.getString("day")) == date.getDayOfWeek().getValue()) dayTasks.add(t);
                }
            } else if (data.getJSONArray("tasks") != null) dayTasks.addAll(data.getJSONArray("tasks").toJavaList(JSONObject.class));
            Map<String, Integer> occurrences = new HashMap<>();
            for (int i=0; i<dayTasks.size(); i++) {
                JSONObject t = new JSONObject(dayTasks.get(i));
                String type = t.getString("type");
                if (type == null) type = "w5".equals(t.getString("moduleId")) ? "TRANSLATION" : TYPES.get(t.getString("category"));
                String title = t.getString("detail");
                if (title == null) title = t.getString("name");
                if (title == null) title = t.getString("taskTitle");
                String time = t.getString("time");
                if (time == null) time = List.of("08:00", "09:30", "11:00", "14:00", "15:30", "19:00").get(i%6);
                String signature = date + "|" + type + "|" + title + "|" + time;
                int occurrence = occurrences.merge(signature, 1, Integer::sum);
                t.put("date", date.toString()); t.put("time", time);
                t.put("scheduleKey", signature + "|" + occurrence);
                t.put("mode", demo16.backend.util.LearningTaskMode.resolve(type, title));
                PlanTask task = new PlanTask(); task.setPlanId(plan.getId()); task.setStudentId(plan.getStudentId());
                task.setTaskType(type); task.setTaskTitle(title); task.setTaskDesc(title); task.setTaskData(t.toJSONString());
                task.setWeekNumber(week); task.setDayNumber(date.getDayOfWeek().getValue());
                task.setEstimatedMinutes(t.getInteger("duration")); task.setPriority(0); task.setStatus("PENDING");
                result.add(task);
            }
        }
        if (result.isEmpty()) throw new IllegalArgumentException("计划日期内没有可执行任务");
        return result;
    }

    public void synchronize(LearningPlan plan) {
        List<PlanTask> existing = tasks.selectByPlanId(plan.getId());
        Map<String, PlanTask> indexed = new HashMap<>();
        for (PlanTask row : existing) if (row.getTaskData() != null) {
            String key = JSON.parseObject(row.getTaskData()).getString("scheduleKey");
            if (key != null) indexed.put(key, row);
        }
        Set<Long> retained = new HashSet<>();
        for (PlanTask candidate : expand(plan)) {
            String key = JSON.parseObject(candidate.getTaskData()).getString("scheduleKey");
            PlanTask old = indexed.get(key);
            if (old == null) {
                if (tasks.insertTask(candidate) != 1) throw new IllegalStateException("计划任务保存失败");
            } else {
                retained.add(old.getId());
                if (Set.of("PENDING", "SKIPPED").contains(old.getStatus())) {
                    candidate.setId(old.getId());
                    if (tasks.updateDefinitionOwned(candidate) != 1) throw new IllegalStateException("计划任务更新失败");
                }
            }
        }
        for (PlanTask old : existing) if (!retained.contains(old.getId()) && "PENDING".equals(old.getStatus()))
            if (tasks.updateTaskStatusOwned(old.getId(), plan.getStudentId(), "SKIPPED", old.getScore()) != 1)
                throw new IllegalStateException("旧任务状态保存失败");
        var active = tasks.selectByPlanId(plan.getId()).stream().filter(t -> !"SKIPPED".equals(t.getStatus())).toList();
        int progress = active.isEmpty() ? 0 : (int)(active.stream().filter(t -> "COMPLETED".equals(t.getStatus())).count()*100/active.size());
        if (plans.updatePlanProgressOwned(plan.getId(), plan.getStudentId(), progress) != 1)
            throw new IllegalStateException("计划进度保存失败");
        plan.setProgress(progress);
    }

    /** 历史 JSON 计划首次读取时补齐缺失任务，学生行锁保证多设备只补一次。 */
    @Transactional
    public Map<String, Object> today(String student) {
        students.selectByIdForUpdate(student);
        LearningPlan plan = plans.selectPlanByStudentId(student);
        if (plan == null) return Map.of("tasks", List.of(), "recordedMinutes", 0);
        if (tasks.selectByPlanId(plan.getId()).isEmpty()) synchronize(plan);
        LocalDate date = LocalDate.now();
        LocalDate start = plan.getStartDate() == null ? date : plan.getStartDate();
        int week = (int) ChronoUnit.DAYS.between(start.minusDays(start.getDayOfWeek().getValue()-1), date)/7+1;
        List<PlanTask> today = tasks.selectByPlanId(plan.getId()).stream().filter(t -> !"SKIPPED".equals(t.getStatus()))
                .filter(t -> {
                    String recorded = t.getTaskData() == null ? null : JSON.parseObject(t.getTaskData()).getString("date");
                    return recorded != null ? recorded.equals(date.toString())
                            : Objects.equals(t.getWeekNumber(), week) && Objects.equals(t.getDayNumber(), date.getDayOfWeek().getValue());
                }).toList();
        int minutes = records.selectForReport(student, date.atStartOfDay(), date.plusDays(1).atStartOfDay()).stream()
                .mapToInt(r -> r.getDuration() == null ? 0 : Math.max(0, r.getDuration())).sum();
        return Map.of("tasks", today, "recordedMinutes", minutes);
    }

    private int weekday(String value) {
        return switch (Objects.toString(value, "")) {
            case "周一" -> 1; case "周二" -> 2; case "周三" -> 3; case "周四" -> 4;
            case "周五" -> 5; case "周六" -> 6; case "周日", "周天" -> 7; default -> 0;
        };
    }
}
