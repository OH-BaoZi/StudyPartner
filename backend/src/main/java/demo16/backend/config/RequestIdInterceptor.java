package demo16.backend.config;

import demo16.backend.util.RequestIdContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

/** 为每个 API 请求建立可贯穿日志和指标的请求标识。 */
@Component
public class RequestIdInterceptor implements AsyncHandlerInterceptor {
    private static final String SCOPE_ATTRIBUTE = RequestIdInterceptor.class.getName() + ".scope";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String requestId = RequestIdContext.resolve(request.getHeader(RequestIdContext.HEADER));
        request.setAttribute(RequestIdContext.REQUEST_ATTRIBUTE, requestId);
        response.setHeader(RequestIdContext.HEADER, requestId);
        request.setAttribute(SCOPE_ATTRIBUTE, RequestIdContext.bind(requestId));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception exception) {
        clearScope(request);
    }

    @Override
    public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response,
                                               Object handler) {
        clearScope(request);
    }

    private void clearScope(HttpServletRequest request) {
        Object scope = request.getAttribute(SCOPE_ATTRIBUTE);
        if (scope instanceof RequestIdContext.Scope requestScope) {
            requestScope.close();
            request.removeAttribute(SCOPE_ATTRIBUTE);
        }
    }
}
