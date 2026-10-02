package demo16.backend.mapper;

import demo16.backend.entity.StudentDiagnosisHistory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StudentDiagnosisHistoryMapper {

    int insert(StudentDiagnosisHistory history);

    List<StudentDiagnosisHistory> selectByStudent(@Param("studentId") String studentId,
                                                  @Param("limit") int limit);
}
