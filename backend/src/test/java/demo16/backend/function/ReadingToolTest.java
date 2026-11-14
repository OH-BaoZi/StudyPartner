package demo16.backend.function;

import com.alibaba.fastjson2.JSON;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.service.learning.ObjectiveContentService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReadingToolTest {
    private final ObjectiveContentService content = mock(ObjectiveContentService.class);
    private final ReadingTool tool = new ReadingTool();

    private PlanTask task() {
        ReflectionTestUtils.setField(tool, "objectiveContent", content);
        PlanTask task = new PlanTask(); task.setId(5L); task.setTaskType("READING");
        task.setTaskTitle("科技类文章阅读"); return task;
    }

    @Test void newTasksRequestAFullAiArticleWithoutPinningAnyLibraryPassage() {
        PlanTask task = task();
        StudentProfile profile = new StudentProfile(); profile.setExamType("CET4");
        when(content.generate(eq("READING"), eq(task.getTaskTitle()), same(profile), isNull()))
                .thenReturn(JSON.parseObject("{\"passage\":\"A newly generated science article.\",\"questions\":[{\"stem\":\"What changed?\"}],\"sourceMode\":\"AI_GENERATED\"}"));
        var result = tool.prepare(task, profile);
        LearningMaterial material = (LearningMaterial) result.getMaterial();
        assertEquals("A newly generated science article.", material.getContent());
        assertEquals("AI_GENERATED", material.getSource());
        assertEquals(1, result.getQuestions().size());
        verify(content).generate("READING", task.getTaskTitle(), profile, null);
    }

    @Test void anUnavailableModelDoesNotSilentlyReplaceTheTaskWithAFixedPassage() {
        PlanTask task = task();
        when(content.generate(eq("READING"), anyString(), isNull(), isNull()))
                .thenThrow(new PracticeGenerationException("阅读生成等待超时，请重新生成"));
        assertThrows(PracticeGenerationException.class, () -> tool.prepare(task, null));
        verify(content).generate("READING", task.getTaskTitle(), null, null);
    }
}
