package demo16.backend.service.wrong;

import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.mapper.WrongQuestionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 错题本服务单测：入库去重累加、知识点自动匹配、解决态清空调度。
 */
@ExtendWith(MockitoExtension.class)
class WrongQuestionServiceTest {

    @Mock
    private WrongQuestionMapper wrongQuestionMapper;

    @Mock
    private KnowledgeGraphMapper kgMapper;

    private WrongQuestionService service;

    @BeforeEach
    void setUp() {
        service = new WrongQuestionService(wrongQuestionMapper, kgMapper);
        org.mockito.Mockito.lenient().when(wrongQuestionMapper.insert(any())).thenReturn(1);
        org.mockito.Mockito.lenient().when(wrongQuestionMapper.update(any())).thenReturn(1);
    }

    private KnowledgeGraph node(String id, String name) {
        KnowledgeGraph kg = new KnowledgeGraph();
        kg.setKnowledgeId(id);
        kg.setKnowledgeName(name);
        return kg;
    }

    @Test
    @DisplayName("首次录入：插入新行，知识点自动匹配图谱节点，due_at 安排到明天")
    void firstRecordInserts() {
        when(kgMapper.selectAll()).thenReturn(List.of(node("KG_003", "定语从句")));
        when(wrongQuestionMapper.selectByStudentAndStem(anyString(), anyString())).thenReturn(null);

        WrongQuestion saved = service.recordWrong("s1", WrongQuestion.SOURCE_AGENT_EVAL, null,
                "The book ___ cover is broken.", null, "A", "B", "错因", "定语从句", 3);

        assertNotNull(saved);
        assertEquals(WrongQuestion.STATUS_UNRESOLVED, saved.getStatus());
        assertEquals("KG_003", saved.getKnowledgeId());
        assertEquals("定语从句", saved.getKnowledgeName());
        assertEquals(1, saved.getWrongCount());
        assertNotNull(saved.getDueAt());
        assertTrue(saved.getDueAt().isAfter(java.time.LocalDateTime.now()));
        verify(wrongQuestionMapper).insert(any(WrongQuestion.class));
    }

    @Test
    @DisplayName("同题干再次答错：wrong_count 累加而非重复插行")
    void duplicateStemIncrementsCount() {
        WrongQuestion existing = new WrongQuestion();
        existing.setId(1L);
        existing.setStudentId("s1");
        existing.setStem("The book ___ cover is broken.");
        existing.setStatus(WrongQuestion.STATUS_UNRESOLVED);
        existing.setWrongCount(2);
        // knowledgeHint 为 null：不会触发图谱查询，无需 stub selectAll
        when(wrongQuestionMapper.selectByStudentAndStem("s1", "The book ___ cover is broken."))
                .thenReturn(existing);

        WrongQuestion saved = service.recordWrong("s1", WrongQuestion.SOURCE_AGENT_EVAL, null,
                "The book ___ cover is broken.", null, "C", "B", "又错了", null, null);

        assertEquals(3, saved.getWrongCount());
        verify(wrongQuestionMapper).update(existing);
        verify(wrongQuestionMapper, org.mockito.Mockito.never()).insert(any(WrongQuestion.class));
    }

    @Test
    @DisplayName("知识点匹配不到图谱节点：knowledge 字段留空但不报错")
    void unmatchedKnowledgeLeftNull() {
        when(kgMapper.selectAll()).thenReturn(List.of(node("KG_1", "虚拟语气")));
        when(wrongQuestionMapper.selectByStudentAndStem(anyString(), anyString())).thenReturn(null);

        WrongQuestion saved = service.recordWrong("s1", WrongQuestion.SOURCE_MANUAL, null,
                "Some question", null, "A", "B", null, "不存在的知识点", null);

        assertNull(saved.getKnowledgeId());
        assertNull(saved.getKnowledgeName());
        verify(wrongQuestionMapper).insert(any(WrongQuestion.class));
    }

    @Test
    @DisplayName("参数无效（无学生/无题干）直接返回 null，不触库")
    void invalidParamsReturnNull() {
        assertNull(service.recordWrong(null, WrongQuestion.SOURCE_MANUAL, null, "stem", null, null, null, null, null, null));
        assertNull(service.recordWrong("s1", WrongQuestion.SOURCE_MANUAL, null, "  ", null, null, null, null, null, null));
        org.mockito.Mockito.verifyNoInteractions(wrongQuestionMapper);
    }

    @Test
    @DisplayName("标记解决：状态置 RESOLVED 且清空复习调度")
    void markResolvedClearsDue() {
        WrongQuestion existing = new WrongQuestion();
        existing.setId(7L);
        existing.setStudentId("s1");
        existing.setStatus(WrongQuestion.STATUS_UNRESOLVED);
        existing.setWrongCount(1);
        existing.setDueAt(java.time.LocalDateTime.now());
        when(wrongQuestionMapper.selectByIdAndStudentId(7L, "s1")).thenReturn(existing);
        when(wrongQuestionMapper.update(any(WrongQuestion.class))).thenReturn(1);

        boolean ok = service.markResolved(7L, "s1");

        assertTrue(ok);
        ArgumentCaptor<WrongQuestion> captor = ArgumentCaptor.forClass(WrongQuestion.class);
        verify(wrongQuestionMapper).update(captor.capture());
        assertEquals(WrongQuestion.STATUS_RESOLVED, captor.getValue().getStatus());
        assertNull(captor.getValue().getDueAt());
    }

    @Test
    @DisplayName("到期列表：透传 mapper 查询结果")
    void dueListDelegates() {
        WrongQuestion due = new WrongQuestion();
        due.setId(9L);
        when(wrongQuestionMapper.selectDue(eq("s1"), anyString(), eq(5))).thenReturn(List.of(due));

        List<WrongQuestion> list = service.dueList("s1", 5);
        assertEquals(1, list.size());
        assertEquals(9L, list.get(0).getId());
    }

    @Test
    void listeningKeepsMaterialAndDoesNotMergeDifferentRecordingsWithSameStem() {
        String options = "[\"A. first\",\"B. second\"]";
        WrongQuestion saved = service.recordWrong("s1", WrongQuestion.SOURCE_TASK_SUBMIT, null,
                "What does the man mean?", options, "A", "B", null, null, 3,
                "LISTENING", 31L);

        assertEquals("LISTENING", saved.getPracticeType());
        assertEquals(31L, saved.getMaterialId());
        verify(wrongQuestionMapper).selectListeningByMaterial("s1", "What does the man mean?", options, 31L);
        verify(wrongQuestionMapper, org.mockito.Mockito.never()).selectByStudentAndStem(anyString(), anyString());
        verify(wrongQuestionMapper).insert(saved);
    }

    @Test
    void listeningRepeatKeepsMaterialAndRefreshesSameMistake() {
        WrongQuestion existing = new WrongQuestion();
        existing.setId(7L);
        existing.setStudentId("s1");
        existing.setPracticeType("LISTENING");
        existing.setMaterialId(31L);
        existing.setWrongCount(1);
        when(wrongQuestionMapper.selectListeningByMaterial("s1", "same stem", "[]", 31L)).thenReturn(existing);

        WrongQuestion saved = service.recordWrong("s1", WrongQuestion.SOURCE_TASK_SUBMIT, null,
                "same stem", "[]", "A", "B", null, null, 3, "LISTENING", 31L);

        assertEquals(2, saved.getWrongCount());
        assertEquals(31L, saved.getMaterialId());
        verify(wrongQuestionMapper).update(existing);
        verify(wrongQuestionMapper, org.mockito.Mockito.never()).insert(any());
    }
}
