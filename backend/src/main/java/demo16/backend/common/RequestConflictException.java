package demo16.backend.common;

/** 同一请求仍在执行，或写入结果未知，禁止自动再次写入。 */
public class RequestConflictException extends RuntimeException {
    public RequestConflictException(String message) { super(message); }
}
