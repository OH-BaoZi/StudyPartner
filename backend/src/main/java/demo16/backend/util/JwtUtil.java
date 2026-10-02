package demo16.backend.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Component
public class JwtUtil {

    // 密钥与有效期从配置读取，支持环境变量覆盖
    @Value("${jwt.secret:StudyHelper-2026-Jwt-Secret-Key-Change-Me-In-Production-0123456789}")
    private String secret;

    // token 有效期（毫秒），默认 7 天
    @Value("${jwt.expiration:604800000}")
    private long expiration;

    //生成密钥（HS256 要求密钥 >= 32 字节）
    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    //生成 JWT Token
    public String generateToken(String studentId) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration);

        return Jwts.builder()
                .setSubject(studentId)
                .claim("studentId", studentId)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    //从 token 中提取学生 ID
    public String getStudentIdFromToken(String token) {
        return parseClaims(token).getSubject();
    }

    //验证 token 是否有效
    public boolean validateToken(String token) {
        try {
            return !parseClaims(token).getExpiration().before(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
