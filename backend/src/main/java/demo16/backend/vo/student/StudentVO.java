package demo16.backend.vo.student;

import demo16.backend.entity.Student;
import lombok.Data;

@Data
public class StudentVO {
    private String id;
    private String username;
    private String nickname;
    private String avatarUrl;
    private String email;
    private String phone;
    private Integer status;
    private String role;
    private String lastLoginAt;
    private String createdAt;
    private String updatedAt;

    public static StudentVO from(Student source) {
        if (source == null) return null;
        StudentVO target = new StudentVO();
        target.id = source.getId();
        target.username = source.getUsername();
        target.nickname = source.getNickname();
        target.avatarUrl = source.getAvatarUrl();
        target.email = source.getEmail();
        target.phone = source.getPhone();
        target.status = source.getStatus();
        target.role = source.getRole();
        target.lastLoginAt = source.getLastLoginAt() == null ? null : source.getLastLoginAt().toString();
        target.createdAt = source.getCreatedAt() == null ? null : source.getCreatedAt().toString();
        target.updatedAt = source.getUpdatedAt() == null ? null : source.getUpdatedAt().toString();
        return target;
    }
}
