package demo16.backend.service.plan;

import com.alibaba.fastjson2.JSON;
import demo16.backend.entity.*;
import demo16.backend.mapper.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PlanTaskMaterializerTest {
    PlanTaskMapper tasks=mock(PlanTaskMapper.class);
    LearningPlanMapper plans=mock(LearningPlanMapper.class);
    PlanTaskMaterializer service=new PlanTaskMaterializer(tasks,plans,mock(StudentMapper.class),mock(LearningRecordMapper.class));
    LearningPlan plan(String json) {
        LearningPlan p=new LearningPlan(); p.setId(1L);p.setStudentId("s1");
        p.setStartDate(LocalDate.of(2026,11,13));p.setEndDate(LocalDate.of(2026,11,22));p.setPlanJson(json);return p;
    }
    @Test void calendarAgreesOnMondayWeeksAndDoesNotIncludeDaysBeforeStart() {
        var p=plan("{\"weeklyPlans\":[{\"week\":1,\"tasks\":[{\"day\":\"周一\",\"type\":\"GRAMMAR\",\"detail\":\"冠词\",\"duration\":10},{\"day\":\"周五\",\"type\":\"GRAMMAR\",\"detail\":\"非谓语\",\"duration\":15}]},{\"week\":2,\"tasks\":[{\"day\":\"周日\",\"type\":\"READING\",\"detail\":\"选词填空\",\"duration\":20}]}]}");
        var rows=service.expand(p);assertEquals(2,rows.size());
        assertEquals("2026-11-13",JSON.parseObject(rows.get(0).getTaskData()).getString("date"));
        assertEquals("2026-11-22",JSON.parseObject(rows.get(1).getTaskData()).getString("date"));
        assertEquals(2,rows.get(1).getWeekNumber()); assertEquals("WORD_BANK",JSON.parseObject(rows.get(1).getTaskData()).getString("mode"));
    }
    @Test void dailyScheduleGetsDifferentIdentitiesAndResyncKeepsCompletedFacts() {
        var p=plan("{\"schedule\":[{\"time\":\"08:15\",\"category\":\"vocab\",\"moduleId\":\"v1\",\"name\":\"名词复数\",\"duration\":10}]}");
        var rows=service.expand(p);assertEquals(10,rows.size());
        assertEquals(10,rows.stream().map(PlanTask::getTaskData).distinct().count());
        for(int i=0;i<rows.size();i++) rows.get(i).setId(i+1L);
        rows.get(0).setStatus("COMPLETED");rows.get(0).setScore(80);
        when(tasks.selectByPlanId(1L)).thenReturn(rows);when(tasks.updateDefinitionOwned(any())).thenReturn(1);
        when(plans.updatePlanProgressOwned(1L,"s1",10)).thenReturn(1);
        service.synchronize(p);
        verify(tasks,never()).insertTask(any());verify(tasks,times(9)).updateDefinitionOwned(any());
        assertEquals("COMPLETED",rows.get(0).getStatus());assertEquals(80,rows.get(0).getScore());
        assertEquals(10,p.getProgress());
    }
}
