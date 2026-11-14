package demo16.backend.security;

import demo16.backend.config.JwtAuthenticationInterceptor;
import demo16.backend.entity.Student;
import demo16.backend.mapper.StudentMapper;
import demo16.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountSecurityTest {
    @Test void rejectsWeakOrTruncatedPasswords() {
        assertThrows(IllegalArgumentException.class,()->PasswordPolicy.validate("x"));
        assertThrows(IllegalArgumentException.class,()->PasswordPolicy.validate(null));
        assertThrows(IllegalArgumentException.class,()->PasswordPolicy.validate("中".repeat(25)));
        assertDoesNotThrow(()->PasswordPolicy.validate("valid-pass-2026"));
        assertDoesNotThrow(()->PasswordPolicy.validate("a".repeat(72)));
    }
    @Test void signedTokenCannotAuthenticateMissingOrDisabledAccount() throws Exception {
        var jwt=mock(JwtUtil.class);var students=mock(StudentMapper.class);var auth=new JwtAuthenticationInterceptor();
        ReflectionTestUtils.setField(auth,"jwtUtil",jwt);ReflectionTestUtils.setField(auth,"studentMapper",students);
        when(jwt.validateToken("signed")).thenReturn(true);when(jwt.getStudentIdFromToken("signed")).thenReturn("owner");
        var request=new MockHttpServletRequest();request.addHeader("Authorization","Bearer signed");
        var response=new MockHttpServletResponse();assertFalse(auth.preHandle(request,response,new Object()));assertEquals(401,response.getStatus());
        var student=new Student();student.setId("owner");student.setStatus(0);when(students.selectById("owner")).thenReturn(student);
        response=new MockHttpServletResponse();assertFalse(auth.preHandle(request,response,new Object()));assertEquals(401,response.getStatus());
        student.setStatus(1);student.setRole("STUDENT");when(jwt.getRoleFromToken("signed")).thenReturn("ADMIN");
        assertTrue(auth.preHandle(request,new MockHttpServletResponse(),new Object()));assertEquals("STUDENT",request.getAttribute("role"));
    }
}
