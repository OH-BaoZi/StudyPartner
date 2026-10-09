package demo16.backend.service;

import demo16.backend.entity.*;
import java.util.List;
import java.util.Map;

public interface IncentiveService {

    /** 任务完成后发放积分：基础10分 + 优秀奖励5分 + 火花加成 + 小组加成 */
    int awardTaskPoints(String studentId, String taskType, Long taskId, int score);

    /** 每日签到积分 */
    int dailyCheckin(String studentId);

    /** 获取学生积分与火花 */
    StudentPoints getPoints(String studentId);

    /** 获取积分变动记录 */
    List<PointRecord> getPointRecords(String studentId, int limit);

    // --- 学习小组 ---

    /** 创建小组，返回小组信息 */
    StudyGroup createGroup(String studentId, String name, String description);

    /** 通过邀请码加入小组 */
    StudyGroup joinGroup(String studentId, String inviteCode);

    /** 退出小组 */
    void leaveGroup(String studentId, Long groupId);

    /** 获取我的小组 */
    List<StudyGroup> getMyGroups(String studentId);

    /** 获取小组成员列表 */
    List<StudyGroupMember> getGroupMembers(Long groupId, String studentId);

    /** 获取小组排行榜 */
    List<StudyGroup> getGroupLeaderboard(int limit);

    /** 小组详情（含成员） */
    Map<String, Object> getGroupDetail(Long groupId, String studentId);
}
