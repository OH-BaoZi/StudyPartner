package demo16.backend.service.wrong;

import com.alibaba.fastjson2.JSON;
import demo16.backend.dto.WrongQuestionDraftDTO;
import demo16.backend.entity.WrongQuestion;
import demo16.backend.service.chat.OperationRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WrongQuestionDraftService {
    private final WrongQuestionService questions;
    private final OperationRequestService requests;

    @Transactional
    public WrongQuestion save(String studentId, WrongQuestionDraftDTO draft) {
        if (draft.getStem() == null || draft.getStem().isBlank() || draft.getStem().length() > 20000)
            throw new IllegalArgumentException("题干不能为空且不能超过20000字");
        if (draft.getDifficulty() != null && (draft.getDifficulty() < 1 || draft.getDifficulty() > 5))
            throw new IllegalArgumentException("难度应为1到5，未知时留空");
        if (draft.getOptions() != null && !(draft.getOptions() instanceof List<?>) && !(draft.getOptions() instanceof String))
            throw new IllegalArgumentException("选项格式无效");
        if (draft.getRequestId() == null || draft.getRequestId().isBlank()) draft.setRequestId(UUID.randomUUID().toString());
        var claim = requests.claim(studentId, "QUESTION_DRAFT", draft.getRequestId(), JSON.toJSONString(draft), false);
        if (claim.replayed()) return JSON.parseObject(claim.request().getResultJson(), WrongQuestion.class);
        WrongQuestion question = questions.recordWrong(studentId, WrongQuestion.SOURCE_MANUAL, null,
                draft.getStem(), draft.getOptions() instanceof String text ? text : JSON.toJSONString(draft.getOptions()),
                draft.getUserAnswer(), draft.getCorrectAnswer(), draft.getAnalysis(), draft.getKnowledgePoint(), draft.getDifficulty());
        if (question == null) throw new IllegalStateException("题目保存失败");
        requests.complete(claim.request(), JSON.toJSONString(question));
        return question;
    }
}
