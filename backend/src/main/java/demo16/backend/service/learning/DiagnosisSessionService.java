package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.OperationRequest;
import demo16.backend.entity.QuestionBank;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.service.chat.OperationRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

/** 诊断与训练复用持久化请求账本；所有题目、答案和文本评价均绑定服务端会话。 */
@Service
@RequiredArgsConstructor
public class DiagnosisSessionService {
    private final OperationRequestService operations;
    private final OperationRequestMapper requests;

    @Transactional
    public String create(String student, String examType, List<QuestionBank> questions) {
        String id = UUID.randomUUID().toString();
        var claim = operations.claim(student, "DIAG_ISSUE", id, examType, false);
        operations.complete(claim.request(), JSON.toJSONString(Map.of("examType", examType,
                "written", questions, "expiresAt", Instant.now().plusSeconds(7200).toEpochMilli())));
        return id;
    }

    public JSONObject read(String student, String id) {
        return parse(find(student, id, false));
    }

    private OperationRequest find(String student, String id, boolean lock) {
        if (id == null || !id.matches("[a-f0-9-]{36}")) throw new IllegalArgumentException("请重新开始诊断，获取有效测试编号");
        OperationRequest key = new OperationRequest();
        key.setStudentId(student); key.setScope("DIAG_ISSUE"); key.setRequestId(id);
        OperationRequest row = lock ? requests.lock(key) : requests.select(key);
        if (row == null || !"COMPLETED".equals(row.getStatus())) throw new ResourceNotFoundException("测试不存在或不属于当前账号");
        return row;
    }

    private JSONObject parse(OperationRequest row) {
        JSONObject data = JSON.parseObject(row.getResultJson());
        if (data.getLongValue("expiresAt") <= Instant.now().toEpochMilli()) throw new IllegalArgumentException("测试已过期，请重新诊断");
        return data;
    }

    @Transactional
    public Map<String, Object> attach(String student, String id, String part, Map<String, Object> value) {
        if (requests.lockStudent(student) == null) throw new ResourceNotFoundException("学生不存在");
        OperationRequest row = find(student, id, true);
        JSONObject data = parse(row);
        if (data.getJSONObject(part) != null) return data.getJSONObject(part);
        OperationRequest submitted = new OperationRequest();
        submitted.setStudentId(student); submitted.setScope("DIAG_SUBMIT"); submitted.setRequestId(id);
        if (requests.select(submitted) != null) throw new IllegalArgumentException("测试已经提交");
        data.put(part, value); row.setResultJson(data.toJSONString());
        if (requests.update(row) != 1) throw new IllegalStateException("测试内容保存失败");
        return value;
    }

    @Transactional
    public String saveEvaluation(String student, String testId, Integer promptId, String transcript, Map<String, Object> score) {
        String id = testId + ":" + promptId;
        var claim = operations.claim(student, "DIAG_SPEECH", id, transcript, false);
        if (!claim.replayed()) operations.complete(claim.request(), JSON.toJSONString(score));
        return id;
    }

    public JSONObject evaluation(String student, String id) {
        OperationRequest key = new OperationRequest(); key.setStudentId(student); key.setScope("DIAG_SPEECH"); key.setRequestId(id);
        OperationRequest row = requests.select(key);
        if (row == null || !"COMPLETED".equals(row.getStatus())) throw new IllegalArgumentException("口语文本尚未完成服务端评价");
        return JSON.parseObject(row.getResultJson());
    }

    public static List<Map<String, Object>> visible(List<Map<String, Object>> questions) {
        return questions.stream().map(q -> {
            Map<String, Object> v = new LinkedHashMap<>();
            for (String field : List.of("questionId", "stem", "options", "promptId", "text"))
                if (q.get(field) != null) v.put(field, q.get(field));
            return v;
        }).toList();
    }
}
