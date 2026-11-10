package demo16.backend.ai.client;

/** 在同一 Agent 工具调用线程上传递取消检查，离开请求时必须 close 清理。 */
public final class AiCancellation implements AutoCloseable {
    private static final ThreadLocal<Runnable> CHECK = new ThreadLocal<>();
    private static final ThreadLocal<java.util.function.LongConsumer> OBSERVER = new ThreadLocal<>();
    private final Runnable previous;
    private final java.util.function.LongConsumer previousObserver;
    private AiCancellation(Runnable check) { previous = CHECK.get(); previousObserver = OBSERVER.get(); CHECK.set(check); }
    public static AiCancellation with(Runnable check) { return new AiCancellation(check); }
    public static Runnable currentCheck() { Runnable current = CHECK.get(); return current == null ? () -> { } : current; }
    public static AiCancellation observe(java.util.function.LongConsumer observer) {
        AiCancellation scope = new AiCancellation(CHECK.get()); OBSERVER.set(observer); return scope;
    }
    public static boolean hasObserver() { return OBSERVER.get() != null; }
    public static void record(long milliseconds) { var observer = OBSERVER.get(); if (observer != null) observer.accept(milliseconds); }
    public static void check() { Runnable check = CHECK.get(); if (check != null) check.run(); }
    @Override public void close() {
        if (previous == null) CHECK.remove(); else CHECK.set(previous);
        if (previousObserver == null) OBSERVER.remove(); else OBSERVER.set(previousObserver);
    }
}
