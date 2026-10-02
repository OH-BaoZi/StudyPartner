package demo16.backend.agent;

import java.util.Map;

/** Agent 专用适配器：只负责可信上下文、参数校验和调用业务能力。 */
public interface AgentCapabilityTool extends AgentTool {
    @Override
    default boolean isWriteOperation() { return false; }
}
