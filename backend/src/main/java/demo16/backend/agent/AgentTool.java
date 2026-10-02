package demo16.backend.agent;

import java.util.Map;

/**
 * Agent 可调用的工具。
 *
 * <p>实现类需注册为 Spring Bean，{@link ToolRegistry} 会在启动时自动收集并导出
 * OpenAI Function Calling 格式的 schema 交给大模型。
 *
 * <p><b>安全约定</b>：{@code execute} 收到的参数来自大模型，**属于不可信输入**。
 * 实现类必须自行校验必填参数与取值范围；涉及数据权限的参数（如 studentId）
 * 必须由服务端上下文覆盖，不得直接采信模型给的取值。
 */
public interface AgentTool {

    /** 函数名。必须匹配 {@code ^[a-zA-Z0-9_-]+$}，且在组内唯一。 */
    String name();

    /**
     * 功能描述。这是模型判断"何时该调用这个工具"的唯一依据，
     * 必须写得具体（做什么 + 什么场景下用），避免"获取数据"这类含糊表述。
     */
    String description();

    /** 参数 JSON Schema（type/properties/required/additionalProperties）。无参数返回空 Map。 */
    Map<String, Object> parametersSchema();

    /**
     * 执行工具。
     *
     * @param arguments 模型给出的参数（已解析为 Map，但内容未经校验）
     * @param context   本次 Agent 运行的上下文（含服务端可信的 studentId/sessionId）
     * @return 执行结果，将被 JSON 序列化后作为 tool 消息回传给模型
     */
    Map<String, Object> execute(Map<String, Object> arguments, AgentContext context);

    /** 是否为写操作。首版安全策略：写操作需显式授权才注册给模型。 */
    default boolean isWriteOperation() {
        return false;
    }
}
