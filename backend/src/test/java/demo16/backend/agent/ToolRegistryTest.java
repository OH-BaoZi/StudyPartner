package demo16.backend.agent;

import demo16.backend.agent.tools.SystemTimeTool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ToolRegistry 单元测试。
 *
 * <p>重点验证导出的 schema 符合 DeepSeek / OpenAI Function Calling 的格式要求，
 * 因为 schema 格式不对会直接导致模型无法调用工具。
 */
class ToolRegistryTest {

    /** 测试替身：可控的假工具 */
    private static class FakeTool implements AgentTool {
        private final String name;
        private final boolean writeOp;

        FakeTool(String name, boolean writeOp) {
            this.name = name;
            this.writeOp = writeOp;
        }

        @Override
        public String name() { return name; }

        @Override
        public String description() { return "测试工具 " + name; }

        @Override
        public Map<String, Object> parametersSchema() {
            return Map.of(
                    "type", "object",
                    "properties", Map.of("studentId", Map.of("type", "string", "description", "学生ID")),
                    "required", List.of("studentId"),
                    "additionalProperties", false);
        }

        @Override
        public Map<String, Object> execute(Map<String, Object> arguments, AgentContext context) {
            return Map.of("ok", true);
        }

        @Override
        public boolean isWriteOperation() { return writeOp; }
    }

    @Test
    @DisplayName("工具能被注册并按名称查到")
    void registersToolsAndFindsByName() {
        ToolRegistry registry = new ToolRegistry(Arrays.asList(
                new FakeTool("get_student_profile", false),
                new SystemTimeTool()));

        assertEquals(2, registry.size());
        assertTrue(registry.contains("get_student_profile"));
        assertTrue(registry.contains("get_current_time"));
        // 护栏：未注册的名称必须查不到，供调用方拒绝执行
        assertFalse(registry.contains("delete_everything"));
        assertNull(registry.find("delete_everything"));
        assertNotNull(registry.find("get_student_profile"));
    }

    @Test
    @DisplayName("同名工具必须抛异常，不能静默覆盖")
    void rejectsDuplicateToolNames() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                new ToolRegistry(Arrays.asList(
                        new FakeTool("dup_tool", false),
                        new FakeTool("dup_tool", false))));
        assertTrue(ex.getMessage().contains("dup_tool"));
    }

    @Test
    @DisplayName("导出的 schema 符合 OpenAI Function Calling 格式")
    void exportsOpenAiCompatibleSchema() {
        ToolRegistry registry = new ToolRegistry(List.of(new FakeTool("get_student_profile", false)));

        List<Map<String, Object>> schemas = registry.exportToolSchemas();
        assertEquals(1, schemas.size());

        Map<String, Object> wrapper = schemas.get(0);
        assertEquals("function", wrapper.get("type"), "type 必须是 function");

        @SuppressWarnings("unchecked")
        Map<String, Object> fn = (Map<String, Object>) wrapper.get("function");
        assertNotNull(fn, "必须包含 function 字段");

        // 函数名必须匹配 ^[a-zA-Z0-9_-]+$（DeepSeek 的硬性要求）
        String name = (String) fn.get("name");
        assertEquals("get_student_profile", name);
        assertTrue(name.matches("^[a-zA-Z0-9_-]+$"),
                "函数名非法，模型将无法调用：" + name);

        // description 是模型判断"何时调用"的唯一依据，不能为空
        assertNotNull(fn.get("description"));
        assertFalse(((String) fn.get("description")).isBlank());

        @SuppressWarnings("unchecked")
        Map<String, Object> params = (Map<String, Object>) fn.get("parameters");
        assertNotNull(params, "必须包含 parameters");
        assertEquals("object", params.get("type"));
        assertTrue(params.containsKey("properties"));
    }

    @Test
    @DisplayName("默认不把写操作工具暴露给模型")
    void hidesWriteToolsByDefault() {
        ToolRegistry registry = new ToolRegistry(List.of(
                new FakeTool("read_only_tool", false),
                new FakeTool("write_tool", true)));

        List<Map<String, Object>> schemas = registry.exportToolSchemas();
        List<String> exportedNames = new ArrayList<>();
        for (Map<String, Object> schema : schemas) {
            @SuppressWarnings("unchecked")
            Map<String, Object> fn = (Map<String, Object>) schema.get("function");
            exportedNames.add((String) fn.get("name"));
        }

        assertTrue(exportedNames.contains("read_only_tool"));
        assertFalse(exportedNames.contains("write_tool"),
                "写操作工具在未授权时不得暴露给模型");
    }

    @Test
    @DisplayName("无参工具的 parameters 仍是合法 object schema")
    void handlesToolWithoutParameters() {
        ToolRegistry registry = new ToolRegistry(List.of(new SystemTimeTool()));

        Map<String, Object> wrapper = registry.exportToolSchemas().get(0);
        @SuppressWarnings("unchecked")
        Map<String, Object> fn = (Map<String, Object>) wrapper.get("function");
        @SuppressWarnings("unchecked")
        Map<String, Object> params = (Map<String, Object>) fn.get("parameters");

        assertEquals("object", params.get("type"));
        assertTrue(params.containsKey("properties"));
    }
}
