package demo16.backend.controller;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.learning.ExpressionSubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SpeakingEvaluationTest {
 @Test void authenticatedFacadePassesOnlyIssuedIdTranscriptTaskAndDuration() {
  var controller=new LearningController(); var user=mock(CurrentUser.class);
  var expressions=mock(ExpressionSubmissionService.class);
  ReflectionTestUtils.setField(controller,"currentUser",user);
  ReflectionTestUtils.setField(controller,"expressions",expressions);
  when(user.requiredStudentId()).thenReturn("trusted");
  when(expressions.speaking("trusted","practice",7L,"I enjoy reading.",0)).thenReturn(Map.of("recordSaved",true));
  var body=Map.<String,Object>of("studentId","forged","overallScore",100,"pronunciationScore",100,
    "practiceId","practice","taskId",7,"duration",0,"transcript","I enjoy reading.");
  assertEquals(true,((Map<?,?>)controller.evaluateSpeaking(body).getData()).get("recordSaved"));
  verify(expressions).speaking("trusted","practice",7L,"I enjoy reading.",0);
 }
 @Test void legacyClientScoringCannotWrite() {
  var service=new demo16.backend.service.impl.LearningServiceImpl(null,null);
  assertThrows(IllegalArgumentException.class,()->service.submitSpeech(new demo16.backend.dto.SpeechSubmissionDTO()));
 }
}
