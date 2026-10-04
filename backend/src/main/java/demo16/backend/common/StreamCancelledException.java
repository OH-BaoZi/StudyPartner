package demo16.backend.common;

/**
 * 流式生成被取消（用户主动停止，或客户端断开/超时）。
 *
 * <p>该异常沿着 token 回调链向上抛：DeepSeek 流式客户端的 doOnNext 抛出后，
 * Reactor 会自动 cancel 上游 WebClient 订阅，释放连接并停止消耗 token；
 * 最终由 SSE Controller 捕获收尾。
 */
public class StreamCancelledException extends RuntimeException {

    public StreamCancelledException() {
        super("stream cancelled");
    }

    public StreamCancelledException(String message) {
        super(message);
    }
}
