package demo16.backend.ai;

import com.alibaba.fastjson2.JSON;
import demo16.backend.service.AI.AIService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class WritingTopicGenerationTest {
    private static final String INVITATION_TASK = "完成写作训练（写一封简短邀请函，使用连接词和2种句式）";

    private Map<String, Object> response(String detail) {
        return Map.of("success", true, "content", JSON.toJSONString(Map.of(
                "title", "写作练习", "detail", detail, "requirements", List.of("覆盖题目要求"))));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "完成写作训练（写一封简短邀请函，使用连接词和2种句式）|SMALL_ESSAY",
            "完成写作训练（写一篇议论文，使用2种句式）|FULL_ESSAY",
            "完成写作训练（句式升级练习）|SENTENCE_UPGRADE",
            "完成写作训练（句子改写）|SENTENCE_UPGRADE",
            "完成写作训练（范文精读）|MODEL_READING",
            "完成写作训练（CET4议论文段落写作）|PARAGRAPH",
            "IELTS Task 1 图表描述|SMALL_ESSAY"
    })
    void derivesModeFromTheExerciseAndKeepsTheOriginalTaskInThePrompt(String task, String mode) {
        AIService service = spy(new AIService());
        doReturn(response("请按要求完成练习。")).when(service).callChatAPI(anyString());

        Map<String, Object> result = service.generateWritingTopic(null, task);

        assertEquals(true, result.get("success"));
        assertEquals(mode, result.get("mode"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(service).callChatAPI(prompt.capture());
        assertTrue(prompt.getValue().contains(task));
    }

    @Test
    void eachRegenerationCallsTheModelWithThePreviousMaterial() {
        AIService service = spy(new AIService());
        doReturn(response("邀请朋友参加英语角。"), response("邀请同学参加读书会。"), response("邀请外教参加音乐节。"))
                .when(service).callChatAPI(anyString());

        Map<String, Object> first = service.generateWritingTopic(null, INVITATION_TASK);
        Map<String, Object> second = service.generateWritingTopic(null, INVITATION_TASK, first.get("detail").toString());
        Map<String, Object> third = service.generateWritingTopic(null, INVITATION_TASK, second.get("detail").toString());

        assertEquals("邀请同学参加读书会。", second.get("detail"));
        assertEquals("邀请外教参加音乐节。", third.get("detail"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(service, times(3)).callChatAPI(prompt.capture());
        assertTrue(prompt.getAllValues().get(1).contains("邀请朋友参加英语角。"));
        assertTrue(prompt.getAllValues().get(2).contains("邀请同学参加读书会。"));
    }

    @Test
    void reportsRepeatedContentWithoutPretendingALocalTemplateIsANewQuestion() {
        AIService service = spy(new AIService());
        doReturn(response("Write an invitation to the English club.")).when(service).callChatAPI(anyString());

        Map<String, Object> result = service.generateWritingTopic(null, INVITATION_TASK, "Write an invitation\n to the English club.");

        assertEquals(false, result.get("success"));
        assertTrue(result.get("message").toString().contains("相同题目"));
        assertFalse(result.containsKey("detail"));
        verify(service, times(1)).callChatAPI(anyString());
    }

    @Test
    void unavailableModelReturnsAnExplicitInvitationTemplate() {
        AIService service = spy(new AIService());
        doReturn(Map.of("success", false)).when(service).callChatAPI(anyString());

        Map<String, Object> result = service.generateWritingTopic(null, INVITATION_TASK);

        assertEquals("LOCAL_TEMPLATE", result.get("source"));
        assertEquals("SMALL_ESSAY", result.get("mode"));
        assertTrue(result.get("detail").toString().contains("邀请函"));
        assertNotNull(result.get("message"));
    }
    @Test void paragraphTaskCannotBeExpandedIntoAFullEssay() {
        AIService service=spy(new AIService());
        doReturn(response("请写一篇150-250词的三段式文章。" )).when(service).callChatAPI(anyString());
        var result=service.generateWritingTopic(null,"CET4议论文段落写作");
        assertEquals("PARAGRAPH",result.get("mode"));
        assertEquals("LOCAL_TEMPLATE",result.get("source"));
        assertTrue(result.get("detail").toString().contains("只写一个"));
    }

    @Test
    void rejectsOversizedInputBeforeCallingTheModel() {
        AIService service = spy(new AIService());

        assertThrows(IllegalArgumentException.class, () -> service.generateWritingTopic(null, "x".repeat(1001), null));
        assertThrows(IllegalArgumentException.class, () -> service.generateWritingTopic(null, INVITATION_TASK, "x".repeat(501)));
        verify(service, never()).callChatAPI(anyString());
    }
}
