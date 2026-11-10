package demo16.backend.mapper;

import demo16.backend.entity.OperationRequest;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OperationRequestMapper {
    String lockStudent(String studentId);
    int insertIfAbsent(OperationRequest request);
    OperationRequest lock(OperationRequest request);
    int update(OperationRequest request);
}
