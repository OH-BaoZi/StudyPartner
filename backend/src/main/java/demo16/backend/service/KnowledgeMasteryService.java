package demo16.backend.service;

import demo16.backend.dto.MasteryDeltaDTO;
import demo16.backend.entity.StudentKnowledgeMastery;

import java.util.List;
import java.util.Map;

public interface KnowledgeMasteryService {

    /** 查询学生全部掌握度记录，返回 knowledgeId -> 记录 的映射 */
    Map<String, StudentKnowledgeMastery> getMasteryMap(String studentId);

    List<StudentKnowledgeMastery> getMasteryList(String studentId);

    /**
     * 更新单个知识点的掌握度（难度未知按中等难度 3 加权）
     * @param correct 本次做对数
     * @param total   本次做题总数
     */
    void updateMastery(String studentId, String knowledgeId, int correct, int total);

    /**
     * 更新单个知识点的掌握度（难度加权 EMA）。
     * 掌握度不再是累计正确率，而是向本次结果收敛的滑动平均，
     * 难度越高单次权重越大；公式见 {@link demo16.backend.util.MasteryFormula}。
     *
     * @param difficulty 题目难度 1-5，未知传 null（按 3 处理）
     * @return 变化信息（含更新前值，首次记录 before 为 null）；参数无效返回 null
     */
    MasteryDeltaDTO updateMasteryWithDelta(String studentId, String knowledgeId,
                                           int correct, int total, Integer difficulty);

    /**
     * 将薄弱点文本（来自任务评估/诊断）匹配到图谱节点并更新掌握度（难度未知按 3）
     * @return 实际更新的知识点数量
     */
    int updateByWeakPoints(String studentId, List<String> weakPointTexts, int correct, int total);

    /**
     * 同 {@link #updateByWeakPoints}，但逐点返回掌握度变化（含知识点名称），
     * 供对话链路回传前端展示「掌握度变化」卡片。
     */
    List<MasteryDeltaDTO> updateByWeakPointsWithDelta(String studentId, List<String> weakPointTexts,
                                                      int correct, int total);

    /** 同上，带题目难度 1-5（未知传 null） */
    List<MasteryDeltaDTO> updateByWeakPointsWithDelta(String studentId, List<String> weakPointTexts,
                                                      int correct, int total, Integer difficulty);
}
