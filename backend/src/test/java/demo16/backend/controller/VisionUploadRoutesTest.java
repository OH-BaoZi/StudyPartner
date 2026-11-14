package demo16.backend.controller;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.ai.client.AiModelClient;
import demo16.backend.ai.client.VisionModelClient;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.application.student.StudentProfileService;
import demo16.backend.common.ContentSafetyService;
import demo16.backend.common.GlobalExceptionHandler;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.AI.AIService;
import demo16.backend.service.AI.BusinessAiService;
import demo16.backend.application.learning.LearningRecordService;
import demo16.backend.service.PlanReflectionService;
import demo16.backend.service.RAG.RAGService;
import demo16.backend.service.RAG.RetrievalResult;
import demo16.backend.service.chat.ChatHistoryService;
import demo16.backend.service.impl.ChatServiceImpl;
import demo16.backend.service.impl.DiagnosisServiceImpl;
import demo16.backend.service.wrong.QuestionImageValidator;
import demo16.backend.service.wrong.WrongQuestionDraftService;
import demo16.backend.service.wrong.WrongQuestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/** 用真实控制器、业务与视觉客户端验证上传路由；仅替换外部模型响应和持久层。 */
class VisionUploadRoutesTest {
    private static final String RECOGNIZE_ROUTE = "/api/wrong-questions/recognize";
    private static final String VISIBLE_TEXT = "If she ___ here, she would help us. A. is B. were C. will be D. has been";
    private final AtomicInteger visionCalls = new AtomicInteger();
    private String visionContent = VISIBLE_TEXT;
    private HttpStatus visionStatus = HttpStatus.OK;
    private MockMvc mvc;
    private AiModelClient textModel;
    private BusinessAiService business;
    private StudentProfileService profiles;
    private DiagnosisHistoryService diagnoses;
    private ChatHistoryService chats;
    private WrongQuestionService questions;
    private WrongQuestionDraftService drafts;
    private LearningRecordService records;
    private PlanReflectionService reflection;

