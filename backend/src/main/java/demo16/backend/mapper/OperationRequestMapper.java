package demo16.backend.mapper;

import demo16.backend.entity.OperationRequest;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OperationRequestMapper {
    String lockStudent(String studentId);
    int insertIfAbsent(OperationRequest request);
    OperationRequest lock(OperationRequest request);
    OperationRequest select(OperationRequest request);
    int update(OperationRequest request);
    java.util.List<String> selectIssuedPracticeSnapshots(@org.apache.ibatis.annotations.Param("studentId") String studentId,
                                                       @org.apache.ibatis.annotations.Param("stem") String stem);
}
