package demo16.backend;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.RequestConflictException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.*;
import demo16.backend.entity.*;
import demo16.backend.service.*;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.learning.*;
import demo16.backend.service.plan.*;
import demo16.backend.util.JwtUtil;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="AUDIT_FIX_DB_TESTS", matches="true")
@SpringBootTest(properties={"jwt.secret=audit-fix-integration-only-32-byte-secret", "vector.local.auto-build=false",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl", "logging.level.demo16.backend=INFO"})
@AutoConfigureMockMvc
class AuditFixDatabaseIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired FreePracticeService practices;
    @Autowired VocabularySubmissionService vocabulary;
    @Autowired PlanService plans;
    @Autowired PlanUpdateService updates;
    @Autowired StudentService students;
    @Autowired LearningService learning;
    @Autowired demo16.backend.mapper.PlanTaskMapper taskMapper;
    @SpyBean demo16.backend.agent.FunctionDispatcher dispatcher;
    @Autowired JwtUtil jwt;
    @Autowired MockMvc mvc;
    @SpyBean IncentiveService incentives;
    @SpyBean AIService ai;
    String student;

    @BeforeEach void seed() {
        assertTrue(jdbc.queryForObject("select database()",String.class).startsWith("studyhelper_p0_"), "只能使用隔离验收库");
        student = actor();
        jdbc.update("insert into student_profile(student_id,grammar_score,vocabulary_score,is_active) values(?,40,40,1)",student);
    }
    String actor() {
        String id="fix_"+UUID.randomUUID().toString().replace("-","").substring(0,24);
        jdbc.update("insert into student(id,username,password,status,role) values(?,?,'synthetic-no-login',1,'STUDENT')",id,id);
        return id;
    }
    List<Map<String,Object>> questions() {
        return List.of(Map.of("questionId",999999999,"stem","Audit If I ___ you, I would learn.",
                "options",List.of("A. am","B. were"),"answer","B","explanation","与现在事实相反的条件句用were","knowledgePoint","虚拟语气"));
    }
    FreePracticeSubmitDTO answer(String id, String answer) {
        var dto=new FreePracticeSubmitDTO(); dto.setPracticeId(id); dto.setAnswers(List.of(answer)); return dto;
    }
    GeneratePlanDTO manual(String name) {
        var dto=new GeneratePlanDTO(); dto.setStudentId(student); dto.setSchedule(List.of(Map.of("time","08:15","category","vocab","moduleId","v1","name",name,"duration",10))); return dto;
    }
    int count(String table) { return jdbc.queryForObject("select count(*) from "+table+" where student_id=?",Integer.class,student); }
    PlanTask task(Long planId, String type) {
        PlanTask task = new PlanTask(); task.setPlanId(planId);task.setStudentId(student);task.setTaskType(type);
        task.setTaskTitle("合成任务");task.setWeekNumber(1);task.setDayNumber(5);task.setEstimatedMinutes(10);task.setPriority(0);task.setStatus("PENDING");
        taskMapper.insertTask(task);return task;
    }
    VocabularyReviewDTO review(String id, List<VocabularyReviewDTO.Item> items) {
        var dto=new VocabularyReviewDTO(); dto.setRequestId(id); dto.setCompleted(true); dto.setResults(items); return dto;
    }
    VocabularyReviewDTO.Item word(long id,int quality) { var item=new VocabularyReviewDTO.Item();item.setWordId(id);item.setQuality(quality);return item; }
    <T> List<T> concurrent(List<Callable<T>> tasks) throws Exception {
        var pool=Executors.newFixedThreadPool(tasks.size());
        try { List<T> result=new ArrayList<>(); for(var future:pool.invokeAll(tasks)) result.add(future.get(30,TimeUnit.SECONDS)); return result; }
        finally {pool.shutdownNow();}
    }

    @Test void allFreeModesUseOwnedHiddenSnapshotAndReplayOneWrite() {
        for(String type:List.of("GRAMMAR","LISTENING","READING")) {
            var issued=practices.issue(student,type,questions(),Map.of());
            String id=issued.get("practiceId").toString();
            assertFalse(JSON.toJSONString(issued).contains("explanation"));
            assertFalse(JSON.toJSONString(issued).contains("\"answer\""));
            var result=practices.submit(student,type,answer(id,"A"));
            assertEquals(0,((Map<?,?>)result.get("evaluation")).get("score"));
            assertTrue((Boolean)practices.submit(student,type,answer(id,"A")).get("replayed"));
            assertThrows(RequestConflictException.class,()->practices.submit(student,type,answer(id,"B")));
        }
        assertEquals(3,count("learning_record")); assertEquals(3,count("point_record"));
        assertEquals(3,jdbc.queryForObject("select sum(wrong_count) from wrong_question where student_id=?",Integer.class,student));
    }

    @Test void freeSnapshotRejectsForeignExpiredUnknownAndWrongModeWithoutWrites() {
        String id=practices.issue(student,"GRAMMAR",questions(),Map.of()).get("practiceId").toString();
        assertThrows(ResourceNotFoundException.class,()->practices.submit(actor(),"GRAMMAR",answer(id,"B")));
        assertThrows(ResourceNotFoundException.class,()->practices.submit(student,"READING",answer(id,"B")));
        assertThrows(ResourceNotFoundException.class,()->practices.submit(student,"GRAMMAR",answer("unknown","B")));
        var row=JSON.parseObject(jdbc.queryForObject("select result_json from operation_request where student_id=? and scope='FREE_ISSUE:GRAMMAR' and request_id=?",String.class,student,id));
        row.put("expiresAt",0);
        jdbc.update("update operation_request set result_json=? where student_id=? and scope='FREE_ISSUE:GRAMMAR' and request_id=?",row.toJSONString(),student,id);
        assertThrows(IllegalArgumentException.class,()->practices.submit(student,"GRAMMAR",answer(id,"B")));
        assertEquals(0,count("learning_record")); assertEquals(0,count("point_record"));
        assertEquals(0,jdbc.queryForObject("select count(*) from operation_request where student_id=? and scope like 'FREE_SUBMIT:%'",Integer.class,student));
    }

    @Test void freeSubmissionConcurrentAndFailureRecoveryAreAtomic() throws Exception {
        String id=practices.issue(student,"GRAMMAR",questions(),Map.of()).get("practiceId").toString();
        doThrow(new IllegalStateException("simulated award failure")).when(incentives).awardTaskPoints(eq(student),anyString(),isNull(),anyInt());
        assertThrows(IllegalStateException.class,()->practices.submit(student,"GRAMMAR",answer(id,"A")));
        assertEquals(0,count("learning_record")); assertEquals(0,count("wrong_question")); assertEquals(0,count("point_record"));
        assertEquals(0,count("student_knowledge_mastery"));
        assertEquals(40,jdbc.queryForObject("select grammar_score from student_profile where student_id=?",Integer.class,student));
        doCallRealMethod().when(incentives).awardTaskPoints(eq(student),anyString(),isNull(),anyInt());
        concurrent(Collections.nCopies(4,()->practices.submit(student,"GRAMMAR",answer(id,"A"))));
        assertEquals(1,count("learning_record")); assertEquals(1,count("point_record"));
        assertEquals(30,jdbc.queryForObject("select grammar_score from student_profile where student_id=?",Integer.class,student));
    }

    @Test void vocabularyIgnoresClientTotalsAndReplayDoesNotAdvanceSm2() throws Exception {
        Long id=jdbc.queryForObject("select min(id) from word",Long.class);
        String payload=JSON.toJSONString(Map.of("requestId","vocab-once","results",List.of(Map.of("wordId",id,"quality",5)),"completed",true,"knownCount",99,"totalCount",1));
        for(int i=0;i<2;i++) mvc.perform(post("/api/learning/vocabulary/review-result").header("Authorization","Bearer "+jwt.generateToken(student)).contentType("application/json").content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200));
        assertEquals(1,count("learning_record"));
        var record=jdbc.queryForMap("select score,correct_count,total_count from learning_record where student_id=?",student);
        assertNull(record.get("score"));assertNull(record.get("correct_count"));assertNull(record.get("total_count"));
        assertEquals(40,jdbc.queryForObject("select vocabulary_score from student_profile where student_id=?",Integer.class,student));
        assertEquals(1,jdbc.queryForObject("select reps from student_word_review where student_id=? and word_id=?",Integer.class,student,id));
        assertThrows(RequestConflictException.class,()->vocabulary.submit(student,review("vocab-once",List.of(word(id,1)))));
    }

    @Test void vocabularyInvalidBatchHasNoPartialWrites() {
        Long id=jdbc.queryForObject("select min(id) from word",Long.class);
        assertThrows(IllegalArgumentException.class,()->vocabulary.submit(student,review("invalid",List.of(word(id,1),word(999999999,5)))));
        assertEquals(0,count("student_word_review"));assertEquals(0,count("wrong_question"));assertEquals(0,count("learning_record"));
        assertThrows(IllegalArgumentException.class,()->vocabulary.submit(student,review("duplicate",List.of(word(id,1),word(id,5)))));
    }

    @Test void readingGenerationFailureRollsBackTheStartAndAllowsTheSameTaskToRetry() {
        Long planId = plans.generatePlan(manual("合成阅读恢复计划")).getId();
        PlanTask task = task(planId, "READING");
        StartTaskDTO start = new StartTaskDTO(); start.setStudentId(student); start.setTaskId(task.getId());
        doThrow(new demo16.backend.common.PracticeGenerationException("题目生成暂未通过校验，请重新生成"))
                .when(dispatcher).dispatchPrepare(any(PlanTask.class), any(StudentProfile.class));

        assertThrows(demo16.backend.common.PracticeGenerationException.class, () -> learning.startTask(start));
        assertEquals("PENDING", taskMapper.selectByIdAndStudentId(task.getId(), student).getStatus());
        assertEquals(0, jdbc.queryForObject("select count(*) from operation_request where student_id=? and scope in ('TASK_START','FREE_ISSUE:READING')", Integer.class, student));
        assertEquals(0, count("learning_record"));

        TaskResultDTO prepared = new TaskResultDTO(); prepared.setQuestions(questions());
        prepared.setMaterial(Map.of("content", "A synthetic reading passage for transaction recovery."));
        doReturn(prepared).when(dispatcher).dispatchPrepare(any(PlanTask.class), any(StudentProfile.class));
        TaskResultDTO issued = learning.startTask(start);
        assertNotNull(issued.getPracticeId());
        assertEquals("IN_PROGRESS", taskMapper.selectByIdAndStudentId(task.getId(), student).getStatus());
        assertEquals(issued.getPracticeId(), learning.startTask(start).getPracticeId());
        assertEquals(1, jdbc.queryForObject("select count(*) from operation_request where student_id=? and scope='FREE_ISSUE:READING'", Integer.class, student));
        assertEquals(0, count("learning_record"));
    }

    @Test void plannedChoicePracticeUsesIssuedAnswersAndOneTaskReward() throws Exception {
        Long planId=plans.generatePlan(manual("合成任务计划")).getId();
        task(planId,"SPEAKING"); // 保留未完成任务，测试不触发真实模型的整计划反思。
        for (String type:List.of("GRAMMAR","READING","LISTENING")) {
            PlanTask task=task(planId,type);
            var prepared=new TaskResultDTO();prepared.setQuestions(questions());
            doReturn(prepared).when(dispatcher).dispatchPrepare(any(PlanTask.class),any(StudentProfile.class));
            var start=new StartTaskDTO();start.setStudentId(student);start.setTaskId(task.getId());
            var issued=learning.startTask(start);
            assertNotNull(issued.getPracticeId());assertFalse(JSON.toJSONString(issued.getQuestions()).contains("\"answer\""));
            var submit=new SubmitTaskDTO();submit.setStudentId(student);submit.setTaskId(task.getId());submit.setPracticeId(issued.getPracticeId());
            submit.setAnswers(List.of(Map.of("questionId",1,"answer","A","correctAnswer","A")));
            concurrent(Collections.nCopies(4,()->practices.submitTask(student,submit)));
            assertEquals(0,jdbc.queryForObject("select score from learning_record where task_id=? and student_id=?",Integer.class,task.getId(),student));
            assertEquals("COMPLETED",taskMapper.selectByIdAndStudentId(task.getId(),student).getStatus());
            assertThrows(IllegalArgumentException.class,()->practices.submit(student,type,answer(issued.getPracticeId(),"A")));
            assertThrows(ResourceNotFoundException.class,()->practices.submitTask(actor(),submit));
        }
        assertEquals(3,count("learning_record"));assertEquals(3,count("point_record"));
    }

    @Test void plannedVocabularyBindsIssuedWordsAndRejectsLegacyCountSubmission() {
        Long planId=plans.generatePlan(manual("合成词汇任务计划")).getId();
        PlanTask task=task(planId,"VOCABULARY");
        Long id=jdbc.queryForObject("select min(id) from word",Long.class);
        Word material=new Word();material.setId(id);
        vocabulary.issueTask(student,task.getId(),List.of(material));
        var legacy=new SubmitTaskDTO();legacy.setStudentId(student);legacy.setTaskId(task.getId());legacy.setCorrectCount(99);legacy.setTotalCount(1);
        assertThrows(IllegalArgumentException.class,()->learning.submitTask(legacy));
        var invalid=review("wrong-words",List.of(word(id+1,5)));invalid.setTaskId(task.getId());
        assertThrows(IllegalArgumentException.class,()->vocabulary.submit(student,invalid));
        var valid=review("first-request",List.of(word(id,5)));valid.setTaskId(task.getId());
        vocabulary.submit(student,valid);valid.setRequestId("different-request");
        assertTrue((Boolean)vocabulary.submit(student,valid).get("replayed"));
        assertEquals(1,count("learning_record"));assertEquals(0,count("point_record"));
        assertNull(jdbc.queryForObject("select score from learning_record where student_id=?",Integer.class,student));
    }

    @Test void concurrentPlanReplacementKeepsExactlyOneActiveAndValidatesBeforeReplacement() throws Exception {
        plans.generatePlan(manual("原任务"));
        concurrent(Collections.nCopies(4,()->plans.generatePlan(manual("并发任务"))));
        assertEquals(1,jdbc.queryForObject("select count(*) from learning_plan where student_id=? and is_active=1",Integer.class,student));
        var invalid=manual("非法任务");invalid.setSchedule(List.of(Map.of("time","25:90","category","vocab","moduleId","v1","name","非法","duration",-10)));
        assertThrows(IllegalArgumentException.class,()->plans.generatePlan(invalid));
        invalid.setSchedule(List.of());assertThrows(IllegalArgumentException.class,()->plans.generatePlan(invalid));
        assertEquals("并发任务",JSON.parseObject(plans.getTodayPlan(student).getPlanJson()).getJSONArray("schedule").getJSONObject(0).getString("name"));
    }

    @Test void aiPlanFieldsAndAdjustedEvidenceSurviveReloadAndModelMetadataIsIgnored() {
        String today=List.of("周一","周二","周三","周四","周五","周六","周日").get(java.time.LocalDate.now().getDayOfWeek().getValue()-1);
        Map<String,Object> generated=Map.of("planName","AI计划","longTermGoal","考试前巩固基础","milestones",List.of(Map.of("week",1,"focus","语法","target","完成练习")),
                "endDate","2026-12-13","weeklyPlans",List.of(Map.of("week",1,"tasks",List.of(Map.of("day",today,"type","GRAMMAR","detail","练习虚拟语气","duration",10)))));
        doReturn(generated).when(ai).createLearningPlans(any(),any());
        GeneratePlanDTO dto=new GeneratePlanDTO();dto.setStudentId(student);
        var saved=plans.generatePlan(dto);var reloaded=plans.getPlanDetailById(saved.getId(),student);
        assertEquals("考试前巩固基础",reloaded.getLongTermGoal());assertNotNull(reloaded.getMilestones());
        Map<String,Object> adjusted=new LinkedHashMap<>(generated);
        adjusted.put("weeklyPlans",List.of(Map.of("week",1,"tasks",List.of(Map.of("day",today,"type","GRAMMAR","detail","练习虚拟语气","duration",5)))));
        adjusted.put("workflow",Map.of("currentStage","FORGED"));adjusted.put("recommendationEvidence",Map.of("facts",List.of("FORGED")));
        doReturn(adjusted).when(ai).adjustLearningPlans(any(StudentProfile.class),anyMap(),any(AdjustPlanDTO.class));
        ai.adjustLearningPlans(saved.getId(),student,new AIAdjustPlanDTO());
        var data=JSON.parseObject(plans.getPlanDetailById(saved.getId(),student).getPlanJson());
        assertEquals("TASK_EXECUTION",data.getJSONObject("workflow").getString("currentStage"));
        assertEquals("2026-12-13",data.getString("endDate"));
        assertFalse(data.getJSONObject("recommendationEvidence").getJSONArray("facts").isEmpty());
        assertFalse(data.toJSONString().contains("FORGED"));
        assertTrue(data.getJSONArray("weeklyPlans").getJSONObject(0).getJSONArray("tasks").getJSONObject(0).containsKey("recommendationEvidence"));
        assertThrows(RequestConflictException.class,()->updates.revise(saved.getId(),student,reloaded.getPlanJson(),adjusted,false));
    }

    @Test void manualEmptyAndMalformedAdjustmentDoNotReportSuccess() {
        var plan=plans.generatePlan(manual("保留任务"));
        var dto=new AdjustPlanDTO();dto.setAdjustments("");
        assertThrows(IllegalArgumentException.class,()->plans.adjustPlan(plan.getId(),student,dto));
        dto.setAdjustments("{broken");assertThrows(IllegalArgumentException.class,()->plans.adjustPlan(plan.getId(),student,dto));
        dto.setAdjustments("{}");assertThrows(IllegalArgumentException.class,()->plans.adjustPlan(plan.getId(),student,dto));
        assertEquals(JSON.parseObject(plan.getPlanJson()),JSON.parseObject(plans.getTodayPlan(student).getPlanJson()));
    }

    @Test void deletedOrDisabledAccountCannotReuseJwtAndRoleIsReadFromDatabase() throws Exception {
        String token=jwt.generateToken(student,"ADMIN");
        mvc.perform(get("/api/student/list").header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
        jdbc.update("update student set status=0 where id=?",student);
        mvc.perform(get("/api/plan/history/"+student).header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        jdbc.update("update student set status=1 where id=?",student);students.delete(student);
        mvc.perform(post("/api/plan/generate").header("Authorization","Bearer "+token).contentType("application/json").content(JSON.toJSONString(manual("不能保存")))).andExpect(status().isUnauthorized());
        assertEquals(0,count("learning_plan"));
    }

    @Test void concurrentDailyCheckinAwardsOnlyOnce() throws Exception {
        concurrent(Collections.nCopies(4,()->incentives.dailyCheckin(student)));
        assertEquals(1,jdbc.queryForObject("select count(*) from point_record where student_id=? and reason_type='CHECKIN'",Integer.class,student));
        assertEquals(5,incentives.getPoints(student).getTotalPoints().intValue());
    }

    @Test void concurrentJoinHonorsCapacityAndLastLeavePersistsInactive() throws Exception {
        StudyGroup group=incentives.createGroup(student,"审计修复合成组","");
        jdbc.update("update study_group set max_members=2 where id=?",group.getId());
        List<String> actors=List.of(actor(),actor(),actor());
        List<Callable<Boolean>> joins=actors.stream().<Callable<Boolean>>map(id->()->{
            try { incentives.joinGroup(id,group.getInviteCode());return true; }catch(RuntimeException e){return false;}
        }).toList();
        assertEquals(1,concurrent(joins).stream().filter(Boolean::booleanValue).count());
        assertEquals(2,jdbc.queryForObject("select count(*) from study_group_member where group_id=?",Integer.class,group.getId()));
        String joined=jdbc.queryForObject("select student_id from study_group_member where group_id=? and student_id<>?",String.class,group.getId(),student);
        incentives.leaveGroup(joined,group.getId());incentives.leaveGroup(student,group.getId());
        assertEquals(0,jdbc.queryForObject("select is_active from study_group where id=?",Integer.class,group.getId()));
        assertTrue(incentives.getGroupLeaderboard(100).stream().noneMatch(g->g.getId().equals(group.getId())));
        assertThrows(RuntimeException.class,()->incentives.joinGroup(joined,group.getInviteCode()));
    }
}
