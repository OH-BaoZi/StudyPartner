package demo16.backend.dto;

import lombok.Data;

@Data
public class RestartListeningTaskDTO {
    private Long taskId;
    /** 当前一轮由服务端发放的练习编号，同时用作重练请求的幂等标识。 */
    private String practiceId;
}
