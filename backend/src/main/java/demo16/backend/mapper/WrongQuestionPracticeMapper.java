package demo16.backend.mapper;

import demo16.backend.entity.WrongQuestionPractice;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface WrongQuestionPracticeMapper {
    String lockStudent(@Param("studentId") String studentId);
    int insert(WrongQuestionPractice practice);
    WrongQuestionPractice selectOwned(@Param("id") String id, @Param("studentId") String studentId,
                                      @Param("wrongQuestionId") Long wrongQuestionId);
    WrongQuestionPractice selectOwnedForUpdate(@Param("id") String id, @Param("studentId") String studentId,
                                               @Param("wrongQuestionId") Long wrongQuestionId);
    int complete(WrongQuestionPractice practice);
}
