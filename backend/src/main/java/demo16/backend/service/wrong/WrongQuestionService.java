package demo16.backend.service.wrong;

import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.mapper.WrongQuestionMapper;
import demo16.backend.util.KnowledgeNodeMatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/**
 * 错题本服务（Phase A 底座）。
 *
 * <p>入库口子（Agent 批改/任务提交/单词训练/手动录入）在 Phase B 逐个接通；
 * 本类负责：knowledge_id 自动匹配（复用薄弱文本→图谱节点匹配）、
 * 同题干去重（wrong_count 累加而不是重复插行）、列表/解决态管理。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WrongQuestionService {

    /** 列表默认上限 */
    private static final int DEFAULT_LIMIT = 50;

    private final WrongQuestionMapper wrongQuestionMapper;
    private final KnowledgeGraphMapper kgMapper;

    /**
     * 记录一道错题。同学生同题干已存在时累加 wrong_count 并刷新作答信息，不重复插行。
     *
     * @param knowledgeHint 知识点提示（知识点名/考点主题），用于自动匹配图谱节点，可空
     * @param difficulty    难度 1-5，可空
     * @return 落库后的记录；参数无效返回 null
     */
    public WrongQuestion recordWrong(String studentId, String sourceType, Long sourceQuestionId,
                                     String stem, String options, String userAnswer, String correctAnswer,
                                     String analysis, String knowledgeHint, Integer difficulty) {
        return recordWrong(studentId, sourceType, sourceQuestionId, stem, options, userAnswer,
                correctAnswer, analysis, knowledgeHint, difficulty, null, null);
    }

    public WrongQuestion recordWrong(String studentId, String sourceType, Long sourceQuestionId,
                                     String stem, String options, String userAnswer, String correctAnswer,
                                     String analysis, String knowledgeHint, Integer difficulty,
                                     String practiceType, Long materialId) {
        if (studentId == null || studentId.isBlank() || stem == null || stem.isBlank()) {
            return null;
        }
        String[] knowledge = resolveKnowledge(knowledgeHint);
        LocalDateTime now = LocalDateTime.now();

        WrongQuestion existing = "LISTENING".equals(practiceType)
                ? wrongQuestionMapper.selectListeningByMaterial(studentId, stem.trim(), options, materialId)
                : wrongQuestionMapper.selectByStudentAndStem(studentId, stem.trim());
        if (existing != null) {
            existing.setWrongCount(nz(existing.getWrongCount()) + 1);
            existing.setStatus(WrongQuestion.STATUS_UNRESOLVED);
            existing.setUserAnswer(userAnswer);
            if (correctAnswer != null && !correctAnswer.isBlank()) {
                existing.setCorrectAnswer(correctAnswer);
            }
            if (analysis != null && !analysis.isBlank()) {
                existing.setAnalysis(analysis);
            }
            if (knowledge[0] != null) {
                existing.setKnowledgeId(knowledge[0]);
                existing.setKnowledgeName(knowledge[1]);
            }
            if (difficulty != null) {
                existing.setDifficulty(difficulty);
            }
            existing.setLastPracticedAt(now);
            // 又错了：重置为明天再练（SM-2 式重学间隔）
            existing.setDueAt(now.plusDays(1));
            if (wrongQuestionMapper.update(existing)!=1) throw new IllegalStateException("错题更新失败");
            log.info("错题已累加：studentId={} wrongCount={} stem={}", studentId, existing.getWrongCount(), stem);
            return existing;
        }

        WrongQuestion wq = new WrongQuestion();
        wq.setStudentId(studentId);
        wq.setSourceType(sourceType == null || sourceType.isBlank()
                ? WrongQuestion.SOURCE_MANUAL : sourceType);
        wq.setSourceQuestionId(sourceQuestionId);
        wq.setPracticeType(practiceType);
        wq.setMaterialId(materialId);
        wq.setStem(stem.trim());
        wq.setOptions(options);
        wq.setUserAnswer(userAnswer);
        wq.setCorrectAnswer(correctAnswer);
        wq.setAnalysis(analysis);
        wq.setKnowledgeId(knowledge[0]);
        wq.setKnowledgeName(knowledge[1]);
        wq.setDifficulty(difficulty);
        wq.setStatus(WrongQuestion.STATUS_UNRESOLVED);
        wq.setWrongCount(1);
        wq.setLastPracticedAt(now);
        wq.setDueAt(now.plusDays(1));
        if (wrongQuestionMapper.insert(wq)!=1) throw new IllegalStateException("错题保存失败");
        log.info("错题已入库：studentId={} knowledge={} stem={}", studentId, knowledge[1], stem);
        return wq;
    }

    /** 错题列表（status/knowledgeId 可空不过滤），最新在前 */
    public List<WrongQuestion> listByStudent(String studentId, String status, String knowledgeId, Integer limit) {
        if (studentId == null || studentId.isBlank()) {
            return Collections.emptyList();
        }
        return wrongQuestionMapper.selectByStudent(studentId, status, knowledgeId,
                limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, 200));
    }

    /** 某知识点下的未解决错题（agent 工具 / 图谱节点详情用） */
    public List<WrongQuestion> unresolvedByKnowledge(String studentId, String knowledgeId, Integer limit) {
        if (studentId == null || studentId.isBlank() || knowledgeId == null || knowledgeId.isBlank()) {
            return Collections.emptyList();
        }
        return wrongQuestionMapper.selectUnresolvedByKnowledge(studentId, knowledgeId,
                limit == null || limit <= 0 ? 10 : Math.min(limit, 50));
    }

    public WrongQuestion getById(Long id, String studentId) {
        return id == null || studentId == null ? null
                : wrongQuestionMapper.selectByIdAndStudentId(id, studentId);
    }

    /** 标记已解决（重练答对时调用），同时清掉复习调度 */
    public boolean markResolved(Long id, String studentId) {
        if (id == null || studentId == null) return false;
        WrongQuestion wq = wrongQuestionMapper.selectByIdAndStudentId(id, studentId);
        if (wq == null) return false;
        wq.setStatus(WrongQuestion.STATUS_RESOLVED);
        wq.setLastPracticedAt(LocalDateTime.now());
        wq.setDueAt(null);
        return wrongQuestionMapper.update(wq) > 0;
    }

    /** 到期待重练的错题（今天该练的） */
    public List<WrongQuestion> dueList(String studentId, Integer limit) {
        if (studentId == null || studentId.isBlank()) {
            return Collections.emptyList();
        }
        return wrongQuestionMapper.selectDue(studentId,
                LocalDateTime.now().toString(),
                limit == null || limit <= 0 ? 10 : Math.min(limit, 50));
    }

    /** 今日到期错题数（提醒卡/agent 注入用） */
    public int countDue(String studentId) {
        if (studentId == null || studentId.isBlank()) {
            return 0;
        }
        return wrongQuestionMapper.countDue(studentId, LocalDateTime.now().toString());
    }

    public int countUnresolved(String studentId) {
        if (studentId == null || studentId.isBlank()) {
            return 0;
        }
        return wrongQuestionMapper.countUnresolved(studentId);
    }

    /** 知识点提示 → [knowledgeId, knowledgeName]；匹配不到返回 [null, null] */
    private String[] resolveKnowledge(String knowledgeHint) {
        if (knowledgeHint == null || knowledgeHint.isBlank()) {
            return new String[]{null, null};
        }
        try {
            List<KnowledgeGraph> all = kgMapper.selectAll();
            List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(all, List.of(knowledgeHint));
            if (!matched.isEmpty()) {
                return new String[]{matched.get(0).getKnowledgeId(), matched.get(0).getKnowledgeName()};
            }
        } catch (Exception e) {
            log.warn("错题知识点匹配失败（按无知识点入库）：{}", e.getMessage());
        }
        return new String[]{null, null};
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
