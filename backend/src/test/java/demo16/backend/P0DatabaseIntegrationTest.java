package demo16.backend;

import com.alibaba.fastjson2.JSON;
import demo16.backend.dto.RepracticeSubmitDTO;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import demo16.backend.service.*;
import demo16.backend.service.wrong.WrongQuestionPracticeService;
import demo16.backend.service.wrong.WrongQuestionService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@EnabledIfEnvironmentVariable(named="P0_DB_TESTS", matches="true")
@SpringBootTest(properties={"jwt.secret=p0-integration-only-32-byte-secret", "vector.local.auto-build=false",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl",
        "logging.level.demo16.backend=INFO"})
class P0DatabaseIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired WrongQuestionPracticeService practices;
    @Autowired WrongQuestionMapper wrongMapper;
    @Autowired QuestionBankMapper questionMapper;
    @Autowired LearningRecordMapper records;
    @Autowired WrongQuestionService wrongService;
    @SpyBean LearningMemoryService memories;
    @Autowired DiagnosisService diagnosis;
    @Autowired StudentProfileMapper profiles;
    @SpyBean demo16.backend.application.diagnosis.DiagnosisHistoryService diagnosisHistory;
    String student;
    Long wrongId;

    @BeforeEach void seed() throws Exception {
        String database=jdbc.queryForObject("select database()",String.class);
        assertTrue(database.startsWith("studyhelper_p0_"),"只能向隔离验收库写测试数据");
        student="p0_"+UUID.randomUUID().toString().replace("-","").substring(0,20);
        jdbc.update("insert into student(id,username,password,nickname,status,role) values(?,?,?,?,1,'STUDENT')",
                student,student,new BCryptPasswordEncoder().encode("P0Demo_2026"),"P0合成验收账号");
        jdbc.update("insert ignore into knowledge_graph(knowledge_id,knowledge_name,knowledge_type) values('p0_grammar','虚拟语气','GRAMMAR')");
        jdbc.update("insert into question_bank(stem,options,correct_answer,analysis,knowledge_point,difficulty,is_published,question_type)"
                +" values('P0 If I ___ you, I would read.','[\"A. am\",\"B. were\"]','B','虚拟语气用were','虚拟语气',3,1,'CHOICE')");
        Long questionId=jdbc.queryForObject("select max(id) from question_bank",Long.class);
        WrongQuestion wrong=wrongService.recordWrong(student,"TASK_SUBMIT",questionId,
                "P0 If I ___ you, I would read.","[\"A. am\",\"B. were\"]","A","B","虚拟语气用were","虚拟语气",3);
        wrongId=wrong.getId();
    }
    RepracticeSubmitDTO answer(String id,String text){
        RepracticeSubmitDTO d=new RepracticeSubmitDTO();d.setPracticeId(id);d.setUserAnswer(text);return d;
    }
    @Test void concurrentDuplicateSubmissionsPersistOneResult() throws Exception {
        String id=(String)practices.issueOriginal(student,wrongId).get("practiceId");
        ExecutorService pool=Executors.newFixedThreadPool(4);
        try {
            List<Callable<Map<String,Object>>> calls=new ArrayList<>();
            for(int i=0;i<4;i++) calls.add(()->practices.submit(student,wrongId,answer(id,"B")));
            List<Future<Map<String,Object>>> results=pool.invokeAll(calls);
            int replayed=0;
            for(var f:results){var result=f.get();assertEquals(true,result.get("correct"));if(Boolean.TRUE.equals(result.get("replayed")))replayed++;}
            assertEquals(3,replayed);
        } finally {pool.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("select count(*) from learning_record where student_id=?",Integer.class,student));
        assertEquals(1,jdbc.queryForObject("select attempt_count from student_knowledge_mastery where student_id=?",Integer.class,student));
        assertEquals(1,jdbc.queryForObject("select count(*) from learning_memory where student_id=?",Integer.class,student));
        assertEquals("RESOLVED",wrongMapper.selectByIdAndStudentId(wrongId,student).getStatus());
        assertNotNull(practices.get(student,wrongId,id).get("result"));
    }
    @Test void downstreamFailureRollsBackAllLearningWrites() {
        String id=(String)practices.issueOriginal(student,wrongId).get("practiceId");
        doThrow(new IllegalStateException("simulated memory write failure")).when(memories)
                .recordPracticeSummary(eq(student),anyString(),anyString(),anyBoolean(),anyMap());
        assertThrows(IllegalStateException.class,()->practices.submit(student,wrongId,answer(id,"B")));
        assertEquals("UNRESOLVED",wrongMapper.selectByIdAndStudentId(wrongId,student).getStatus());
        assertEquals(0,jdbc.queryForObject("select count(*) from learning_record where student_id=?",Integer.class,student));
        assertEquals(0,jdbc.queryForObject("select count(*) from student_knowledge_mastery where student_id=?",Integer.class,student));
        assertNull(jdbc.queryForObject("select submitted_at from wrong_question_practice where id=?",java.sql.Timestamp.class,id));
    }
    @Test void variantFailureDoesNotOverwriteOriginalAndRejectsForeignOwner() {
        var view=practices.issueSimilar(student,wrongId,Map.of("stem","P0 If she ___ here, she would help.",
                "options",List.of("A. is","B. were"),"answer","B","analysis","虚拟条件句","difficulty",3));
        String id=(String)view.get("practiceId");
        var result=practices.submit(student,wrongId,answer(id,"A"));
        assertEquals(false,result.get("correct"));assertNotEquals(wrongId,((Number)result.get("resultWrongQuestionId")).longValue());
        assertEquals(1,wrongMapper.selectByIdAndStudentId(wrongId,student).getWrongCount());
        assertEquals("P0 If I ___ you, I would read.",wrongMapper.selectByIdAndStudentId(wrongId,student).getStem());
        assertThrows(demo16.backend.common.ResourceNotFoundException.class,()->practices.get("other-student",wrongId,id));
    }

    @Test void failedProfileHistoryWritePreservesDatabaseAndCache() {
        StudentProfile baseline = new StudentProfile();
        baseline.setStudentId(student); baseline.setGrammarScore(50);
        baseline.setWeaknesses("[]"); baseline.setStrengths("[]"); baseline.setIsActive(true);
        diagnosis.saveStudentProfile(baseline, "P0_BASELINE");
        assertEquals(50, diagnosis.getStudentProfile(student).getGrammarScore());
        StudentProfile candidate = JSON.parseObject(JSON.toJSONString(baseline), StudentProfile.class);
        candidate.setGrammarScore(60);
        doThrow(new IllegalStateException("simulated diagnosis history failure")).when(diagnosisHistory).save(any());
        assertThrows(RuntimeException.class, () -> diagnosis.saveStudentProfile(candidate, "REFLECTION"));
        assertEquals(50, profiles.selectStudentProfileById(student).getGrammarScore());
        assertEquals(50, diagnosis.getStudentProfile(student).getGrammarScore());
    }
}
