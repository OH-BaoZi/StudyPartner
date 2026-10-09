package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.ChangePasswordDTO;
import demo16.backend.dto.StudentLoginDTO;
import demo16.backend.dto.StudentRegisterDTO;
import demo16.backend.dto.StudentUpdateDTO;
import demo16.backend.entity.Student;
import demo16.backend.vo.student.StudentVO;
import demo16.backend.service.StudentService;
import demo16.backend.util.JwtUtil;
import demo16.backend.security.CurrentUser;
import demo16.backend.security.RequestRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 学生管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/student")
public class StudentController {

    @Autowired
    private StudentService studentService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private CurrentUser currentUser;

    @Autowired
    private RequestRateLimiter rateLimiter;

    @PostMapping("login")
    public Result<Map<String,Object>> login(@Validated @RequestBody StudentLoginDTO dto){
        try {
            Student student = studentService.login(dto);

            // ========== 新增：生成 JWT token ==========
            String token = jwtUtil.generateToken(student.getId(), student.getRole());

            // 返回学生信息 + token
            Map<String, Object> data = new HashMap<>();
            data.put("id", student.getId());
            data.put("username", student.getUsername());
            data.put("nickname", student.getNickname());
            data.put("avatarUrl", student.getAvatarUrl());
            data.put("email", student.getEmail());
            data.put("phone", student.getPhone());
            data.put("lastLoginAt", student.getLastLoginAt());
            data.put("role", student.getRole());
            data.put("token", token);  // 新增：返回 token 给前端

            return Result.success(data);
        } catch (Exception e) {
            log.error("登录失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }


    /**
     * 学生注册
     *
     * POST /api/student/register
     */
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Validated @RequestBody StudentRegisterDTO dto) {
        try {
            Student student = studentService.register(dto);

            // 返回学生信息（不包含密码）
            Map<String, Object> data = new HashMap<>();
            data.put("id", student.getId());
            data.put("username", student.getUsername());
            data.put("nickname", student.getNickname());
            data.put("email", student.getEmail());
            data.put("phone", student.getPhone());
            data.put("createdAt", student.getCreatedAt());

            return Result.success(data);
        } catch (Exception e) {
            log.error("注册失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 查询学生信息
     *
     * GET /api/student/{id}
     */
    @GetMapping("/{id}")
    public Result<StudentVO> getById(@PathVariable String id) {
        currentUser.requireSelfOrAdmin(id);
        try {
            Student student = studentService.getById(id);
            // 清除密码
            student.setPassword(null);
            return Result.success(StudentVO.from(student));
        } catch (Exception e) {
            log.error("查询学生失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 查询所有学生
     *
     * GET /api/student/list
     */
    @GetMapping("/list")
    public Result<List<StudentVO>> getAll() {
        currentUser.requireAdmin();
        try {
            List<Student> students = studentService.getAll();
            // 清除所有密码
            students.forEach(s -> s.setPassword(null));
            return Result.success(students.stream().map(StudentVO::from).toList());
        } catch (Exception e) {
            log.error("查询学生列表失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 更新学生信息
     *
     * PUT /api/student/{id}
     */
    @PutMapping("/{id}")
    public Result<StudentVO> update(
            @PathVariable String id,
            @Validated @RequestBody StudentUpdateDTO dto) {
        currentUser.requireSelfOrAdmin(id);
        try {
            Student student = studentService.update(id, dto);
            // 清除密码
            student.setPassword(null);
            return Result.success(StudentVO.from(student));
        } catch (Exception e) {
            log.error("更新学生信息失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 修改密码
     *
     * PUT /api/student/{id}/password
     */
    @PutMapping("/{id}/password")
    public Result<Void> changePassword(
            @PathVariable String id,
            @Validated @RequestBody ChangePasswordDTO dto) {
        currentUser.requireSelf(id);
        try {
            studentService.changePassword(id, dto);
            return Result.success(null);
        } catch (Exception e) {
            log.error("修改密码失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 删除学生
     *
     * DELETE /api/student/{id}
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable String id) {
        currentUser.requireSelfOrAdmin(id);
        try {
            studentService.delete(id);
            return Result.success(null);
        } catch (Exception e) {
            log.error("删除学生失败: {}", e.getMessage());
            return Result.error(e.getMessage());
        }
    }

    /**
     * 检查用户名是否存在
     *
     * GET /api/student/check/username?username=xxx
     */
    @GetMapping("/check/username")
    public Result<Map<String, Object>> checkUsername(@RequestParam String username, HttpServletRequest request) {
        limitAvailabilityChecks(request);
        boolean exists = studentService.existsByUsername(username);
        Map<String, Object> data = new HashMap<>();
        data.put("exists", exists);
        return Result.success(data);
    }

    /**
     * 检查手机号是否存在
     *
     * GET /api/student/check/phone?phone=xxx
     */
    @GetMapping("/check/phone")
    public Result<Map<String, Object>> checkPhone(@RequestParam String phone, HttpServletRequest request) {
        limitAvailabilityChecks(request);
        boolean exists = studentService.existsByPhone(phone);
        Map<String, Object> data = new HashMap<>();
        data.put("exists", exists);
        return Result.success(data);
    }

    /**
     * 检查邮箱是否存在
     *
     * GET /api/student/check/email?email=xxx
     */
    @GetMapping("/check/email")
    public Result<Map<String, Object>> checkEmail(@RequestParam String email, HttpServletRequest request) {
        limitAvailabilityChecks(request);
        boolean exists = studentService.existsByEmail(email);
        Map<String, Object> data = new HashMap<>();
        data.put("exists", exists);
        return Result.success(data);
    }

    private void limitAvailabilityChecks(HttpServletRequest request) {
        rateLimiter.requirePermit("student-availability:" + request.getRemoteAddr(), 20, 60_000L);
    }
}
