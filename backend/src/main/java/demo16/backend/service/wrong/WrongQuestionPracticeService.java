package demo16.backend.service.wrong;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.MasteryDeltaDTO;
import demo16.backend.dto.RepracticeSubmitDTO;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.LearningMemoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class WrongQuestionPracticeService {
    private final WrongQuestionPracticeMapper practiceMapper;
    private final WrongQuestionMapper wrongMapper;
    private final QuestionBankMapper questionMapper;
    private final KnowledgeMasteryService masteryService;
    private final WrongQuestionService wrongService;
    private final LearningRecordMapper recordMapper;
    private final LearningMemoryService memoryService;
    private final demo16.backend.service.learning.QuestionKnowledgeService knowledge;
    private final demo16.backend.service.PlanReflectionService reflection;
    private final KnowledgeGraphMapper graph;
    private final OperationRequestMapper requests;

    @Transactional
    public Map<String, Object> issueOriginal(String studentId, Long wrongId) {
        WrongQuestion wrong = requireWrong(studentId, wrongId);
        QuestionBank question = wrong.getSourceQuestionId() == null ? null
                : questionMapper.selectCorrect(wrong.getSourceQuestionId());
        // AI 训练也可重练：只从当前用户服务端发题账本恢复，不使用错题表中的可编辑答案。
        if (question == null) {
            for (String snapshot : requests.selectIssuedPracticeSnapshots(studentId, wrong.getStem())) {
                var issued = JSON.parseObject(snapshot);
                if (issued.getJSONArray("questions") == null) continue;
                for (var q : issued.getJSONArray("questions").toJavaList(com.alibaba.fastjson2.JSONObject.class)) {
                    if ((Objects.equals(wrong.getStem(), q.getString("stem")) || Objects.equals(wrong.getStem(), q.getString("repracticeStem")))
                            && Objects.equals(wrong.getOptions() == null ? List.of() : JSON.parseArray(wrong.getOptions()), q.getJSONArray("options"))) {
                        q.put("stem", wrong.getStem());
                        return issue(studentId, wrong, q, "ORIGINAL", null);
                    }
                }
            }
        }
        // 手动/OCR/历史模型给出的答案不能升级成可信标准答案。
        if (question == null || !Boolean.TRUE.equals(question.getIsPublished())
                || !Objects.equals(question.getStem(), wrong.getStem())) {
            throw new IllegalArgumentException("原题暂无可信判分记录，请使用同类题重练");
        }
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("stem", question.getStem());
        draft.put("options", question.getOptions() == null ? List.of() : JSON.parseArray(question.getOptions()));
        draft.put("answer", question.getCorrectAnswer());
        draft.put("analysis", question.getAnalysis());
        draft.put("difficulty", question.getDifficulty());
        draft.put("knowledgePoint", question.getKnowledgePoint());
        return issue(studentId, wrong, draft, "ORIGINAL", question.getId());
    }

    @Transactional
    public Map<String, Object> issueSimilar(String studentId, Long wrongId, Map<String, Object> draft) {
        WrongQuestion wrong = requireWrong(studentId, wrongId);
        if (draft == null || Objects.equals(wrong.getStem(), draft.get("stem"))) {
            throw new IllegalArgumentException("生成题目无效，请重新生成同类题");
        }
        return issue(studentId, wrong, draft, "SIMILAR", null);
    }

    private Map<String, Object> issue(String studentId, WrongQuestion wrong, Map<String, Object> draft,
                                      String kind, Long questionId) {
        String stem = text(draft.get("stem"));
        String answer = text(draft.get("answer"));
        Object rawOptions = draft.get("options");
        if (stem == null || stem.isBlank() || stem.length() > 12000
                || answer == null || answer.isBlank() || answer.length() > 2000) {
            throw new IllegalArgumentException("题目缺少有效题干或标准答案，请重新生成");
        }
        if (!(rawOptions instanceof List<?> options) || options.size() > 26
                || options.stream().anyMatch(o -> !(o instanceof String) || ((String) o).isBlank())) {
            throw new IllegalArgumentException("题目选项无效，请重新生成");
        }
        if (!options.isEmpty()) {
            if (options.size() < 2 || !answer.trim().matches("(?i)[A-Z]")
                    || answer.trim().toUpperCase(Locale.ROOT).charAt(0) - 'A' >= options.size()) {
                throw new IllegalArgumentException("选择题答案无效，请重新生成");
            }
            for (int i = 0; i < options.size(); i++) {
                if (!String.valueOf(options.get(i)).matches("(?is)^\\s*" + (char) ('A' + i) + "[.、:：)\\s].+")) {
                    throw new IllegalArgumentException("选择题选项须按 A、B、C、D 排列");
                }
            }
        }
        int difficulty = draft.get("difficulty") instanceof Number n ? n.intValue()
                : (wrong.getDifficulty() == null ? 3 : wrong.getDifficulty());
        if (difficulty < 1 || difficulty > 5) throw new IllegalArgumentException("题目难度无效");
        WrongQuestionPractice practice = new WrongQuestionPractice();
        practice.setId(UUID.randomUUID().toString());
        practice.setStudentId(studentId);
        practice.setWrongQuestionId(wrong.getId());
        practice.setKind(kind);
        practice.setSourceQuestionId(questionId);
        practice.setStem(stem.trim());
        practice.setOptions(JSON.toJSONString(options));
        practice.setCorrectAnswer(answer.trim());
        practice.setAnalysis(text(draft.get("analysis")) != null ? text(draft.get("analysis")) : text(draft.get("explanation")));
        practice.setKnowledgeId(wrong.getKnowledgeId());
        practice.setKnowledgeName(wrong.getKnowledgeName());
        if (practice.getKnowledgeId() == null) {
            var node = knowledge.resolve(Objects.toString(draft.get("knowledgePoint"), wrong.getKnowledgeName()), wrong.getPracticeType());
            if (node != null) { practice.setKnowledgeId(node.getKnowledgeId()); practice.setKnowledgeName(node.getKnowledgeName()); }
        }
        practice.setDifficulty(difficulty);
        practice.setExpiresAt(LocalDateTime.now().plusHours(24));
        if (practiceMapper.insert(practice) != 1) throw new IllegalStateException("练习保存失败");
        return view(practice);
    }

    public Map<String, Object> get(String studentId, Long wrongId, String practiceId) {
        WrongQuestionPractice practice = practiceMapper.selectOwned(practiceId, studentId, wrongId);
        if (practice == null) throw new ResourceNotFoundException("练习不存在");
        if (practice.getSubmittedAt() == null && !practice.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("练习已过期，请重新生成");
        }
        return view(practice);
    }

    @Transactional
    public Map<String, Object> submit(String studentId, Long wrongId, RepracticeSubmitDTO dto) {
        if (dto == null || dto.getPracticeId() == null || dto.getPracticeId().isBlank()) {
            throw new IllegalArgumentException("请重新打开重练，获取有效的 practiceId 后提交");
        }
        if (dto.getUserAnswer() == null || dto.getUserAnswer().isBlank() || dto.getUserAnswer().length() > 2000) {
            throw new IllegalArgumentException("请提交有效作答（不超过2000字）");
        }
        if (practiceMapper.lockStudent(studentId) == null) throw new ResourceNotFoundException("学生不存在");
        WrongQuestionPractice practice = practiceMapper.selectOwnedForUpdate(dto.getPracticeId(), studentId, wrongId);
        if (practice == null) throw new ResourceNotFoundException("练习不存在");
        if (practice.getSubmittedAt() != null) {
            Map<String, Object> saved = JSON.parseObject(practice.getResultJson());
            saved.put("replayed", true);
            return saved;
        }
        if (!practice.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("练习已过期，请重新生成");
        }
        WrongQuestion wrong = requireWrong(studentId, wrongId);
        boolean choice = !JSON.parseArray(practice.getOptions()).isEmpty();
        String actual = dto.getUserAnswer().trim();
        if (choice && (!actual.matches("(?i)[A-Z]") || actual.toUpperCase(Locale.ROOT).charAt(0)-'A' >= JSON.parseArray(practice.getOptions()).size())) throw new IllegalArgumentException("请选择一个有效选项");
        // 不再使用 contains：部分单词、空串、多个选项不得被判为正确。
        boolean correct = normalize(actual).equals(normalize(practice.getCorrectAnswer()));
        Long resultWrongId = null;
        boolean originalResolved = false;
        if ("ORIGINAL".equals(practice.getKind())) {
            wrong.setUserAnswer(actual);
            wrong.setCorrectAnswer(practice.getCorrectAnswer());
            wrong.setAnalysis(practice.getAnalysis());
            wrong.setLastPracticedAt(LocalDateTime.now());
            wrong.setStatus(correct ? WrongQuestion.STATUS_RESOLVED : WrongQuestion.STATUS_UNRESOLVED);
            wrong.setDueAt(correct ? null : LocalDateTime.now().plusDays(1));
            if (!correct) wrong.setWrongCount((wrong.getWrongCount() == null ? 0 : wrong.getWrongCount()) + 1);
            if (wrongMapper.update(wrong) != 1) throw new IllegalStateException("错题更新失败");
            resultWrongId = wrong.getId();
            originalResolved = correct;
        } else if (!correct) {
            WrongQuestion child = wrongService.recordWrong(studentId, "RE_PRACTICE", null,
                    practice.getStem(), practice.getOptions(), actual, practice.getCorrectAnswer(),
                    practice.getAnalysis(), practice.getKnowledgeName(), practice.getDifficulty(), wrong.getPracticeType(), wrong.getMaterialId());
            if (child == null || child.getId() == null) throw new IllegalStateException("同类错题保存失败");
            resultWrongId = child.getId();
        }
        List<MasteryDeltaDTO> deltas = new ArrayList<>();
        if (practice.getKnowledgeId() != null) {
            MasteryDeltaDTO delta = masteryService.updateMasteryWithDelta(studentId, practice.getKnowledgeId(),
                    correct ? 1 : 0, 1, practice.getDifficulty());
            if (delta == null) throw new IllegalStateException("掌握度更新失败");
            delta.setKnowledgeName(practice.getKnowledgeName());
            deltas.add(delta);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("practiceId", practice.getId());
        result.put("wrongQuestionId", wrongId);
        result.put("kind", practice.getKind());
        result.put("correct", correct);
        result.put("correctAnswer", practice.getCorrectAnswer());
        result.put("analysis", practice.getAnalysis());
        result.put("originalResolved", originalResolved);
        result.put("resultWrongQuestionId", resultWrongId);
        result.put("masteryDelta", deltas);
        result.put("replayed", false);
        LearningRecord record = new LearningRecord();
        record.setStudentId(studentId);
        String type = wrong.getPracticeType();
        if (type == null && practice.getKnowledgeId() != null) {
            var node = graph.selectByKnowledgeId(practice.getKnowledgeId());
            if (node != null) type = Set.of("GRAMMAR", "VOCABULARY").contains(node.getKnowledgeType()) ? node.getKnowledgeType()
                    : node.getKnowledgeName().contains("听力") ? "LISTENING" : node.getKnowledgeName().contains("阅读") || node.getKnowledgeName().contains("选词填空") ? "READING" : null;
        }
        if (!Set.of("GRAMMAR", "VOCABULARY", "READING", "LISTENING").contains(Objects.toString(type, ""))) type = null;
        record.setTaskType(type == null ? "PRACTICE" : type);
        record.setContent(JSON.toJSONString(Map.of("practiceId", practice.getId(), "wrongQuestionId", wrongId,
                "kind", practice.getKind(), "stem", practice.getStem())));
        record.setScore(correct ? 100 : 0);
        record.setCorrectCount(correct ? 1 : 0);
        record.setTotalCount(1);
        record.setWeakPoints(JSON.toJSONString(correct || practice.getKnowledgeName() == null
                ? List.of() : List.of(practice.getKnowledgeName())));
        record.setAiFeedback(practice.getAnalysis());
        if (recordMapper.insertRecord(record) != 1) throw new IllegalStateException("学习记录保存失败");
        if (type != null) reflection.updateFromTaskResult(studentId, type, correct ? 100 : 0);
        result.put("learningRecordId", record.getId());
        result.put("recommendationEvidence", Map.of("status", "AVAILABLE",
                "summary", deltas.isEmpty()
                        ? "本次服务端批改已写入学习记录；知识点尚未关联，本次未更新掌握度"
                        : "本次服务端批改已写入学习记录；掌握度仅反映此知识点的练习表现",
                "practiceId", practice.getId(), "wrongQuestionId", wrongId,
                "facts", List.of(Map.of("type", "PRACTICE", "recordId", record.getId(),
                        "description", "练习 " + practice.getId() + "：" + (correct ? "1/1" : "0/1") + " 题正确"))));
        memoryService.recordPracticeSummary(studentId, practice.getId(), practice.getKnowledgeName(), correct, result);
        practice.setUserAnswer(actual);
        practice.setSubmittedAt(LocalDateTime.now());
        practice.setResultJson(JSON.toJSONString(result));
        if (practiceMapper.complete(practice) != 1) throw new IllegalStateException("练习状态更新失败");
        return result;
    }

    private WrongQuestion requireWrong(String studentId, Long wrongId) {
        WrongQuestion wrong = wrongMapper.selectByIdAndStudentId(wrongId, studentId);
        if (wrong == null) throw new ResourceNotFoundException("错题不存在");
        return wrong;
    }

    private Map<String, Object> view(WrongQuestionPractice p) {
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("stem", p.getStem());
        question.put("options", JSON.parseArray(p.getOptions()));
        question.put("knowledgePoint", p.getKnowledgeName());
        question.put("difficulty", p.getDifficulty());
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("practiceId", p.getId());
        view.put("wrongQuestionId", p.getWrongQuestionId());
        view.put("kind", p.getKind());
        view.put("expiresAt", p.getExpiresAt());
        view.put("question", question);
        if (p.getSubmittedAt() != null) view.put("result", JSON.parseObject(p.getResultJson()));
        return view;
    }

    private String text(Object value) { return value instanceof String s ? s : null; }
    private String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
