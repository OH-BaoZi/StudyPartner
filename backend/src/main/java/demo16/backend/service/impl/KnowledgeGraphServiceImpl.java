package demo16.backend.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import demo16.backend.dto.*;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.service.KnowledgeGraphService;
import demo16.backend.service.KnowledgeMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeGraphServiceImpl implements KnowledgeGraphService {

    @Autowired
    private KnowledgeGraphMapper kgMapper;

    @Autowired
    private KnowledgeMasteryService masteryService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // ========== 基础CRUD ==========

    @Override
    public KnowledgeGraph addKnowledge(KnowledgeGraph kg) {
        if (kg.getKnowledgeId() == null) {
            kg.setKnowledgeId("KG_" + System.currentTimeMillis());
        }
        kgMapper.insert(kg);
        return kg;
    }

    @Override
    public int batchAddKnowledge(List<KnowledgeGraph> list) {
        if (list == null || list.isEmpty()) return 0;
        return kgMapper.batchInsert(list);
    }

    @Override
    public KnowledgeGraph getByKnowledgeId(String knowledgeId) {
        return kgMapper.selectByKnowledgeId(knowledgeId);
    }

    @Override
    public List<KnowledgeGraph> getByType(String type) {
        return kgMapper.selectByType(type);
    }

    @Override
    public List<KnowledgeGraph> getChildren(String parentId) {
        return kgMapper.selectByParentId(parentId);
    }

    @Override
    public List<KnowledgeGraph> getAll() {
        return kgMapper.selectAll();
    }

    @Override
    public KnowledgeGraph updateKnowledge(KnowledgeGraph kg) {
        kgMapper.update(kg);
        return kg;
    }

    @Override
    public boolean deleteKnowledge(String knowledgeId) {
        return kgMapper.deleteByKnowledgeId(knowledgeId) > 0;
    }

    // ========== 图关系 ==========

    @Override
    public List<KnowledgeGraph> getPrerequisites(String knowledgeId) {
        KnowledgeGraph kg = kgMapper.selectByKnowledgeId(knowledgeId);
        if (kg == null || kg.getPrerequisites() == null) return Collections.emptyList();

        List<String> preIds = parseJsonArray(kg.getPrerequisites());
        return preIds.stream()
                .map(kgMapper::selectByKnowledgeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    public List<KnowledgeGraph> getSuccessors(String knowledgeId) {
        KnowledgeGraph kg = kgMapper.selectByKnowledgeId(knowledgeId);
        if (kg == null || kg.getSuccessors() == null) return Collections.emptyList();

        List<String> sucIds = parseJsonArray(kg.getSuccessors());
        return sucIds.stream()
                .map(kgMapper::selectByKnowledgeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    public List<KnowledgeGraph> searchByKeyword(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) return Collections.emptyList();
        return kgMapper.searchByKeyword(keyword.trim());
    }

    // ========== 图谱可视化 ==========

    @Override
    public GraphVisualizeDTO getGraphVisualizationData() {
        return getGraphVisualizationData(null);
    }

    @Override
    public GraphVisualizeDTO getGraphVisualizationData(String studentId) {
        List<KnowledgeGraph> all = kgMapper.selectAll();

        // 学生掌握度索引（可能为空 Map）
        Map<String, StudentKnowledgeMastery> masteryMap =
                studentId == null || studentId.isBlank()
                        ? Collections.emptyMap()
                        : masteryService.getMasteryMap(studentId);

        // 构造节点
        List<GraphNodeDTO> nodes = all.stream().map(kg -> {
            GraphNodeDTO node = new GraphNodeDTO();
            node.setId(kg.getKnowledgeId());
            node.setName(kg.getKnowledgeName());
            node.setType(kg.getKnowledgeType());
            node.setDifficulty(kg.getDifficulty());
            node.setDescription(kg.getDescription());
            node.setCategory(kg.getKnowledgeType());
            node.setSymbolSize(String.valueOf(20 + kg.getDifficulty() * 5));

            StudentKnowledgeMastery m = masteryMap.get(kg.getKnowledgeId());
            if (m != null && m.getMasteryLevel() != null) {
                node.setMastery(m.getMasteryLevel());
                // 低掌握度的节点放大，视觉上更醒目
                int boost = Math.max(0, (100 - m.getMasteryLevel()) / 10) * 4;
                node.setSymbolSize(String.valueOf(20 + kg.getDifficulty() * 5 + boost));
            }
            return node;
        }).collect(Collectors.toList());

        //构造边
        List<GraphEdgeDTO> edges = new ArrayList<>();
        for(KnowledgeGraph kg : all) {
            // 前驱边
            if (kg.getPrerequisites() != null) {
                for (String preId : parseJsonArray(kg.getPrerequisites())) {
                    GraphEdgeDTO edge = new GraphEdgeDTO();
                    edge.setSource(preId);
                    edge.setTarget(kg.getKnowledgeId());
                    edge.setRelation("PREREQUISITE");
                    edges.add(edge);
                }
            }
            // 关联边
            if (kg.getRelated() != null) {
                for (String relId : parseJsonArray(kg.getRelated())) {
                    GraphEdgeDTO edge = new GraphEdgeDTO();
                    edge.setSource(kg.getKnowledgeId());
                    edge.setTarget(relId);
                    edge.setRelation("RELATED");
                    edges.add(edge);
                }
            }
        }

        // 构造分类
        List<String> categories = all.stream()
                .map(KnowledgeGraph::getKnowledgeType)
                .distinct()
                .collect(Collectors.toList());

        // 统计
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalNodes", nodes.size());
        stats.put("totalEdges", edges.size());
        stats.put("typeCount", kgMapper.countByType());
        if (!masteryMap.isEmpty()) {
            int practiced = (int) nodes.stream().filter(n -> n.getMastery() != null).count();
            int masterySum = nodes.stream().filter(n -> n.getMastery() != null)
                    .mapToInt(GraphNodeDTO::getMastery).sum();
            int weakCount = (int) nodes.stream()
                    .filter(n -> n.getMastery() != null && n.getMastery() < 60).count();
            stats.put("practicedNodes", practiced);
            stats.put("avgMastery", practiced > 0 ? masterySum / practiced : 0);
            stats.put("weakNodes", weakCount);
        }

        GraphVisualizeDTO result = new GraphVisualizeDTO();
        result.setNodes(nodes);
        result.setEdges(edges);
        result.setCategories(categories);
        result.setStats(stats);
        return result;
    }

    @Override
    public Map<String, List<KnowledgeGraph>> getKnowledgeTree() {
        List<KnowledgeGraph> all = kgMapper.selectAll();
        // 按类型分组
        Map<String, List<KnowledgeGraph>> tree = all.stream()
                .collect(Collectors.groupingBy(
                        kg -> kg.getKnowledgeType() == null ? "OTHER" : kg.getKnowledgeType()));

        // 每个分组内按parentId构造子树
        tree.replaceAll((type, list) -> buildSubTree(list));
        return tree;
    }

    private List<KnowledgeGraph> buildSubTree(List<KnowledgeGraph> list) {
        // 找根节点（parentId为空或为"ROOT"）
        List<KnowledgeGraph> roots = list.stream()
                .filter(kg -> kg.getParentId() == null || "ROOT".equals(kg.getParentId()))
                .sorted(Comparator.comparing(KnowledgeGraph::getRecommendedOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
        // 子节点挂到children字段（如果实体里有）
        // 这里简化直接返回扁平列表，前端自行构造树
        return roots;
    }

    // ========== 智能推荐 ==========

    @Override
    public LearningPathDTO recommendLearningPath(Long studentId, List<String> weaknesses) {
        List<KnowledgeGraph> targets = findByWeaknesses(weaknesses);

        LearningPathDTO path = new LearningPathDTO();
        List<PathStepDTO> steps = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        int totalHours = 0;
        int stepNum = 1;

        // 用BFS扩展所有前置知识点
        Deque<KnowledgeGraph> queue = new ArrayDeque<>(targets);
        while (!queue.isEmpty()) {
            KnowledgeGraph current = queue.poll();
            if (visited.contains(current.getKnowledgeId())) continue;
            visited.add(current.getKnowledgeId());

            PathStepDTO step = new PathStepDTO();
            step.setStep(stepNum++);
            step.setKnowledgeId(current.getKnowledgeId());
            step.setKnowledgeName(current.getKnowledgeName());
            step.setDifficulty(current.getDifficulty());
            step.setReason("薄弱点：需要重点学习");
            steps.add(step);

            if (current.getEstimatedHours() != null) {
                totalHours += current.getEstimatedHours().intValue();
            }

            // 加入所有前置知识点
            for (KnowledgeGraph pre : getPrerequisites(current.getKnowledgeId())) {
                if (!visited.contains(pre.getKnowledgeId())) {
                    queue.add(pre);
                }
            }
        }

        // 按难度排序：先易后难
        steps.sort(Comparator.comparing(PathStepDTO::getDifficulty,
                Comparator.nullsLast(Comparator.naturalOrder())));

        // 重新编号
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).setStep(i + 1);
            if (i == 0) steps.get(i).setReason("起点：从最基础的开始");
            else if (i == steps.size() - 1) steps.get(i).setReason("目标：你的薄弱点");
        }

        path.setSteps(steps);
        path.setTotalEstimatedHours(totalHours);
        if (!targets.isEmpty()) {
            path.setTargetKnowledgeId(targets.get(0).getKnowledgeId());
            path.setTargetKnowledgeName(targets.get(0).getKnowledgeName());
            path.setSummary("为你推荐 " + steps.size() + " 个知识点，预计 " + totalHours + " 小时");
        }
        return path;
    }

    @Override
    public List<KnowledgeGraph> findByWeaknesses(List<String> weaknesses) {
        if (weaknesses == null || weaknesses.isEmpty()) return Collections.emptyList();
        List<KnowledgeGraph> result = new ArrayList<>();
        for (String w : weaknesses) {
            result.addAll(kgMapper.searchByKeyword(w));
        }
        // 去重
        return result.stream()
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(KnowledgeGraph::getKnowledgeId, k -> k, (a, b) -> a),
                        m -> new ArrayList<>(m.values())));
    }

    @Override
    public List<KnowledgeGraph> getLearningPath(String fromId, String toId) {
        if (fromId == null || toId == null || fromId.equals(toId)) return Collections.emptyList();

        List<KnowledgeGraph> all = kgMapper.selectAll();
        Map<String, KnowledgeGraph> byId = all.stream()
                .filter(k -> k.getKnowledgeId() != null)
                .collect(Collectors.toMap(KnowledgeGraph::getKnowledgeId, k -> k, (a, b) -> a));
        if (!byId.containsKey(fromId) || !byId.containsKey(toId)) return Collections.emptyList();

        // 邻接表：沿后继方向（学习顺序）正向 BFS，前驱边同样可达（图可能只存了一侧）
        Map<String, List<String>> adj = new HashMap<>();
        for (KnowledgeGraph kg : all) {
            String id = kg.getKnowledgeId();
            if (id == null) continue;
            adj.computeIfAbsent(id, k -> new ArrayList<>());
            for (String suc : parseJsonArray(kg.getSuccessors())) adj.get(id).add(suc);
            for (String pre : parseJsonArray(kg.getPrerequisites())) {
                adj.computeIfAbsent(pre, k -> new ArrayList<>()).add(id);
            }
        }

        // BFS 记录前驱，回溯出路径
        Map<String, String> prev = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(fromId);
        prev.put(fromId, null);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            if (cur.equals(toId)) break;
            for (String next : adj.getOrDefault(cur, Collections.emptyList())) {
                if (!prev.containsKey(next)) {
                    prev.put(next, cur);
                    queue.add(next);
                }
            }
        }
        if (!prev.containsKey(toId)) return Collections.emptyList();

        LinkedList<KnowledgeGraph> path = new LinkedList<>();
        for (String cur = toId; cur != null; cur = prev.get(cur)) {
            KnowledgeGraph kg = byId.get(cur);
            if (kg != null) path.addFirst(kg);
        }
        return path;
    }

    // ========== 统计 ==========

    @Override
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", kgMapper.selectAll().size());
        stats.put("byType", kgMapper.countByType());
        return stats;
    }

    // ========== 工具方法 ==========

    private List<String> parseJsonArray(String json) {
        if (json == null || json.trim().isEmpty() || "[]".equals(json.trim())) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            log.warn("JSON解析失败: {}", json, e);
            return Collections.emptyList();
        }
    }
}