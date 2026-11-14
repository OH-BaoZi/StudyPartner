package demo16.backend.service.impl;

import demo16.backend.entity.*;
import demo16.backend.common.ForbiddenException;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.mapper.*;
import demo16.backend.service.IncentiveService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
public class IncentiveServiceImpl implements IncentiveService {

    @Autowired private StudentPointsMapper pointsMapper;
    @Autowired private PointRecordMapper recordMapper;
    @Autowired private StudyGroupMapper groupMapper;
    @Autowired private StudyGroupMemberMapper memberMapper;
    @Autowired private StudentMapper studentMapper;

    // ==================== 积分规则 ====================
    private static final int BASE_TASK_POINTS = 10;
    private static final int EXCELLENT_BONUS = 5;   // >= 80分
    private static final int CHECKIN_POINTS = 5;

    @Override
    @Transactional
    public int awardTaskPoints(String studentId, String taskType, Long taskId, int score) {
        if (studentId == null) return 0;

        // 1. 基础积分 + 优秀奖励
        int points = BASE_TASK_POINTS;
        if (score >= 80) points += EXCELLENT_BONUS;

        // 2. 火花加成：连续天数越多加成越高
        StudentPoints sp = getOrCreatePoints(studentId);
        int streakBonus = (int) (sp.getCurrentStreak() * 1.5);
        points += streakBonus;

        // 3. 小组加成：1.5倍
        List<StudyGroup> myGroups = groupMapper.selectByStudentId(studentId);
        boolean hasGroupBonus = false;
        for (StudyGroup g : myGroups) {
            if (Boolean.TRUE.equals(g.getAllStudiedToday())) {
                points = (int) (points * 1.5);
                hasGroupBonus = true;
                break;
            }
        }

        // 4. 更新积分
        sp.setTotalPoints(sp.getTotalPoints() + points);
        updateStreak(sp);
        pointsMapper.upsertPoints(sp);

        // 5. 记录
        saveRecord(studentId, points, "完成任务 +" + points + "分",
                hasGroupBonus ? "GROUP" : "TASK", taskType, taskId);

        // 6. 更新小组贡献
        if (!myGroups.isEmpty()) {
            for (StudyGroup g : myGroups) {
                groupMapper.updateGroupPoints(g.getId(), points);
                memberMapper.updateContribution(g.getId(), studentId, points);
                memberMapper.updateStudiedToday(g.getId(), studentId, true, LocalDate.now().toString());
                checkGroupStreak(g.getId());
            }
        }

        log.info("积分发放: studentId={} +{}分 (基础{} + 火花{} + 小组{})",
                studentId, points, BASE_TASK_POINTS, streakBonus, hasGroupBonus ? "1.5x" : "无");
        return points;
    }

    @Override
    @Transactional
    public int dailyCheckin(String studentId) {
        if (studentMapper.selectByIdForUpdate(studentId) == null) throw new ResourceNotFoundException("学生不存在");
        if (recordMapper.countTodayCheckin(studentId) > 0) return 0;
        StudentPoints sp = getOrCreatePoints(studentId);
        int points = CHECKIN_POINTS + sp.getCurrentStreak() / 2; // 连续天数/2 加成
        sp.setTotalPoints(sp.getTotalPoints() + points);
        updateStreak(sp);
        pointsMapper.upsertPoints(sp);
        saveRecord(studentId, points, "每日签到 +" + points + "分", "CHECKIN", null, null);

        // 更新小组签到
        List<StudyGroup> myGroups = groupMapper.selectByStudentId(studentId);
        for (StudyGroup g : myGroups) {
            memberMapper.updateStudiedToday(g.getId(), studentId, true, LocalDate.now().toString());
            checkGroupStreak(g.getId());
        }
        return points;
    }

    @Override
    public StudentPoints getPoints(String studentId) {
        return getOrCreatePoints(studentId);
    }

    @Override
    public List<PointRecord> getPointRecords(String studentId, int limit) {
        return recordMapper.selectByStudent(studentId, Math.max(limit, 1));
    }

    // ==================== 学习小组 ====================

    @Override
    @Transactional
    public StudyGroup createGroup(String studentId, String name, String description) {
        StudyGroup group = new StudyGroup();
        group.setName(name);
        group.setDescription(description);
        group.setCreatorId(studentId);
        group.setInviteCode(generateInviteCode());
        group.setMaxMembers(10);
        group.setCurrentMembers(1);
        group.setTotalPoints(0L);
        group.setGroupStreak(0);
        group.setIsActive(true);
        groupMapper.insert(group);

        StudyGroupMember member = new StudyGroupMember();
        member.setGroupId(group.getId());
        member.setStudentId(studentId);
        member.setContributionPoints(0);
        member.setStudiedToday(false);
        memberMapper.insert(member);

        return group;
    }

    @Override
    @Transactional
    public StudyGroup joinGroup(String studentId, String inviteCode) {
        StudyGroup group = groupMapper.selectByInviteCodeForUpdate(inviteCode);
        if (group == null) throw new RuntimeException("邀请码无效或小组已解散");
        if (group.getCurrentMembers() >= group.getMaxMembers())
            throw new RuntimeException("小组已满员（" + group.getMaxMembers() + "人）");

        // 检查是否已在组内
        List<StudyGroup> myGroups = groupMapper.selectByStudentId(studentId);
        if (myGroups.stream().anyMatch(g -> g.getId().equals(group.getId())))
            throw new RuntimeException("你已在该小组中");

        StudyGroupMember member = new StudyGroupMember();
        member.setGroupId(group.getId());
        member.setStudentId(studentId);
        member.setContributionPoints(0);
        member.setStudiedToday(false);
        memberMapper.insert(member);
        groupMapper.updateMemberCount(group.getId(), 1);
        group.setCurrentMembers(group.getCurrentMembers() + 1);
        return group;
    }

