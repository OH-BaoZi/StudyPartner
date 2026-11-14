package demo16.backend.service.impl;

import demo16.backend.dto.MasteryDeltaDTO;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.mapper.StudentKnowledgeMasteryMapper;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.util.KnowledgeNodeMatcher;
import demo16.backend.util.MasteryFormula;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeMasteryServiceImpl implements KnowledgeMasteryService {

    private final StudentKnowledgeMasteryMapper masteryMapper;
    private final KnowledgeGraphMapper kgMapper;

    @Override
    public Map<String, StudentKnowledgeMastery> getMasteryMap(String studentId) {
        if (studentId == null || studentId.isBlank()) return Collections.emptyMap();
        return masteryMapper.selectByStudent(studentId).stream()
                .filter(m -> m.getKnowledgeId() != null)
                .collect(Collectors.toMap(StudentKnowledgeMastery::getKnowledgeId, m -> m, (a, b) -> a));
    }

    @Override
    public List<StudentKnowledgeMastery> getMasteryList(String studentId) {
        if (studentId == null || studentId.isBlank()) return Collections.emptyList();
        return masteryMapper.selectByStudent(studentId);
    }

    @Override
    public void updateMastery(String studentId, String knowledgeId, int correct, int total) {
        try {
            updateMasteryWithDelta(studentId, knowledgeId, correct, total, null);
        } catch (Exception e) {
            log.warn("更新掌握度失败 studentId={} knowledgeId={}: {}", studentId, knowledgeId, e.getMessage());
        }
    }

    @Override
    public MasteryDeltaDTO updateMasteryWithDelta(String studentId, String knowledgeId,
                                                  int correct, int total, Integer difficulty) {
        if (studentId == null || knowledgeId == null) return null;
        int safeTotal = Math.max(0, total);
        if (safeTotal == 0) return null;
        int safeCorrect = Math.max(0, Math.min(correct, safeTotal));

        StudentKnowledgeMastery m = masteryMapper.selectByStudentAndKnowledge(studentId, knowledgeId);
        Integer before = m == null ? null : m.getMasteryLevel();
        // 掌握度 = 难度加权 EMA（难度高权重高）；attempt/correct 仍累计，供统计与展示
        int nextLevel = MasteryFormula.nextMastery(before, safeCorrect, safeTotal, difficulty);
        if (m == null) {
            m = new StudentKnowledgeMastery();
            m.setStudentId(studentId);
            m.setKnowledgeId(knowledgeId);
            m.setAttemptCount(safeTotal);
            m.setCorrectCount(safeCorrect);
            m.setMasteryLevel(nextLevel);
            m.setLastPracticedAt(LocalDateTime.now());
            if (masteryMapper.insert(m)!=1) throw new IllegalStateException("知识点掌握度保存失败");
        } else {
            m.setAttemptCount(nz(m.getAttemptCount()) + safeTotal);
            m.setCorrectCount(nz(m.getCorrectCount()) + safeCorrect);
            m.setMasteryLevel(nextLevel);
            m.setLastPracticedAt(LocalDateTime.now());
            if (masteryMapper.update(m)!=1) throw new IllegalStateException("知识点掌握度更新失败");
        }
        boolean correctThisRound = safeCorrect * 2 > safeTotal;
        return new MasteryDeltaDTO(knowledgeId, null, before, nextLevel, correctThisRound);
    }

    @Override
    public int updateByWeakPoints(String studentId, List<String> weakPointTexts, int correct, int total) {
        return updateByWeakPointsWithDelta(studentId, weakPointTexts, correct, total, null).size();
    }

    @Override
    public List<MasteryDeltaDTO> updateByWeakPointsWithDelta(String studentId, List<String> weakPointTexts,
                                                             int correct, int total) {
        return updateByWeakPointsWithDelta(studentId, weakPointTexts, correct, total, null);
    }

    @Override
    public List<MasteryDeltaDTO> updateByWeakPointsWithDelta(String studentId, List<String> weakPointTexts,
                                                             int correct, int total, Integer difficulty) {
        if (weakPointTexts == null || weakPointTexts.isEmpty() || total <= 0) return Collections.emptyList();

        List<KnowledgeGraph> all;
        try {
            all = kgMapper.selectAll();
        } catch (Exception e) {
            log.warn("掌握度更新跳过：知识图谱查询失败 {}", e.getMessage());
            return Collections.emptyList();
        }
        if (all.isEmpty()) return Collections.emptyList();

        List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(all, weakPointTexts);

        List<MasteryDeltaDTO> deltas = new ArrayList<>();
        for (KnowledgeGraph kg : matched) {
            try {
                MasteryDeltaDTO delta = updateMasteryWithDelta(studentId, kg.getKnowledgeId(), correct, total, difficulty);
                if (delta != null) {
                    delta.setKnowledgeName(kg.getKnowledgeName());
                    deltas.add(delta);
                }
            } catch (Exception e) {
                log.warn("掌握度更新失败 studentId={} knowledgeId={}: {}", studentId, kg.getKnowledgeId(), e.getMessage());
            }
        }
        if (!deltas.isEmpty()) {
            log.info("掌握度已更新（难度加权 EMA）：studentId={} 知识点={} ({}/{}, difficulty={})",
                    studentId, matched.stream().map(KnowledgeGraph::getKnowledgeName).toList(),
                    correct, total, difficulty);
        }
        return deltas;
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
