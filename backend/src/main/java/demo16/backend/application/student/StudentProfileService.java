package demo16.backend.application.student;

import demo16.backend.entity.StudentProfile;

public interface StudentProfileService {
    /** 兼容入口，与 getLatestByStudentId 一样只读取最新已保存画像。 */
    StudentProfile getByStudentId(String studentId);
    /** 当前业务画像以数据库为准；0 分和 null 原样保留，不回退历史或缓存。 */
    StudentProfile getLatestByStudentId(String studentId);
    void save(StudentProfile profile);
}
