package demo16.backend.mapper;

import demo16.backend.entity.StudentPoints;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface StudentPointsMapper {
    StudentPoints selectByStudentId(@Param("studentId") String studentId);
    int insert(StudentPoints points);
    int updatePoints(StudentPoints points);
    int upsertPoints(StudentPoints points);
}