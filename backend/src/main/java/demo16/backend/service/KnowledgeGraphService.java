package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.KnowledgeGraph;
import java.util.List;
import java.util.Map;

public interface KnowledgeGraphService {

    // 基础CRUD
    KnowledgeGraph addKnowledge(KnowledgeGraph kg);
    int batchAddKnowledge(List<KnowledgeGraph> list);
    KnowledgeGraph getByKnowledgeId(String knowledgeId);
    List<KnowledgeGraph> getByType(String type);
    List<KnowledgeGraph> getChildren(String parentId);
    List<KnowledgeGraph> getAll();
    KnowledgeGraph updateKnowledge(KnowledgeGraph kg);
    boolean deleteKnowledge(String knowledgeId);

    // 图关系查询
    List<KnowledgeGraph> getPrerequisites(String knowledgeId);
    List<KnowledgeGraph> getSuccessors(String knowledgeId);
    List<KnowledgeGraph> searchByKeyword(String keyword);

    // 图谱可视化数据
    GraphVisualizeDTO getGraphVisualizationData();

    // 图谱可视化数据（带学生掌握度，studentId 为空时与无参版本等价）
    GraphVisualizeDTO getGraphVisualizationData(String studentId);

    // 树形结构（按类型分组）
    Map<String, List<KnowledgeGraph>> getKnowledgeTree();

    // 智能推荐
    LearningPathDTO recommendLearningPath(Long studentId, List<String> weaknesses);

    // 根据薄弱项反查知识点
    List<KnowledgeGraph> findByWeaknesses(List<String> weaknesses);

    // 获取两个知识点之间的学习路径（BFS）
    List<KnowledgeGraph> getLearningPath(String fromId, String toId);

    // 统计
    Map<String, Object> getStatistics();
}