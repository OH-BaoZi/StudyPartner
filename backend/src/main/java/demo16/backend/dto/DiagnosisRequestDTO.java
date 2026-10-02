package demo16.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.web.multipart.MultipartFile;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "诊断请求DTO")
public class DiagnosisRequestDTO {
    @Schema(description = "学生ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String studentId;

    @Schema(description = "上传的资料图片（试卷/作业/成绩单等）")
    private MultipartFile file;

    @Schema(description = "文字描述（学习情况、薄弱环节等）")
    private String description;

    @Schema(description = "考试类型：CET4/CET6/IELTS/TOEFL")
    private String examType;

    @Schema(description = "目标分数")
    private Integer targetScore;
    
}
