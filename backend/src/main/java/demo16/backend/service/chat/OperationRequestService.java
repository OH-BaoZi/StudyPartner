package demo16.backend.service.chat;

import demo16.backend.common.RequestConflictException;
import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.entity.OperationRequest;
import demo16.backend.mapper.OperationRequestMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/** 短事务认领请求；不在数据库事务中等待模型。未知写入保守拒绝再次执行。 */
@Service
@RequiredArgsConstructor
public class OperationRequestService {
    private final OperationRequestMapper mapper;
    private final ChatHistoryService history;

    public static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    public record Claim(OperationRequest request, boolean replayed) { }

    @Transactional
    public Claim claimChat(ChatRequestDTO dto) {
        if (dto.getContent() == null || dto.getContent().isBlank() || dto.getContent().length() > 30000)
            throw new IllegalArgumentException("消息内容不能为空且不能超过30000字");
        if (dto.getRequestId() == null || dto.getRequestId().isBlank()) dto.setRequestId(UUID.randomUUID().toString());
        if (dto.getSessionId() == null || dto.getSessionId().isBlank())
            dto.setSessionId(hash("chat-session\n" + dto.getRequestId()).substring(0, 32));
        if (dto.getSessionId().length() > 32) throw new IllegalArgumentException("会话标识不能超过32个字符");
        Claim claim = claim(dto.getStudentId(), "CHAT", dto.getRequestId(), dto.getSessionId() + "\n" + dto.getContent(), true);
        // 首次认领与用户消息同事务提交；恢复失败请求时不重复保存用户消息。
        if ("NEW".equals(claim.request().getResultJson())) {
            history.save(dto.getStudentId(), dto.getSessionId(), "user", dto.getContent(), "agent");
            claim.request().setResultJson(null);
        }
        return claim;
    }

    @Transactional
    public Claim claim(String studentId, String scope, String requestId, String input, boolean retryFailed) {
        if (requestId == null || !requestId.matches("[A-Za-z0-9_.:-]{1,128}")) throw new IllegalArgumentException("请求标识无效");
        // 统一锁序：先锁学生再插入/锁请求，避免并发 INSERT IGNORE 后的共享锁升级死锁。
        if (mapper.lockStudent(studentId) == null) throw new IllegalArgumentException("当前学生不存在");
        OperationRequest key = new OperationRequest();
        key.setStudentId(studentId); key.setScope(scope); key.setRequestId(requestId);
        key.setFingerprint(hash(input)); key.setStatus("RUNNING");
        boolean created = mapper.insertIfAbsent(key) == 1;
        OperationRequest row = mapper.lock(key);
        if (!key.getFingerprint().equals(row.getFingerprint())) throw new RequestConflictException("请求标识已用于不同内容，请重新发送");
        if ("COMPLETED".equals(row.getStatus())) return new Claim(row, true);
        if (!created && !(retryFailed && "FAILED".equals(row.getStatus())))
            throw new RequestConflictException("同一请求仍在处理或写入结果待核对，请稍后重试并检查已保存的结果");
        row.setStatus("RUNNING"); row.setResultJson(null); mapper.update(row);
        if (created) row.setResultJson("NEW");
        return new Claim(row, false);
    }

    @Transactional
    public void complete(OperationRequest request, String result) {
        request.setStatus("COMPLETED"); request.setResultJson(result);
        if (mapper.update(request) != 1) throw new IllegalStateException("请求状态保存失败");
    }

    @Transactional
    public void completeChat(OperationRequest request, demo16.backend.dto.ChatResponseDTO response) {
        history.saveResponse(request.getStudentId(), response.getSessionId(), response);
        complete(request, com.alibaba.fastjson2.JSON.toJSONString(response));
    }

    @Transactional
    public void fail(OperationRequest request) {
        request.setStatus("FAILED"); request.setResultJson(null); mapper.update(request);
    }
}
