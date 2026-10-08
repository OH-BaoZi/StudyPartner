package demo16.backend.controller;

import demo16.backend.dto.QuizSubmitDTO;
import demo16.backend.dto.UploadDiagnoseDTO;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.ChatService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatControllerSecurityTest {

    @Mock
    private ChatService chatService;
    @Mock
    private CurrentUser currentUser;
    @InjectMocks
    private ChatController controller;

    @Test
    void overwritesClientIdentityForFileAndQuizEndpoints() {
        when(currentUser.requiredStudentId()).thenReturn("TOKEN_STUDENT");
        UploadDiagnoseDTO upload = new UploadDiagnoseDTO();
        upload.setStudentId("OTHER_STUDENT");
        QuizSubmitDTO quiz = new QuizSubmitDTO();
        quiz.setStudentId("OTHER_STUDENT");

        controller.uploadAndDiagnose(upload);
        assertEquals("TOKEN_STUDENT", upload.getStudentId());

        upload.setStudentId("OTHER_STUDENT");
        controller.uploadFile(upload);
        assertEquals("TOKEN_STUDENT", upload.getStudentId());

        controller.submitQuiz(quiz);
        assertEquals("TOKEN_STUDENT", quiz.getStudentId());
    }

    @Test
    void scopesHistoryLookupToAuthenticatedStudent() {
        when(currentUser.requiredStudentId()).thenReturn("TOKEN_STUDENT");
        controller.getHistory("session-from-client");
        verify(chatService).getHistory("TOKEN_STUDENT", "session-from-client");
    }
}
