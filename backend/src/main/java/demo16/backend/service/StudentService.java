package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.Student;

import java.util.List;

/**
 * 学生服务接口
 */
public interface StudentService {

    /**
     * 学生注册
     */
    Student register(StudentRegisterDTO dto);

    /**
     * 学生登录
     */
    Student login(StudentLoginDTO dto);

    /**
     * 根据ID查询学生
     */
    Student getById(String id);

    /**
     * 根据用户名查询学生
     */
    Student getByUsername(String username);

    /**
     * 查询所有学生
     */
    List<Student> getAll();

    /**
     * 更新学生信息
     */
    Student update(String id, StudentUpdateDTO dto);

    /**
     * 修改密码
     */
    void changePassword(String id, ChangePasswordDTO dto);

    /**
     * 删除学生
     */
    void delete(String id);

    /**
     * 检查用户名是否存在
     */
    boolean existsByUsername(String username);

    /**
     * 检查手机号是否存在
     */
    boolean existsByPhone(String phone);

    /**
     * 检查邮箱是否存在
     */
    boolean existsByEmail(String email);
}