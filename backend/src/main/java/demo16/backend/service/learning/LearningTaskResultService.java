package demo16.backend.service.learning;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.OperationRequest;
import demo16.backend.mapper.LearningRecordMapper;
import demo16.backend.mapper.OperationRequestMapper;
import demo16.backend.mapper.PlanTaskMapper;
import demo16.backend.vo.learning.LearningRecordVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 只读恢复已完成任务，避免通过重新开始或提交来查看成绩。 */
@Service
@RequiredArgsConstructor
public class LearningTaskResultService {
    private final PlanTaskMapper tasks;
    private final LearningRecordMapper records;
    private final OperationRequestMapper requests;

    @Transactional(readOnly = true)
    public Map<String, Object> getCompletedResult(Long taskId, String studentId) {
        var task = tasks.selectByIdAndStudentId(taskId, studentId);
        if (task == null) throw new ResourceNotFoundException("任务不存在");
        if (!"COMPLETED".equals(task.getStatus())) return null;

        var record = records.selectLatestByTaskAndStudent(taskId, studentId);
        if (record == null) throw new ResourceNotFoundException("任务已完成，但学习记录暂不可用，请稍后重试");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("record", LearningRecordVO.from(record));
        result.put("evaluation", Map.of());
        result.put("questions", List.of());
        JSONObject started = savedResult(studentId, "TASK_START", taskId.toString());
        JSONObject submitted = null;
        if ("LISTENING".equals(task.getTaskType()) && started != null && started.getString("practiceId") != null) {
            result.put("practiceId", started.getString("practiceId"));
            result.put("material", started.get("material"));
            submitted = savedResult(studentId, "TASK_SUBMIT:LISTENING", started.getString("practiceId"));
        }
        if (submitted == null) submitted = savedResult(studentId, "TASK_SUBMIT:" + task.getTaskType(), taskId.toString());
        if (submitted != null && submitted.getJSONObject("evaluation") != null)
            result.put("evaluation", submitted.getJSONObject("evaluation"));
        if (started != null && started.getJSONArray("questions") != null)
            result.put("questions", started.getJSONArray("questions"));
        return result;
    }

    private JSONObject savedResult(String studentId, String scope, String requestId) {
        OperationRequest key = new OperationRequest();
        key.setStudentId(studentId);
        key.setScope(scope);
        key.setRequestId(requestId);
        OperationRequest saved = requests.select(key);
        if (saved == null || !"COMPLETED".equals(saved.getStatus()) || saved.getResultJson() == null)
            return null;
        return JSON.parseObject(saved.getResultJson());
    }
}
