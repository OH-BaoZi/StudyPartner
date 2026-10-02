package demo16.backend.agent;

import lombok.Data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次 Agent 运行的上下文。
 *
 * <p><b>安全要点</b>：{@code studentId} 等身份信息由**服务端从会话/令牌解析后写入**，
 * 绝不采用大模型在工具参数里提供的值。工具实现必须只读这里的取值，
 * 否则模型被提示词注入后可越权查询其他学生的数据。
 */
@Data
public class AgentContext {

    /** 当前学生ID（服务端可信来源） */
    private String studentId;

    /** 会话ID */
    private String sessionId;

    /** 本次运行可信的学情记忆摘要，由服务端生成后注入 Prompt。 */
    private String learningMemory;

    private boolean writeAuthorized;


    /** 最大工具调用轮次，防止死循环与 token 爆炸 */
    private int maxRounds = 5;

    /** 已执行的工具调用轨迹，用于前端展示"AI 正在做什么" */
    private final List<ToolInvocation> invocations = new ArrayList<>();

    public AgentContext() {
    }

    public AgentContext(String studentId, String sessionId) {
        this.studentId = studentId;
        this.sessionId = sessionId;
    }

    public boolean canWrite() {
        return writeAuthorized;
    }


    public void record(String toolName, long costMs, boolean success, String summary) {
        invocations.add(new ToolInvocation(toolName, costMs, success, summary));
    }

    public List<ToolInvocation> getInvocations() {
        return Collections.unmodifiableList(invocations);
    }

    /** 本轮已用轮次 */
    public int usedRounds() {
        return invocations.size();
    }

    /** 单次工具调用记录 */
    @Data
    public static class ToolInvocation {
        private final String tool;
        private final long costMs;
        private final boolean success;
        private final String summary;

        public ToolInvocation(String tool, long costMs, boolean success, String summary) {
            this.tool = tool;
            this.costMs = costMs;
            this.success = success;
            this.summary = summary;
        }
    }
}
