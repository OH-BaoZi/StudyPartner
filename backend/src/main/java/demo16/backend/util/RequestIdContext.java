package demo16.backend.util;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/** 当前请求的可观测标识，供日志和 AI 生成指标复用。 */
public final class RequestIdContext {
    public static final String HEADER = "X-Request-Id";
    public static final String REQUEST_ATTRIBUTE = RequestIdContext.class.getName() + ".requestId";
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_.:-]{1,128}");
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private RequestIdContext() {
    }

    public static String current() {
        return CURRENT.get();
    }

    public static String resolve(String candidate) {
        return isValid(candidate) ? candidate : UUID.randomUUID().toString();
    }

    public static boolean isValid(String candidate) {
        return candidate != null && SAFE_ID.matcher(candidate).matches();
    }

    public static Scope bind(String requestId) {
        String previous = CURRENT.get();
        String previousMdc = MDC.get("requestId");
        CURRENT.set(requestId);
        MDC.put("requestId", requestId);
        return new Scope(previous, previousMdc);
    }

    public static final class Scope implements AutoCloseable {
        private final String previous;
        private final String previousMdc;
        private boolean closed;

        private Scope(String previous, String previousMdc) {
            this.previous = previous;
            this.previousMdc = previousMdc;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
            if (previousMdc == null) {
                MDC.remove("requestId");
            } else {
                MDC.put("requestId", previousMdc);
            }
            closed = true;
        }
    }
}
