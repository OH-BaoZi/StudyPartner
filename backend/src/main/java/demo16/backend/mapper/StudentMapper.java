package demo16.backend.mapper;

import demo16.backend.entity.Student;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 学生数据访问层
 */
@Mapper
public interface StudentMapper {

    /**
     * 插入新学生
     */
    void insert(Student student);

    /**
     * 根据ID查询学生
     */
    Student selectById(@Param("id") String id);

    Student selectByIdForUpdate(@Param("id") String id);

    int updateAvatar(@Param("id") String id, @Param("avatarUrl") String avatarUrl);

    /**
     * 根据用户名查询学生
     */
    Student selectByUsername(@Param("username") String username);

    /**
     * 根据手机号查询学生
     */
    Student selectByPhone(@Param("phone") String phone);

    /**
     * 根据邮箱查询学生
     */
    Student selectByEmail(@Param("email") String email);

    /**
     * 查询所有学生
     */
    List<Student> selectAll();

    /**
     * 更新学生信息
     */
    void update(Student student);

    /**
     * 更新最后登录时间
     */
    void updateLastLoginTime(@Param("id") String id);

    /**
     * 删除学生
     */
    void deleteById(@Param("id") String id);

    /**
     * 检查用户名是否存在
     */
    Integer existsByUsername(@Param("username") String username);

    /**
     * 检查手机号是否存在
     */
    Integer existsByPhone(@Param("phone") String phone);

    /**
     * 检查邮箱是否存在
     */
    Integer existsByEmail(@Param("email") String email);
}
