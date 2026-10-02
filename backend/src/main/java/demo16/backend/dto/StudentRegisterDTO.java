package demo16.backend.dto;

import lombok.Data;


/**
 * 学生注册DTO
 */
@Data
public class StudentRegisterDTO {

    private String username;

    private String password;

    private String nickname;

    private String email;

    private String phone;
}