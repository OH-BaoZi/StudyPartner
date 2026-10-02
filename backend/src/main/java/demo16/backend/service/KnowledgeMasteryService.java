package demo16.backend.service;

import demo16.backend.entity.StudentKnowledgeMastery;

import java.util.List;
import java.util.Map;

public interface KnowledgeMasteryService {

    /** 查询学生全部掌握度记录，返回 knowledgeId -> 记录 的映射 */
    Map<String, StudentKnowledgeMastery> getMasteryMap(String studentId);

    List<StudentKnowledgeMastery> getMasteryList(String studentId);

    /**
     * 更新单个知识点的掌握度（做题数据累加后重算百分比）
     * @param correct 本次做对数
     * @param total   本次做题总数
     */
    void updateMastery(String studentId, String knowledgeId, int correct, int total);

    /**
     * 将薄弱点文本（来自任务评估/诊断）匹配到图谱节点并更新掌握度
     * @return 实际更新的知识点数量
     */
    int updateByWeakPoints(String studentId, List<String> weakPointTexts, int correct, int total);
}
