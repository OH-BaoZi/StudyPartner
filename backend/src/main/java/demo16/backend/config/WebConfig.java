package demo16.backend.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * Web MVC 配置
 * 注册 JWT 拦截器 + 跨域配置
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private JwtAuthenticationInterceptor jwtInterceptor;

    // 不需要鉴权的路径
    private final List<String> EXCLUDE_PATHS = Arrays.asList(
            "/api/student/login",
            "/api/student/register",
            "/api/student/check/**", // 注册页查重接口（用户名/手机号/邮箱）
            "/api/agent/**",         // Agent 能力诊断接口（开发/评审演示用，正式发布前应移除）
            "/v3/api-docs/**",       // Swagger 文档
            "/swagger-ui/**",        // Swagger UI
            "/swagger-ui.html"
    );

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")           // 拦截所有 API
                .excludePathPatterns(EXCLUDE_PATHS);  // 排除不需要鉴权的路径
    }

    /**
     * 跨域配置
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