    @BeforeEach void setUp() {
        WebClient web = WebClient.builder().baseUrl("https://api.deepseek.com")
                .exchangeFunction(request -> {
                    visionCalls.incrementAndGet();
                    assertEquals("https://api.deepseek.com/chat/completions", request.url().toString());
                    var sent = new MockClientHttpRequest(request.method(), request.url());
                    return request.writeTo(sent, ExchangeStrategies.withDefaults())
                            .then(reactor.core.publisher.Mono.defer(sent::getBodyAsString)).map(raw -> {
                                JSONObject body = JSON.parseObject(raw);
                                assertEquals("deepseek-flash", body.getString("model"));
                                assertEquals("disabled", body.getJSONObject("thinking").getString("type"));
                                assertTrue(body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
                                        .getJSONObject(0).getJSONObject("image_url").getString("url").startsWith("data:image/"));
                                return ClientResponse.create(visionStatus).header("Content-Type", "application/json")
                                        .body(JSON.toJSONString(Map.of("choices", List.of(Map.of("finish_reason", "stop",
                                                "message", Map.of("content", visionContent)))))).build();
                            });
                }).build();
        VisionModelClient vision = new VisionModelClient(web);
        ReflectionTestUtils.setField(vision, "provider", "deepseek");
        ReflectionTestUtils.setField(vision, "model", "deepseek-flash");
        ReflectionTestUtils.setField(vision, "timeoutSeconds", 5L);
        var validator = new QuestionImageValidator();
        AIService ai = new AIService();
        textModel = mock(AiModelClient.class);
        business = mock(BusinessAiService.class);
        ReflectionTestUtils.setField(ai, "visionModelClient", vision);
        ReflectionTestUtils.setField(ai, "imageValidator", validator);
        ReflectionTestUtils.setField(ai, "aiModelClient", textModel);
        ReflectionTestUtils.setField(ai, "businessAiService", business);
        var user = mock(CurrentUser.class);
        when(user.requiredStudentId()).thenReturn("TOKEN_STUDENT");
        ReflectionTestUtils.setField(ai, "currentUser", user);

        var diagnosis = new DiagnosisServiceImpl();
        profiles = mock(StudentProfileService.class);
        diagnoses = mock(DiagnosisHistoryService.class);
        ReflectionTestUtils.setField(diagnosis, "aiService", ai);
        ReflectionTestUtils.setField(diagnosis, "studentProfileService", profiles);
        ReflectionTestUtils.setField(diagnosis, "diagnosisHistoryService", diagnoses);
        var diagnosisController = new DiagonsisController();
        ReflectionTestUtils.setField(diagnosisController, "diagnosisService", diagnosis);
        ReflectionTestUtils.setField(diagnosisController, "currentUser", user);

        var chat = new ChatServiceImpl();
        chats = mock(ChatHistoryService.class);
        when(chats.getByStudentAndSession(anyString(), anyString())).thenReturn(List.of());
        var rag = mock(RAGService.class);
        when(rag.retrieveWithTrace(anyString(), isNull())).thenReturn(new RetrievalResult());
        ReflectionTestUtils.setField(chat, "aIService", ai);
        ReflectionTestUtils.setField(chat, "diagnosisService", diagnosis);
        ReflectionTestUtils.setField(chat, "chatHistoryService", chats);
        ReflectionTestUtils.setField(chat, "ragService", rag);
        ReflectionTestUtils.setField(chat, "contentSafetyService", new ContentSafetyService());
        var chatController = new ChatController();
        ReflectionTestUtils.setField(chatController, "chatService", chat);
        ReflectionTestUtils.setField(chatController, "currentUser", user);

        var wrong = new WrongQuestionController();
        questions = mock(WrongQuestionService.class);
        drafts = mock(WrongQuestionDraftService.class);
        ReflectionTestUtils.setField(wrong, "visionModelClient", vision);
        ReflectionTestUtils.setField(wrong, "imageValidator", validator);
        ReflectionTestUtils.setField(wrong, "currentUser", user);
        ReflectionTestUtils.setField(wrong, "wrongQuestionService", questions);
        ReflectionTestUtils.setField(wrong, "draftService", drafts);
        var plan = new PlanController();
        records = mock(LearningRecordService.class);
        reflection = mock(PlanReflectionService.class);
        ReflectionTestUtils.setField(plan, "aIService", ai);
        ReflectionTestUtils.setField(plan, "currentUser", user);
        ReflectionTestUtils.setField(plan, "learningRecordService", records);
        ReflectionTestUtils.setField(plan, "planReflectionService", reflection);
        var operationService=mock(demo16.backend.service.chat.OperationRequestService.class);
        var requestMapper=mock(demo16.backend.mapper.OperationRequestMapper.class);
        var completion=mock(demo16.backend.service.learning.TaskCompletionService.class);
        var expressions=new demo16.backend.service.learning.ExpressionSubmissionService(operationService,requestMapper,records,completion,reflection,ai,mock(demo16.backend.function.SpeakingTool.class));
        ReflectionTestUtils.setField(plan,"expressions",expressions);
        var issued=new demo16.backend.entity.OperationRequest(); issued.setStatus("COMPLETED");
        issued.setResultJson("{\"expiresAt\":9999999999999,\"content\":{\"title\":\"可信写作题\",\"detail\":\"根据可见题目作答\"}}");
        when(requestMapper.select(any())).thenReturn(issued);
        when(operationService.claim(anyString(),anyString(),anyString(),anyString(),eq(false)))
                .thenReturn(new demo16.backend.service.chat.OperationRequestService.Claim(new demo16.backend.entity.OperationRequest(),false));
        when(records.insert(any())).thenReturn(1);
        mvc = MockMvcBuilders.standaloneSetup(wrong, diagnosisController, chatController, plan)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @ParameterizedTest @ValueSource(strings = {"png", "jpeg"})
    void recognitionReturnsEditableDraftWithoutWritingAnything(String format) throws Exception {
        visionContent = "{\"stem\":\"Visible question\",\"correctAnswer\":null}";
        JSONObject response = upload(RECOGNIZE_ROUTE, image(format));
        assertEquals(200, response.getIntValue("code"));
        assertEquals("UNVERIFIED_DRAFT", response.getJSONObject("data").getString("answerAuthority"));
        assertNull(response.getJSONObject("data").get("correctAnswer"));
        assertEquals(1, visionCalls.get());
        verifyNoInteractions(questions, drafts, profiles, diagnoses, chats, textModel, business);
    }

    @ParameterizedTest @CsvSource({
            "/api/diagonsis/uploadfile,png", "/api/chat/upload,png", "/api/chat/upload-file,png",
            "/api/diagonsis/uploadfile,jpeg", "/api/chat/upload,jpeg", "/api/chat/upload-file,jpeg"})
    void ocrReachesEveryUploadRouteWithAuthenticatedIdentity(String route, String format) throws Exception {
        when(textModel.chat(anyList(), isNull(), eq("none"), anyDouble(), eq(true))).thenAnswer(call -> {
            List<Map<String, Object>> messages = call.getArgument(0);
            assertTrue(messages.get(1).get("content").toString().contains(VISIBLE_TEXT));
            assertTrue(messages.get(1).get("content").toString().contains("TOKEN_STUDENT"));
            return new AiModelClient.AiModelResponse(true, "stop", "{\"success\":true,\"grammarScore\":65}",
                    Map.of(), List.of(), false, null);
        });
        when(business.chat(eq("TOKEN_STUDENT"), eq("general"), anyString(), contains(VISIBLE_TEXT)))
                .thenReturn(Map.of("success", true, "content", "Visible question explanation"));
        JSONObject response = upload(route, image(format));
        assertEquals(200, response.getIntValue("code"), response.toJSONString());
        assertEquals(1, visionCalls.get());
        if (route.equals("/api/chat/upload-file")) {
            assertEquals("Visible question explanation", response.getJSONObject("data").getString("content"));
            verifyNoInteractions(textModel, profiles, diagnoses);
        } else {
            verify(profiles).save(argThat(profile -> "TOKEN_STUDENT".equals(profile.getStudentId()) && profile.getGrammarScore() == 65));
            verify(diagnoses).save(argThat(history -> "TOKEN_STUDENT".equals(history.getStudentId())));
            verifyNoInteractions(business);
        }
    }

    @ParameterizedTest @ValueSource(strings = {"/api/diagonsis/uploadfile", "/api/chat/upload", "/api/chat/upload-file"})
    void ocrRateLimitStopsDownstreamGenerationAndAllWrites(String route) throws Exception {
        visionStatus = HttpStatus.TOO_MANY_REQUESTS;
        assertEquals(400, upload(route, image("png")).getIntValue("code"));
        assertEquals(1, visionCalls.get());
        verifyNoInteractions(profiles, diagnoses, chats, textModel, business);
    }

    @ParameterizedTest @ValueSource(strings = {"/api/diagonsis/uploadfile", "/api/chat/upload", "/api/chat/upload-file"})
    void blankOcrStopsDiagnosisAndConversation(String route) throws Exception {
        visionContent = " ";
        assertEquals(400, upload(route, image("png")).getIntValue("code"));
        verifyNoInteractions(profiles, diagnoses, chats, textModel, business);
    }

    @ParameterizedTest @ValueSource(strings = {"/api/wrong-questions/recognize", "/api/diagonsis/uploadfile", "/api/chat/upload", "/api/chat/upload-file"})
    void fakeImageIsRejectedLocallyAtEveryRoute(String route) throws Exception {
        assertEquals(400, upload(route, new MockMultipartFile("file", "fake.png", "image/png", "not PNG".getBytes())).getIntValue("code"));
        assertEquals(0, visionCalls.get());
        verifyNoInteractions(questions, drafts, profiles, diagnoses, chats, textModel, business);
    }

    @Test void badRecognitionJsonAndRateLimitNeverCreateQuestion() throws Exception {
        visionContent = "not JSON";
        assertEquals(400, upload(RECOGNIZE_ROUTE, image("png")).getIntValue("code"));
        visionStatus = HttpStatus.TOO_MANY_REQUESTS;
        assertTrue(upload(RECOGNIZE_ROUTE, image("png")).getString("message").contains("繁忙"));
        assertEquals(2, visionCalls.get());
        verifyNoInteractions(questions, drafts, profiles, diagnoses, chats, textModel, business);
    }

    @ParameterizedTest @ValueSource(strings = {"png", "jpeg"})
    void homeworkVerificationUsesVisibleImageTextAndAuthenticatedStudent(String format) throws Exception {
        when(textModel.chat(anyList(), isNull(), eq("none"), anyDouble(), eq(true))).thenAnswer(call -> {
            List<Map<String, Object>> messages = call.getArgument(0);
            assertTrue(messages.get(1).get("content").toString().contains(VISIBLE_TEXT));
            return new AiModelClient.AiModelResponse(true, "stop",
                    "{\"completed\":true,\"score\":70,\"completionRate\":100,\"feedback\":\"可见内容反馈\"}",
                    Map.of(), List.of(), false, null);
        });
        JSONObject response = upload("/api/plan/verify-submission", image(format));
        assertEquals(200, response.getIntValue("code"));
        assertTrue(response.getJSONObject("data").getBooleanValue("completed"));
        verify(records).insert(argThat(record -> "TOKEN_STUDENT".equals(record.getStudentId()) && record.getScore() == 70));
        verify(reflection).updateFromTaskResult(eq("TOKEN_STUDENT"), anyString(), eq(70));
        assertEquals(1, visionCalls.get());
    }

    @ParameterizedTest @ValueSource(strings = {"rate-limit", "blank-ocr", "fake-image"})
    void homeworkOcrFailuresNeverBecomeCompletedWork(String failure) throws Exception {
        if (failure.equals("rate-limit")) visionStatus = HttpStatus.TOO_MANY_REQUESTS;
        if (failure.equals("blank-ocr")) visionContent = " ";
        var file = failure.equals("fake-image")
                ? new MockMultipartFile("file", "fake.png", "image/png", "not PNG".getBytes()) : image("png");
        JSONObject response = upload("/api/plan/verify-submission", file);
        assertNotEquals(200, response.getIntValue("code"));
        assertNull(response.get("data"));
        assertEquals(failure.equals("fake-image") ? 0 : 1, visionCalls.get());
        verifyNoInteractions(records, reflection, profiles, diagnoses, chats, textModel, business);
    }

    private JSONObject upload(String path, MockMultipartFile file) throws Exception {
        return JSON.parseObject(mvc.perform(multipart(path).file(file)
                .param("studentId", "FORGED_OTHER_STUDENT").param("sessionId", "upload-session")
                .param("practiceId","11111111-1111-1111-1111-111111111111")
                .param("description", "请根据图片内容分析").param("examType", "CET4"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private MockMultipartFile image(String format) throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), format, output);
        return new MockMultipartFile("file", "fixture." + format, "image/" + format, output.toByteArray());
    }
}
