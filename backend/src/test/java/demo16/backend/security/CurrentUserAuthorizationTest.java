package demo16.backend.security;

import demo16.backend.common.ForbiddenException;
import demo16.backend.entity.Student;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurrentUserAuthorizationTest {

    @Test
    void studentCannotAccessAnotherStudent() {
        MockHttpServletRequest request = request("student-a", Student.ROLE_STUDENT);
        CurrentUser currentUser = new CurrentUser(request);

        assertDoesNotThrow(() -> currentUser.requireSelfOrAdmin("student-a"));
        assertThrows(ForbiddenException.class,
                () -> currentUser.requireSelfOrAdmin("student-b"));
        assertThrows(ForbiddenException.class, currentUser::requireAdmin);
    }

    @Test
    void adminCanAccessAnotherStudent() {
        CurrentUser currentUser = new CurrentUser(request("admin-1", Student.ROLE_ADMIN));

        assertDoesNotThrow(() -> currentUser.requireSelfOrAdmin("student-b"));
        assertDoesNotThrow(currentUser::requireAdmin);
    }

    private MockHttpServletRequest request(String studentId, String role) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("studentId", studentId);
        request.setAttribute("role", role);
        return request;
    }
}
