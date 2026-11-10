package demo16.backend.entity;

import lombok.Data;

@Data
public class OperationRequest {
    private String studentId;
    private String scope;
    private String requestId;
    private String fingerprint;
    private String status;
    private String resultJson;
}
