package demo16.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 学生信息更新DTO
 */
@Data
public class StudentUpdateDTO {

    @Size(max = 50, message = "昵称长度不能超过50个字符")
    private String nickname;

    private String avatarUrl;

    @Email(message = "邮箱格式不正确")
    private String email;

    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;
}