    @Override
    @Transactional
    public void leaveGroup(String studentId, Long groupId) {
        StudyGroup group = groupMapper.selectByIdForUpdate(groupId);
        if (group == null) return;
        int deleted = memberMapper.deleteByGroupAndStudent(groupId, studentId);
        if (deleted == 0) {
            throw new ForbiddenException("当前学生不是该小组成员");
        }
        groupMapper.updateMemberCount(groupId, -1);
        // 如果小组没人了，标记为不活跃
        int remaining = memberMapper.countByGroupId(groupId);
        if (remaining == 0) {
            group.setIsActive(false);
            groupMapper.deactivate(groupId);
        }
    }

    @Override
    public List<StudyGroup> getMyGroups(String studentId) {
        return groupMapper.selectByStudentId(studentId);
    }

    @Override
    public List<StudyGroupMember> getGroupMembers(Long groupId, String studentId) {
        requireGroupMember(groupId, studentId);
        return memberMapper.selectByGroupId(groupId);
    }

    @Override
    public List<StudyGroup> getGroupLeaderboard(int limit) {
        return groupMapper.selectActiveGroups(limit);
    }

    @Override
    public Map<String, Object> getGroupDetail(Long groupId, String studentId) {
        StudyGroup group = groupMapper.selectById(groupId);
        if (group == null) throw new ResourceNotFoundException("小组不存在");
        requireGroupMember(groupId, studentId);
        List<StudyGroupMember> members = memberMapper.selectByGroupId(groupId);
        Map<String, Object> result = new HashMap<>();
        result.put("group", group);
        result.put("members", members);
        result.put("isMember", members.stream().anyMatch(m -> m.getStudentId().equals(studentId)));
        result.put("allStudiedToday", group.getAllStudiedToday());
        return result;
    }

    private void requireGroupMember(Long groupId, String studentId) {
        if (memberMapper.countByGroupAndStudent(groupId, studentId) == 0) {
            throw new ForbiddenException("仅小组成员可查看成员信息");
        }
    }

    // ==================== 内部方法 ====================

    private StudentPoints getOrCreatePoints(String studentId) {
        StudentPoints sp = pointsMapper.selectByStudentId(studentId);
        if (sp == null) {
            sp = new StudentPoints();
            sp.setStudentId(studentId);
            sp.setTotalPoints(0);
            sp.setCurrentStreak(0);
            sp.setMaxStreak(0);
            pointsMapper.insert(sp);
        }
        return sp;
    }

    private void updateStreak(StudentPoints sp) {
        LocalDate today = LocalDate.now();
        LocalDate last = sp.getLastStudyDate();
        if (last == null) {
            sp.setCurrentStreak(1);
        } else if (last.equals(today)) {
            // 今天已经学过了，不加 streak
        } else if (last.equals(today.minusDays(1))) {
            sp.setCurrentStreak(sp.getCurrentStreak() + 1);
        } else {
            sp.setCurrentStreak(1); // 断了，重新开始
        }
        sp.setLastStudyDate(today);
        if (sp.getCurrentStreak() > sp.getMaxStreak()) {
            sp.setMaxStreak(sp.getCurrentStreak());
        }
    }

    private void saveRecord(String studentId, int points, String reason, String reasonType, String taskType, Long taskId) {
        PointRecord record = new PointRecord();
        record.setStudentId(studentId);
        record.setPoints(points);
        record.setReason(reason);
        record.setReasonType(reasonType);
        record.setTaskType(taskType);
        record.setTaskId(taskId);
        recordMapper.insert(record);
    }

    private void checkGroupStreak(Long groupId) {
        StudyGroup group = groupMapper.selectById(groupId);
        if (group == null) return;
        int total = memberMapper.countByGroupId(groupId);
        int studied = memberMapper.countStudiedToday(groupId);
        boolean allStudied = (total > 0 && studied == total);
        if (allStudied && !Boolean.TRUE.equals(group.getAllStudiedToday())) {
            int newStreak = group.getGroupStreak() + 1;
            groupMapper.updateGroupStreak(groupId, newStreak, true);
            // 全员学习奖励：每人 +10 分
            List<StudyGroupMember> members = memberMapper.selectByGroupId(groupId);
            for (StudyGroupMember m : members) {
                StudentPoints sp = getOrCreatePoints(m.getStudentId());
                sp.setTotalPoints(sp.getTotalPoints() + 10);
                pointsMapper.upsertPoints(sp);
                saveRecord(m.getStudentId(), 10,
                        "小组全员学习奖励 +10分", "GROUP", null, null);
            }
            groupMapper.updateGroupPoints(groupId, 10 * members.size());
        } else {
            groupMapper.updateAllStudiedStatus(groupId, allStudied);
        }
    }

    private String generateInviteCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        Random r = new Random();
        for (int i = 0; i < 6; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }
}
