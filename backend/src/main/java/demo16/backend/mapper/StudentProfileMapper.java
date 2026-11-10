package demo16.backend.mapper;

import demo16.backend.entity.StudentProfile;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface StudentProfileMapper {
    int insertStudentProfile(StudentProfile profile);
    int updateStudentProfile(StudentProfile profile);
    StudentProfile selectStudentProfileById(String studentId);
}
