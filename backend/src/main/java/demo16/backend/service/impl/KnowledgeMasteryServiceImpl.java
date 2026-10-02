package demo16.backend.service.impl;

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
        if (studentId == null || knowledgeId == null) return;
        int safeTotal = Math.max(0, total);
        int safeCorrect = Math.max(0, Math.min(correct, safeTotal));
        if (safeTotal == 0) return;

        try {
            StudentKnowledgeMastery m = masteryMapper.selectByStudentAndKnowledge(studentId, knowledgeId);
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
        } catch (Exception e) {
            log.warn("更新掌握度失败 studentId={} knowledgeId={}: {}", studentId, knowledgeId, e.getMessage());
        }
    }

    @Override
    public int updateByWeakPoints(String studentId, List<String> weakPointTexts, int correct, int total) {
        if (weakPointTexts == null || weakPointTexts.isEmpty() || total <= 0) return 0;

        List<KnowledgeGraph> all;
        try {
            all = kgMapper.selectAll();
        } catch (Exception e) {
            log.warn("掌握度更新跳过：知识图谱查询失败 {}", e.getMessage());
            return 0;
        }
        if (all.isEmpty()) return 0;

        // 名称长度降序，避免"时态"抢先匹配"完成时态"
        List<KnowledgeGraph> sorted = all.stream()
                .filter(k -> k.getKnowledgeName() != null)
                .sorted((a, b) -> b.getKnowledgeName().length() - a.getKnowledgeName().length())
                .collect(Collectors.toList());

        Set<String> matchedIds = new LinkedHashSet<>();
        for (String text : weakPointTexts) {
            if (text == null || text.isBlank()) continue;
            String t = text.trim();
            for (KnowledgeGraph kg : sorted) {
                String name = kg.getKnowledgeName();
                if (name.equals(t) || t.contains(name) || name.contains(t)) {
                    matchedIds.add(kg.getKnowledgeId());
                    break;
                }
            }
        }

        for (String kgId : matchedIds) {
            updateMastery(studentId, kgId, correct, total);
        }
        if (!matchedIds.isEmpty()) {
            log.info("掌握度已更新：studentId={} 知识点={} ({}/{})", studentId, matchedIds, correct, total);
        }
        return matchedIds.size();
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
