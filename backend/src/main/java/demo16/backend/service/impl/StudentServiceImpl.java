package demo16.backend.service.impl;

import demo16.backend.dto.ChangePasswordDTO;
import demo16.backend.dto.StudentLoginDTO;
import demo16.backend.dto.StudentRegisterDTO;
import demo16.backend.dto.StudentUpdateDTO;
import demo16.backend.entity.Student;
import demo16.backend.mapper.StudentMapper;
import demo16.backend.service.StudentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 学生服务实现类
 */
@Slf4j
@Service
public class StudentServiceImpl implements StudentService {

    @Autowired
    private StudentMapper studentMapper;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    @Transactional
    public Student register(StudentRegisterDTO dto) {
        demo16.backend.security.PasswordPolicy.validate(dto.getPassword());
        // 检查用户名是否已存在
        if (existsByUsername(dto.getUsername())) {
            throw new RuntimeException("用户名已存在");
        }

        // 检查手机号是否已存在
        if (dto.getPhone() != null && existsByPhone(dto.getPhone())) {
            throw new RuntimeException("手机号已被注册");
        }

        // 检查邮箱是否已存在
        if (dto.getEmail() != null && existsByEmail(dto.getEmail())) {
            throw new RuntimeException("邮箱已被注册");
        }

        // 创建学生对象
        Student student = new Student();
        student.setId(UUID.randomUUID().toString().replace("-", "")); 
        student.setUsername(dto.getUsername());
        // BCrypt 密码哈希
        student.setPassword(passwordEncoder.encode(dto.getPassword()));
        student.setNickname(dto.getNickname() != null ? dto.getNickname() : dto.getUsername());
        student.setEmail(dto.getEmail());
        student.setPhone(dto.getPhone());
        student.setStatus(1); // 默认状态：正常
        student.setRole(Student.ROLE_STUDENT);
        student.setCreatedAt(LocalDateTime.now());

        // 保存到数据库
        studentMapper.insert(student);

        log.info("学生注册成功: {}", student.getUsername());
        return student;
    }

    @Override
    public Student login(StudentLoginDTO dto) {
        // 查询用户
        Student student = studentMapper.selectByUsername(dto.getUsername());
        if (student == null) {
            throw new RuntimeException("用户名或密码错误");
        }

        // 验证密码（BCrypt）
        if (!passwordEncoder.matches(dto.getPassword(), student.getPassword())) {
            throw new RuntimeException("用户名或密码错误");
        }

        // 检查账号状态
        if (student.getStatus() == 0) {
            throw new RuntimeException("账号已被禁用");
        }

        // 更新最后登录时间
        studentMapper.updateLastLoginTime(student.getId());

        log.info("学生登录成功: {}", student.getUsername());
        return student;
    }

    @Override
    public Student getById(String id) {
        Student student = studentMapper.selectById(id);
        if (student == null) {
            throw new RuntimeException("学生不存在");
        }
        return student;
    }

    @Override
    public Student getByUsername(String username) {
        return studentMapper.selectByUsername(username);
    }

    @Override
    public List<Student> getAll() {
        return studentMapper.selectAll();
    }

    @Override
    @Transactional
    public Student update(String id, StudentUpdateDTO dto) {
        // 查询学生是否存在
        Student student = getById(id);

        // 检查手机号是否已被其他用户使用
        if (dto.getPhone() != null && !dto.getPhone().equals(student.getPhone())) {
            if (existsByPhone(dto.getPhone())) {
                throw new RuntimeException("手机号已被其他用户使用");
            }
        }

        // 检查邮箱是否已被其他用户使用
        if (dto.getEmail() != null && !dto.getEmail().equals(student.getEmail())) {
            if (existsByEmail(dto.getEmail())) {
                throw new RuntimeException("邮箱已被其他用户使用");
            }
        }

        if (dto.getNickname() == null && dto.getAvatarUrl() == null
                && dto.getEmail() == null && dto.getPhone() == null) return student;

        // 只写入本次提交的字段，避免资料保存覆盖同时更换的头像。
        Student changes = new Student();
        changes.setId(id);
        changes.setNickname(dto.getNickname());
        changes.setAvatarUrl(dto.getAvatarUrl());
        changes.setEmail(dto.getEmail());
        changes.setPhone(dto.getPhone());
        studentMapper.update(changes);

        log.info("学生信息更新成功: {}", student.getUsername());
        return getById(id);
    }

    @Override
    @Transactional
    public void changePassword(String id, ChangePasswordDTO dto) {
        demo16.backend.security.PasswordPolicy.validate(dto.getNewPassword());
        // 查询学生
        Student student = getById(id);

        // 验证旧密码（BCrypt）
        if (!passwordEncoder.matches(dto.getOldPassword(), student.getPassword())) {
            throw new RuntimeException("旧密码错误");
        }

        // 更新密码
        student.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        studentMapper.update(student);

        log.info("密码修改成功: {}", student.getUsername());
    }

    @Override
    @Transactional
    public void delete(String id) {
        // 检查学生是否存在
        if (studentMapper.selectByIdForUpdate(id) == null) throw new IllegalArgumentException("学生不存在");

        // 删除学生
        studentMapper.deleteById(id);

        log.info("学生删除成功: {}", id);
    }

    @Override
    public boolean existsByUsername(String username) {
        return studentMapper.existsByUsername(username) > 0;
    }

    @Override
    public boolean existsByPhone(String phone) {
        return studentMapper.existsByPhone(phone) > 0;
    }

    @Override
    public boolean existsByEmail(String email) {
        return studentMapper.existsByEmail(email) > 0;
    }
}
