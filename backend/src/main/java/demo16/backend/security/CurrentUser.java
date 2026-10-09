package demo16.backend.security;

import demo16.backend.common.UnauthorizedException;
import demo16.backend.common.ForbiddenException;
import demo16.backend.entity.Student;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {
    private final HttpServletRequest request;

    public CurrentUser(HttpServletRequest request) {
        this.request = request;
    }

    public String requiredStudentId() {
        Object studentId = request.getAttribute("studentId");
        if (studentId == null || studentId.toString().isBlank()) {
            throw new UnauthorizedException("未获取到当前登录用户");
        }
        return studentId.toString();
    }

    public boolean agentWriteConfirmed() {
        return "confirm".equalsIgnoreCase(request.getHeader("X-Agent-Write-Confirm"));
    }

    public String role() {
        Object role = request.getAttribute("role");
        return role == null ? Student.ROLE_STUDENT : role.toString();
    }

    public boolean isAdmin() {
        return Student.ROLE_ADMIN.equalsIgnoreCase(role());
    }

    public void requireAdmin() {
        requiredStudentId();
        if (!isAdmin()) {
            throw new ForbiddenException("仅管理员可执行此操作");
        }
    }

    public void requireSelfOrAdmin(String studentId) {
        String currentStudentId = requiredStudentId();
        if (!isAdmin() && !currentStudentId.equals(studentId)) {
            throw new ForbiddenException("无权访问其他学生的数据");
        }
    }

    public void requireSelf(String studentId) {
        if (!requiredStudentId().equals(studentId)) {
            throw new ForbiddenException("只能操作当前登录学生的数据");
        }
    }
}
