package demo16.backend.mapper;

import demo16.backend.entity.PointRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface PointRecordMapper {
    int insert(PointRecord record);
    List<PointRecord> selectByStudent(@Param("studentId") String studentId, @Param("limit") int limit);
    int countTodayByStudent(@Param("studentId") String studentId);
    int countTodayCheckin(@Param("studentId") String studentId);
}
