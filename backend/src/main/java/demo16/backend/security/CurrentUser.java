package demo16.backend.security;

import demo16.backend.common.UnauthorizedException;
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
}
