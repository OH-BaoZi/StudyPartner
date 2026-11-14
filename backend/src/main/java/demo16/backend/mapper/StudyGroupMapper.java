package demo16.backend.mapper;

import demo16.backend.entity.StudyGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface StudyGroupMapper {
    StudyGroup selectById(@Param("id") Long id);
    StudyGroup selectByIdForUpdate(@Param("id") Long id);
    StudyGroup selectByInviteCodeForUpdate(@Param("inviteCode") String inviteCode);
    int deactivate(@Param("id") Long id);
    StudyGroup selectByInviteCode(@Param("inviteCode") String inviteCode);
    List<StudyGroup> selectByStudentId(@Param("studentId") String studentId);
    List<StudyGroup> selectActiveGroups(@Param("limit") int limit);
    int insert(StudyGroup group);
    int updateMemberCount(@Param("id") Long id, @Param("delta") int delta);
    int updateGroupPoints(@Param("id") Long id, @Param("points") int points);
    int updateGroupStreak(@Param("id") Long id, @Param("streak") int streak, @Param("allStudiedToday") boolean allStudiedToday);
    int updateAllStudiedStatus(@Param("id") Long id, @Param("allStudiedToday") boolean allStudiedToday);
}
