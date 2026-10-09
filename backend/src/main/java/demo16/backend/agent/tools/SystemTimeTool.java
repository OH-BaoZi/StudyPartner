package demo16.backend.agent.tools;

import demo16.backend.agent.AgentCapabilityTool;
import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentTool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示/诊断用工具：返回服务器当前时间。
 *
 * <p><b>存在的意义</b>：验证 Function Calling 链路是否真正打通。
 * 当环境中只有一个工具时，模型没有选择余地，无法证明它具备"自主选择工具"的能力；
 * 再加一个与学习任务无关的轻量工具，就能观察模型是否**正确判断该不该调用它**
 * （例如问"现在几点"应调用本工具，问"我听力弱怎么办"则不应调用）。
 *
 * <p>可通过 {@code agent.diagnostic-tools-enabled=false} 在生产环境关闭。
 */
@Component
@ConditionalOnProperty(name = "agent.diagnostic-tools-enabled", havingValue = "true", matchIfMissing = false)
public class SystemTimeTool implements AgentCapabilityTool {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public String name() {
        return "get_current_time";
    }

    @Override
    public String description() {
        return "获取服务器当前时间。仅当学生明确询问时间、日期，或需要计算\"距离考试还有几天\"这类问题时调用。"
                + "询问学习方法、题目解析、学习计划等内容时不要调用本工具。";
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", new LinkedHashMap<String, Object>());
        return schema;
    }

    @Override
    public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
        Map<String, Object> result = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();
        result.put("currentTime", now.format(FORMATTER));
        result.put("dayOfWeek", now.getDayOfWeek().toString());
        return result;
    }
}
