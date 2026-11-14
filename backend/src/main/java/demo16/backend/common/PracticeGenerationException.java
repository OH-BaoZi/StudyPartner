package demo16.backend.common;

/** 出题或核题暂未成功；不发放未经校验的练习，允许用户重试。 */
public class PracticeGenerationException extends RuntimeException {
    public PracticeGenerationException(String message) {
        super(message);
    }
}
