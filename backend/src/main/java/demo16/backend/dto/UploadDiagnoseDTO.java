package demo16.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.web.multipart.MultipartFile;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UploadDiagnoseDTO {
    private String studentId;        // 学生ID
    private String sessionId;        // 会话ID（可选，如果是新对话则为空）
    private MultipartFile file;      // 上传的文件（图片/文档）
    private String description;      // 文字描述（可选）
}