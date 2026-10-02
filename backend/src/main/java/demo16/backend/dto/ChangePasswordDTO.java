package demo16.backend.dto;

import lombok.Data;

/**
 * 修改密码DTO
 */
@Data
public class ChangePasswordDTO {

    private String oldPassword;

    private String newPassword;
}