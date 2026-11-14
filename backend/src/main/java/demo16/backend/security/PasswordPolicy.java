package demo16.backend.security;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {
    private PasswordPolicy() { }
    public static void validate(String password) {
        // BCrypt 只处理前72字节，不能按Java字符长度允许超长多字节密码。
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("密码至少8个字符，且UTF-8长度不得超过72字节");
    }
}
