package demo16.backend.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具注册表：收集所有 {@link AgentTool} Bean，并导出为 OpenAI Function Calling 格式。
 *
 * <p>它同时是**安全护栏的第一道**：模型返回的函数名必须能在这里查到，
 * 否则拒绝执行（防止模型虚构函数名）。
 */
@Slf4j
@Component
public class ToolRegistry {

    /** 是否允许把写操作工具暴露给模型。默认关闭，避免模型误改学生数据。 */
    @Value("${agent.allow-write-tools:false}")
    private boolean allowWriteTools;

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    public ToolRegistry(List<AgentTool> discoveredTools) {
        if (discoveredTools != null) {
            for (AgentTool tool : discoveredTools) {
                if (tool == null || tool.name() == null) {
                    continue;
                }
                if (tools.containsKey(tool.name())) {
                    // 同名工具会导致模型无法区分，必须暴露出来而不是静默覆盖
                    throw new IllegalStateException("Agent 工具名重复：" + tool.name()
                            + "（" + tool.getClass().getName() + " 与 " + tools.get(tool.name()).getClass().getName() + "）");
                }
                tools.put(tool.name(), tool);
            }
        }
        log.info("Agent 工具注册完成，共 {} 个：{}", tools.size(), tools.keySet());
    }

    /** 按名称查找工具；不存在返回 null（调用方据此拒绝执行） */
    public AgentTool find(String name) {
        return name == null ? null : tools.get(name);
    }

    public boolean contains(String name) {
        return name != null && tools.containsKey(name);
    }

    public boolean isWriteToolsEnabled() { return allowWriteTools; }

    public int size() {
        return tools.size();
    }

    /**
     * 导出供 LLM 使用的 tools 数组（OpenAI 格式）。
     * 写操作工具在 {@code agent.allow-write-tools=false} 时不会暴露。
     */
    public List<Map<String, Object>> exportToolSchemas() {
        List<Map<String, Object>> schemas = new ArrayList<>();
        for (AgentTool tool : tools.values()) {
            if (tool.isWriteOperation() && !allowWriteTools) {
                log.debug("跳过写操作工具（未授权）：{}", tool.name());
                continue;
            }
            schemas.add(toSchema(tool));
        }
        return schemas;
    }

    private Map<String, Object> toSchema(AgentTool tool) {
        Map<String, Object> fn = new LinkedHashMap<>();
        fn.put("name", tool.name());
        fn.put("description", tool.description());

        Map<String, Object> params = tool.parametersSchema();
        fn.put("parameters", params == null ? emptyObjectSchema() : params);

        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("type", "function");
        wrapper.put("function", fn);
        return wrapper;
    }

    private Map<String, Object> emptyObjectSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Collections.emptyMap());
        return schema;
    }

    /** 已注册工具名（只读），用于诊断与日志 */
    public List<String> registeredNames() {
        return new ArrayList<>(tools.keySet());
    }
}
