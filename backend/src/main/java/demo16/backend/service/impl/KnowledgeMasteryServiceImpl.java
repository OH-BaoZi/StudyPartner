package demo16.backend.service.impl;

import demo16.backend.dto.MasteryDeltaDTO;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.mapper.StudentKnowledgeMasteryMapper;
import demo16.backend.service.KnowledgeMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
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
            updateMasteryWithDelta(studentId, knowledgeId, correct, total);
        } catch (Exception e) {
            log.warn("更新掌握度失败 studentId={} knowledgeId={}: {}", studentId, knowledgeId, e.getMessage());
        }
    }

    @Override
    public MasteryDeltaDTO updateMasteryWithDelta(String studentId, String knowledgeId, int correct, int total) {
        if (studentId == null || knowledgeId == null) return null;
        int safeTotal = Math.max(0, total);
        int safeCorrect = Math.max(0, Math.min(correct, safeTotal));
        if (safeTotal == 0) return null;

        StudentKnowledgeMastery m = masteryMapper.selectByStudentAndKnowledge(studentId, knowledgeId);
        Integer before = m == null ? null : m.getMasteryLevel();
        if (m == null) {
            m = new StudentKnowledgeMastery();
            m.setStudentId(studentId);
            m.setKnowledgeId(knowledgeId);
            m.setAttemptCount(safeTotal);
            m.setCorrectCount(safeCorrect);
            m.setMasteryLevel(safeCorrect * 100 / safeTotal);
            m.setLastPracticedAt(LocalDateTime.now());
            masteryMapper.insert(m);
        } else {
            int newAttempt = nz(m.getAttemptCount()) + safeTotal;
            int newCorrect = nz(m.getCorrectCount()) + safeCorrect;
            m.setAttemptCount(newAttempt);
            m.setCorrectCount(newCorrect);
            m.setMasteryLevel(newCorrect * 100 / newAttempt);
            m.setLastPracticedAt(LocalDateTime.now());
            masteryMapper.update(m);
        }
        boolean correctThisRound = safeTotal > 0 && safeCorrect * 2 > safeTotal;
        return new MasteryDeltaDTO(knowledgeId, null, before, m.getMasteryLevel(), correctThisRound);
    }

    @Override
    public int updateByWeakPoints(String studentId, List<String> weakPointTexts, int correct, int total) {
        return updateByWeakPointsWithDelta(studentId, weakPointTexts, correct, total).size();
    }

    @Override
    public List<MasteryDeltaDTO> updateByWeakPointsWithDelta(String studentId, List<String> weakPointTexts,
                                                             int correct, int total) {
        if (weakPointTexts == null || weakPointTexts.isEmpty() || total <= 0) return Collections.emptyList();

        List<KnowledgeGraph> all;
        try {
            all = kgMapper.selectAll();
        } catch (Exception e) {
            log.warn("掌握度更新跳过：知识图谱查询失败 {}", e.getMessage());
            return Collections.emptyList();
        }
        if (all.isEmpty()) return Collections.emptyList();

        // 名称长度降序，避免"时态"抢先匹配"完成时态"
        List<KnowledgeGraph> sorted = all.stream()
                .filter(k -> k.getKnowledgeName() != null)
                .sorted((a, b) -> b.getKnowledgeName().length() - a.getKnowledgeName().length())
                .collect(Collectors.toList());

        Set<String> matchedIds = new LinkedHashSet<>();
        Map<String, String> matchedNames = new LinkedHashMap<>();
        for (String text : weakPointTexts) {
            if (text == null || text.isBlank()) continue;
            String t = text.trim();
            for (KnowledgeGraph kg : sorted) {
                String name = kg.getKnowledgeName();
                if (name.equals(t) || t.contains(name) || name.contains(t)) {
                    matchedIds.add(kg.getKnowledgeId());
                    matchedNames.putIfAbsent(kg.getKnowledgeId(), name);
                    break;
                }
            }
        }

        List<MasteryDeltaDTO> deltas = new ArrayList<>();
        for (String kgId : matchedIds) {
            try {
                MasteryDeltaDTO delta = updateMasteryWithDelta(studentId, kgId, correct, total);
                if (delta != null) {
                    delta.setKnowledgeName(matchedNames.get(kgId));
                    deltas.add(delta);
                }
            } catch (Exception e) {
                log.warn("掌握度更新失败 studentId={} knowledgeId={}: {}", studentId, kgId, e.getMessage());
            }
        }
        if (!deltas.isEmpty()) {
            log.info("掌握度已更新：studentId={} 知识点={} ({}/{})", studentId, matchedIds, correct, total);
        }
        return deltas;
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
