package demo16.backend.util;

import demo16.backend.entity.KnowledgeGraph;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 薄弱文本 → 知识图谱节点匹配（纯函数，无 Spring 依赖）。
 *
 * <p>规则：节点名按长度降序尝试（避免「时态」抢先匹配「完成时态」），
 * 双向包含即命中；一个文本只命中一个节点，多个文本去重合并。
 * 从 KnowledgeMasteryServiceImpl 抽出，供掌握度回写与错题本共用。
 */
public final class KnowledgeNodeMatcher {

    private KnowledgeNodeMatcher() {
    }

    /**
     * 把薄弱文本列表匹配到图谱节点。
     *
     * @param allNodes 图谱全量节点（允许为空）
     * @param texts    薄弱文本列表（知识点名/考点主题），空白项跳过
     * @return 命中的节点列表（按文本顺序去重），无匹配返回空列表
     */
    public static List<KnowledgeGraph> matchNodes(List<KnowledgeGraph> allNodes, List<String> texts) {
        List<KnowledgeGraph> matched = new ArrayList<>();
        if (allNodes == null || allNodes.isEmpty() || texts == null || texts.isEmpty()) {
            return matched;
        }
        List<KnowledgeGraph> sorted = new ArrayList<>(allNodes);
        sorted.sort(Comparator.comparingInt((KnowledgeGraph k) ->
                k.getKnowledgeName() == null ? 0 : k.getKnowledgeName().length()).reversed());

        Set<String> seenIds = new LinkedHashSet<>();
        for (String text : texts) {
            if (text == null || text.isBlank()) {
                continue;
            }
            String t = text.trim();
            for (KnowledgeGraph kg : sorted) {
                String name = kg.getKnowledgeName();
                if (name == null || name.isBlank()) {
                    continue;
                }
                if (name.equals(t) || t.contains(name) || name.contains(t)) {
                    if (kg.getKnowledgeId() != null && seenIds.add(kg.getKnowledgeId())) {
                        matched.add(kg);
                    }
                    break;
                }
            }
        }
        return matched;
    }
}
