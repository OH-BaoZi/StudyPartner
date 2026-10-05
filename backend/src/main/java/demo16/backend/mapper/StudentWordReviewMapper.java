package demo16.backend.mapper;

import demo16.backend.entity.StudentWordReview;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface StudentWordReviewMapper {

    StudentWordReview selectByStudentAndWord(@Param("studentId") String studentId,
                                             @Param("wordId") Long wordId);

    int insert(StudentWordReview review);

    int update(StudentWordReview review);

    /** 到期复习队列：due_at <= before，优先最久未练 */
    List<StudentWordReview> selectDue(@Param("studentId") String studentId,
                                      @Param("before") LocalDateTime before,
                                      @Param("limit") int limit);

    /** 学生已建立调度的单词数 */
    int countByStudent(@Param("studentId") String studentId);

    /** 学生全部调度记录（复习队列构造时排除新词用） */
    List<StudentWordReview> selectByStudent(@Param("studentId") String studentId);

    /** 到期复习词数（due_at <= before） */
    int countDue(@Param("studentId") String studentId,
                 @Param("before") LocalDateTime before);
}
