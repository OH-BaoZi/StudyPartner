package demo16.backend.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 单页应用（SPA）路由回退过滤器
 * <p>
 * 前端使用 Vue Router 的 history 模式，直接访问或刷新子路由（如 /learning/report）时，
 * 后端无法匹配到对应资源会返回 404。此过滤器将「无扩展名、且非后端接口/静态目录」的
 * GET 请求统一转发到 index.html，交由前端路由处理。
 */
@Component
public class SpaForwardFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        String uri = req.getRequestURI();

        if ("GET".equalsIgnoreCase(req.getMethod()) && isSpaRoute(uri)) {
            req.getRequestDispatcher("/index.html").forward(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isSpaRoute(String uri) {
        // 带扩展名的请求（.js/.css/.png/.mp3/.ico 等）交给静态资源处理器
        if (uri.contains(".")) {
            return false;
        }
        // 后端接口与系统路径不参与回退
        if (uri.startsWith("/api") || uri.startsWith("/audio")
                || uri.startsWith("/swagger") || uri.startsWith("/v3")
                || uri.startsWith("/actuator") || uri.equals("/error")) {
            return false;
        }
        return true;
    }
}