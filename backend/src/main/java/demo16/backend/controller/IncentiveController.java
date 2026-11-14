package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.entity.*;
import demo16.backend.service.IncentiveService;
import demo16.backend.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/incentive")
public class IncentiveController {

    @Autowired
    private IncentiveService incentiveService;
    @Autowired
    private CurrentUser currentUser;

    // ==================== 积分与火花 ====================

    @GetMapping("/points/{studentId}")
    public Result getPoints(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        StudentPoints sp = incentiveService.getPoints(studentId);
        return Result.success(sp);
    }

    @GetMapping("/records/{studentId}")
    public Result getRecords(@PathVariable String studentId,
                             @RequestParam(defaultValue = "20") int limit) {
        studentId = currentUser.requiredStudentId();
        List<PointRecord> records = incentiveService.getPointRecords(studentId, limit);
        return Result.success(records);
    }

    @PostMapping("/checkin/{studentId}")
    public Result dailyCheckin(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        int points = incentiveService.dailyCheckin(studentId);
        return Result.success(Map.of("points", points, "message", points == 0 ? "今日已签到" : "签到成功！+" + points + "分"));
    }

    // ==================== 学习小组 ====================

    @PostMapping("/group/create")
    public Result createGroup(@RequestBody Map<String, String> body) {
        try {
            String studentId = currentUser.requiredStudentId();
            String name = body.get("name");
            String description = body.getOrDefault("description", "");
            if (studentId == null || studentId.isEmpty()) return Result.error("用户ID不能为空");
            if (name == null || name.isEmpty()) return Result.error("小组名称不能为空");
            StudyGroup group = incentiveService.createGroup(studentId, name, description);
            return Result.success(group);
        } catch (Exception e) {
            log.error("创建小组失败", e);
            return Result.error(e.getMessage());
        }
    }

    @PostMapping("/group/join")
    public Result joinGroup(@RequestBody Map<String, String> body) {
        try {
            String studentId = currentUser.requiredStudentId();
            String inviteCode = body.get("inviteCode");
            if (studentId == null || inviteCode == null) return Result.error("参数不完整");
            StudyGroup group = incentiveService.joinGroup(studentId, inviteCode);
            return Result.success(group);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("加入小组失败", e);
            return Result.error(e.getMessage());
        }
    }

    @PostMapping("/group/leave")
    public Result leaveGroup(@RequestBody Map<String, Object> body) {
        try {
            String studentId = currentUser.requiredStudentId();
            Long groupId = Long.valueOf(body.get("groupId").toString());
            incentiveService.leaveGroup(studentId, groupId);
            return Result.success("已退出小组");
        } catch (Exception e) {
            log.error("退出小组失败", e);
            return Result.error(e.getMessage());
        }
    }

    @GetMapping("/group/my/{studentId}")
    public Result getMyGroups(@PathVariable String studentId) {
        try {
            studentId = currentUser.requiredStudentId();
            List<StudyGroup> groups = incentiveService.getMyGroups(studentId);
            return Result.success(groups);
        } catch (Exception e) {
            log.error("查询我的小组失败", e);
            return Result.error(e.getMessage());
        }
    }

    @GetMapping("/group/{groupId}/detail")
    public Result getGroupDetail(@PathVariable Long groupId,
                                 @RequestParam String studentId) {
        studentId = currentUser.requiredStudentId();
        Map<String, Object> detail = incentiveService.getGroupDetail(groupId, studentId);
        if (detail == null) return Result.error("小组不存在");
        return Result.success(detail);
    }

    @GetMapping("/group/{groupId}/members")
    public Result getGroupMembers(@PathVariable Long groupId) {
        List<StudyGroupMember> members = incentiveService.getGroupMembers(
                groupId, currentUser.requiredStudentId());
        return Result.success(members);
    }

    @GetMapping("/group/leaderboard")
    public Result getLeaderboard(@RequestParam(defaultValue = "10") int limit) {
        List<StudyGroup> groups = incentiveService.getGroupLeaderboard(limit);
        return Result.success(groups);
    }
}
