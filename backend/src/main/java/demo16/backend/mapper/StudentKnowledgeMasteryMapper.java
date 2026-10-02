package demo16.backend.mapper;

import demo16.backend.entity.StudentKnowledgeMastery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StudentKnowledgeMasteryMapper {

    List<StudentKnowledgeMastery> selectByStudent(@Param("studentId") String studentId);

    StudentKnowledgeMastery selectByStudentAndKnowledge(@Param("studentId") String studentId,
                                                        @Param("knowledgeId") String knowledgeId);

    int insert(StudentKnowledgeMastery mastery);

    int update(StudentKnowledgeMastery mastery);
}
