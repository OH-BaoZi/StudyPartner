package demo16.backend.util;

import demo16.backend.entity.KnowledgeGraph;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 薄弱文本 → 知识图谱节点匹配单测。
 * 重点：长名优先（防止"时态"抢先匹配"完成时态"）、去重、边界。
 */
class KnowledgeNodeMatcherTest {

    private KnowledgeGraph node(String id, String name) {
        KnowledgeGraph kg = new KnowledgeGraph();
        kg.setKnowledgeId(id);
        kg.setKnowledgeName(name);
        return kg;
    }

    @Test
    @DisplayName("长名优先：『完成时态的用法』应命中『完成时态』而不是『时态』")
    void longerNameWins() {
        List<KnowledgeGraph> nodes = List.of(
                node("KG_1", "时态"),
                node("KG_2", "完成时态"),
                node("KG_3", "现在完成时"));
        List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(
                nodes, List.of("完成时态的用法"));
        // 文本同时包含"时态"与"完成时态"，长度降序应先试"现在完成时"(不包含)→"完成时态"(包含)
        assertEquals(1, matched.size());
        assertEquals("KG_2", matched.get(0).getKnowledgeId());
    }

    @Test
    @DisplayName("节点名包含文本也可命中：『虚拟』→『虚拟语气』")
    void nodeNameContainsText() {
        List<KnowledgeGraph> nodes = List.of(node("KG_1", "虚拟语气"));
        List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(nodes, List.of("虚拟"));
        assertEquals(1, matched.size());
        assertEquals("KG_1", matched.get(0).getKnowledgeId());
    }

    @Test
    @DisplayName("多文本按顺序去重合并；同一节点不重复出现")
    void multiTextDedup() {
        List<KnowledgeGraph> nodes = List.of(
                node("KG_1", "虚拟语气"),
                node("KG_2", "定语从句"),
                node("KG_3", "从句"));
        List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(
                nodes, List.of("虚拟语气", "定语从句的引导词", "虚拟语气的三种形态"));
        assertEquals(2, matched.size());
        assertEquals("KG_1", matched.get(0).getKnowledgeId());
        assertEquals("KG_2", matched.get(1).getKnowledgeId());
    }

    @Test
    @DisplayName("无匹配/空输入返回空列表")
    void noMatchOrEmptyInput() {
        List<KnowledgeGraph> nodes = List.of(node("KG_1", "虚拟语气"));
        assertTrue(KnowledgeNodeMatcher.matchNodes(nodes, List.of("听力技巧")).isEmpty());
        assertTrue(KnowledgeNodeMatcher.matchNodes(nodes, List.of()).isEmpty());
        assertTrue(KnowledgeNodeMatcher.matchNodes(null, List.of("虚拟语气")).isEmpty());
        assertTrue(KnowledgeNodeMatcher.matchNodes(nodes, null).isEmpty());
    }

    @Test
    @DisplayName("空白文本被跳过")
    void blankTextSkipped() {
        List<KnowledgeGraph> nodes = List.of(node("KG_1", "虚拟语气"));
        List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(
                nodes, java.util.Arrays.asList("  ", null, "虚拟语气"));
        assertEquals(1, matched.size());
        assertEquals("KG_1", matched.get(0).getKnowledgeId());
    }
}
