package demo16.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 聊天 SSE 专用线程资源。
 *
 * <p>避免两件事：流式处理跑在公共 ForkJoinPool 上拖慢其他并行任务；
 * 心跳调度各自起线程。线程均为有界、有名字，方便排查。
 */
@Configuration
public class ChatSseConfig {

    /** SSE 请求处理线程池：任务量 = 并发流式对话数，队列只做缓冲。 */
    @Bean("chatSseExecutor")
    public Executor chatSseExecutor() {
        java.util.concurrent.ThreadPoolExecutor executor = new java.util.concurrent.ThreadPoolExecutor(
                4, 16, 60L, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.SynchronousQueue<>(),
                namedFactory("chat-sse-"),
                new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    /** 心跳调度器：所有活跃 SSE 共享一个单线程守护调度池。 */
    @Bean(destroyMethod = "shutdown")
    public ScheduledExecutorService sseHeartbeatScheduler() {
        return Executors.newScheduledThreadPool(1, namedFactory("sse-heartbeat-"));
    }

    private static ThreadFactory namedFactory(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, prefix + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
