package demo16.backend.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import demo16.backend.common.DiagnosisState;
import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.entity.DiagnosisSession;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.DiagnosisSessionMapper;
import demo16.backend.service.AI.AiService4Diagnosis;
import demo16.backend.service.impl.DiagnosisFlowServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatDiagnosisRetentionTest {
    private static final List<String> SCORE_FIELDS = List.of("vocabularyScore", "grammarScore",
            "readingScore", "listeningScore", "writingScore", "speakingScore");

    private final DiagnosisFlowServiceImpl service = new DiagnosisFlowServiceImpl();
    private final DiagnosisSessionMapper sessions = mock(DiagnosisSessionMapper.class);
    private final DiagnosisService diagnosis = mock(DiagnosisService.class);
    private final DiagnosisSession session = new DiagnosisSession();
    private final AtomicReference<JSONObject> sent = new AtomicReference<>();
    private StudentProfile previous;

    @BeforeEach
    void setup() {
        previous = new StudentProfile();
        previous.setStudentId("s1");
        for (String field : SCORE_FIELDS) ReflectionTestUtils.setField(previous, field, 60);
        previous.setListeningScore(0);
        previous.setSpeakingScore(null);
        session.setId(1L);
        session.setStudentId("s1");
        session.setSessionId("session");
        session.setCurrentState(DiagnosisState.ASK_CURRENT_LEVEL.name());
        session.setCollectedData("{\"examType\":\"CET4\",\"targetScore\":500}");
        when(sessions.selectBySessionId("session")).thenReturn(session);
        when(diagnosis.getStudentProfile("s1")).thenAnswer(call -> previous);
        ReflectionTestUtils.setField(service, "sessionMapper", sessions);
        ReflectionTestUtils.setField(service, "diagnosisService", diagnosis);
    }

    @ParameterizedTest
    @ValueSource(strings = {"vocabularyScore", "grammarScore", "readingScore", "listeningScore",
            "writingScore", "speakingScore"})
    void changesOnlyTheMentionedAbilityAndPreservesOmittedZeroAndUnknownScores(String field) {
        StudentProfile result = diagnose(Map.of(field, 77), "这一项是77分，其他不修改");

        assertEquals(77, ReflectionTestUtils.getField(result, field));
        for (String other : SCORE_FIELDS) {
            if (!other.equals(field)) {
                assertEquals(ReflectionTestUtils.getField(previous, other),
                        ReflectionTestUtils.getField(result, other), other);
            }
        }
        assertNotEquals(77, ReflectionTestUtils.getField(previous, field));
    }

    @Test
    void unknownAbilitiesAreNotTurnedIntoZeroBeforeSaving() {
        Map<String, Object> unknown = new LinkedHashMap<>();
        for (String field : SCORE_FIELDS) unknown.put(field, null);

        StudentProfile result = diagnose(unknown, "各项都不清楚，保持原状");

        for (String field : SCORE_FIELDS) {
            assertEquals(ReflectionTestUtils.getField(previous, field),
                    ReflectionTestUtils.getField(result, field), field);
            assertNull(JSON.parseObject(session.getCollectedData()).get(field), field);
        }
        String prompt = sent.get().getJSONArray("messages").getJSONObject(1).getString("content");
        assertTrue(prompt.contains("必须填null或省略，不得填0"));
        assertFalse(prompt.contains("相关数值字段必须填0；不要填null"));
    }

    @Test
    void anExplicitZeroStillReplacesThePreviousScore() {
        StudentProfile result = diagnose(Map.of("readingScore", 0), "阅读0分");

        assertEquals(0, result.getReadingScore());
        assertEquals(60, previous.getReadingScore());
    }

    @Test
    void firstDiagnosisKeepsTheZeroStartingPointForUnmentionedAbilities() {
        previous = null;

        StudentProfile result = diagnose(Map.of("readingScore", 77), "阅读77分，其他不清楚");

        assertEquals(77, result.getReadingScore());
        for (String field : SCORE_FIELDS) {
            if (!field.equals("readingScore")) assertEquals(0, ReflectionTestUtils.getField(result, field), field);
        }
    }

    @Test
    void completionRetainsTheLatestScoreInsteadOfTheScoreAtSessionStart() {
        answer(Map.of("readingScore", 77), "阅读77分");
        previous.setGrammarScore(86);

        StudentProfile result = service.completeDiagnosis("s1", "session");

        assertEquals(77, result.getReadingScore());
        assertEquals(86, result.getGrammarScore());
    }

    @Test
    void explicitOverallAverageStillFillsMissingComponents() {
        StudentProfile result = diagnose(Map.of("averageScore", 50, "readingScore", 77),
                "整体平均50分，阅读77分");

        assertEquals(77, result.getReadingScore());
        for (String field : SCORE_FIELDS) {
            if (!field.equals("readingScore")) assertEquals(50, ReflectionTestUtils.getField(result, field), field);
        }
    }

    @Test
    void anotherStudentsSessionCannotBeReadOrCompleted() {
        session.setStudentId("other");

        assertThrows(IllegalArgumentException.class, () -> service.processDiagnosisStep(request("阅读77分")));
        assertThrows(IllegalArgumentException.class, () -> service.completeDiagnosis("s1", "session"));

        verifyNoInteractions(diagnosis);
        verify(sessions, never()).update(any());
    }

    private StudentProfile diagnose(Map<String, Object> extracted, String content) {
        answer(extracted, content);
        StudentProfile result = service.completeDiagnosis("s1", "session");
        verify(diagnosis).saveStudentProfile(result);
        return result;
    }

    private void answer(Map<String, Object> extracted, String content) {
        String parsed = JSON.toJSONString(Map.of("success", true, "extracted", extracted),
                JSONWriter.Feature.WriteNulls);
        String response = JSON.toJSONString(Map.of("choices", List.of(
                Map.of("message", Map.of("content", parsed)))));
        WebClient web = WebClient.builder().baseUrl("http://diagnosis.test")
                .exchangeFunction(request -> {
                    var written = new MockClientHttpRequest(request.method(), request.url());
                    return request.writeTo(written, ExchangeStrategies.withDefaults())
                            .then(Mono.defer(written::getBodyAsString)).map(body -> {
                                sent.set(JSON.parseObject(body));
                                return ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                                        .body(response).build();
                            });
                }).build();
        AiService4Diagnosis ai = new AiService4Diagnosis();
        ReflectionTestUtils.setField(ai, "webClient", web);
        ReflectionTestUtils.setField(ai, "model", "test-model");
        ReflectionTestUtils.setField(service, "aiService4Diagnosis", ai);
        service.processDiagnosisStep(request(content));
        assertEquals("enabled", sent.get().getJSONObject("thinking").getString("type"));
        assertEquals("json_object", sent.get().getJSONObject("response_format").getString("type"));
    }

    private ChatRequestDTO request(String content) {
        ChatRequestDTO request = new ChatRequestDTO();
        request.setStudentId("s1");
        request.setSessionId("session");
        request.setContent(content);
        return request;
    }
}
