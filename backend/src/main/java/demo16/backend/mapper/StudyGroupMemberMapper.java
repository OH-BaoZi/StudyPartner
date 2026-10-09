package demo16.backend.mapper;

import demo16.backend.entity.StudyGroupMember;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface StudyGroupMemberMapper {
    int insert(StudyGroupMember member);
    int deleteByGroupAndStudent(@Param("groupId") Long groupId, @Param("studentId") String studentId);
    List<StudyGroupMember> selectByGroupId(@Param("groupId") Long groupId);
    List<StudyGroupMember> selectByStudentId(@Param("studentId") String studentId);
    int updateStudiedToday(@Param("groupId") Long groupId, @Param("studentId") String studentId,
                           @Param("studiedToday") boolean studiedToday, @Param("studyDate") String studyDate);
    int updateContribution(@Param("groupId") Long groupId, @Param("studentId") String studentId,
                           @Param("points") int points);
    int countByGroupId(@Param("groupId") Long groupId);
    int countByGroupAndStudent(@Param("groupId") Long groupId, @Param("studentId") String studentId);
    int countStudiedToday(@Param("groupId") Long groupId);
    int resetDailyStatus(@Param("groupId") Long groupId);
}
