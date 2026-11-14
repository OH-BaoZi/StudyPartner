package demo16.backend.controller;

import demo16.backend.common.GlobalExceptionHandler;
import demo16.backend.config.JwtAuthenticationInterceptor;
import demo16.backend.config.WebConfig;
import demo16.backend.entity.Student;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.student.AvatarStorageService;
import demo16.backend.service.student.StudentAvatarService;
import demo16.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(StudentAvatarController.class)
@Import({CurrentUser.class, WebConfig.class, JwtAuthenticationInterceptor.class, GlobalExceptionHandler.class})
class StudentAvatarControllerTest {
    @Autowired MockMvc mvc;
    @MockBean StudentAvatarService avatars;
    @MockBean AvatarStorageService storage;
    @MockBean JwtUtil jwt;
    @MockBean demo16.backend.mapper.StudentMapper students;
    private static final String FILE_NAME = "a".repeat(32) + ".png";

    @Test
    void uploadRequiresLogin() throws Exception {
        mvc.perform(multipart("/api/student/avatar").file(file()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(avatars, storage);
    }

    @Test
    void uploadIgnoresForgedStudentIdAndNeverReturnsPassword() throws Exception {
        when(jwt.validateToken("valid-token")).thenReturn(true);
        when(jwt.getStudentIdFromToken("valid-token")).thenReturn("student-a");
        when(jwt.getRoleFromToken("valid-token")).thenReturn(Student.ROLE_STUDENT);
        var student = new Student();
        student.setId("student-a");
        student.setStatus(1);
        student.setRole(Student.ROLE_STUDENT);
        when(students.selectById("student-a")).thenReturn(student);
        student.setPassword("never-return-this");
        student.setAvatarUrl(AvatarStorageService.URL_PREFIX + FILE_NAME);
        when(avatars.updateAvatar(eq("student-a"), any())).thenReturn(student);
        mvc.perform(multipart("/api/student/avatar").file(file()).param("studentId", "student-b")
                        .header("Authorization", "Bearer valid-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value("student-a"))
                .andExpect(jsonPath("$.data.avatarUrl").value(AvatarStorageService.URL_PREFIX + FILE_NAME))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        verify(avatars).updateAvatar(eq("student-a"), any());
    }

    @Test
    void normalizedAvatarCanBeReadWithoutBearerToken() throws Exception {
        when(storage.load(FILE_NAME)).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));
        mvc.perform(get(AvatarStorageService.URL_PREFIX + FILE_NAME))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new byte[]{1, 2, 3}));
        verifyNoInteractions(jwt, avatars);
    }

    @Test
    void publicImagePathDoesNotOpenStudentProfile() throws Exception {
        mvc.perform(get("/api/student/student-b")).andExpect(status().isUnauthorized());
        verifyNoInteractions(avatars, storage);
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "avatar.png", "image/png", new byte[]{1});
    }
}
