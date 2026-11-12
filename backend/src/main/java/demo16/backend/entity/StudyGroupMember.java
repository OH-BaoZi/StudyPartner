package demo16.backend.entity;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class StudyGroupMember {
    private Long id;
    private Long groupId;
    private String studentId;
    /** 查询时关联学生资料取得的显示名称，不写入成员表。 */
    private String nickname;
    private Integer contributionPoints;
    private Boolean studiedToday;
    private LocalDate lastStudyDate;
    private LocalDateTime joinedAt;
}
