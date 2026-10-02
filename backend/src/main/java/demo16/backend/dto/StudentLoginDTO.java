package demo16.backend.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;


/**
 * 学生登录DTO
 */
@Data
public class StudentLoginDTO {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}