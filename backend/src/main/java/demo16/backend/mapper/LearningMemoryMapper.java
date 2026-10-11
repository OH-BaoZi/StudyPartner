package demo16.backend.mapper;

import demo16.backend.entity.LearningMemory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LearningMemoryMapper {
    int insert(LearningMemory memory);

    List<LearningMemory> selectRecent(@Param("studentId") String studentId,
                                      @Param("memoryType") String memoryType,
                                      @Param("sourceId") String sourceId,
                                      @Param("limit") int limit);
}
