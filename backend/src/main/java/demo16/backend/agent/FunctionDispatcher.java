package demo16.backend.agent;

import demo16.backend.dto.SubmitTaskDTO;
import demo16.backend.dto.TaskResultDTO;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.StudentProfile;
import demo16.backend.function.*;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.ILoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.stream.Task;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class FunctionDispatcher {

    @Autowired
    private VocabularyTool vocabularyTool;
    @Autowired
    private ReadingTool readingTool;
    @Autowired
    private ListeningTool listeningTool;
    @Autowired
    private SpeakingTool speakingTool;
    @Autowired
    private GrammarTool grammarTool;

    private final Map<String, LearningTool> toolMap = new HashMap<>();

    @PostConstruct
    public void init() {
        toolMap.put("VOCABULARY", vocabularyTool);
        toolMap.put("READING", readingTool);
        toolMap.put("GRAMMAR", grammarTool);
        toolMap.put("LISTENING", listeningTool);
        toolMap.put("SPEAKING", speakingTool);
        log.info("功能调度器初始化完成，已注册工具: {}", toolMap.keySet());
    }

    public TaskResultDTO dispatchPrepare(PlanTask task, StudentProfile profile){
        LearningTool tool = toolMap.get(task.getTaskType());
        if (tool == null){
            log.warn("暂不支持的任务类型：{}",task.getTaskType());
            throw new RuntimeException("暂不支持的任务类型："+task.getTaskType());
        }
        return tool.prepare(task, profile);
    }

    public Map<String , Object> dispatchEvaluate(PlanTask task, SubmitTaskDTO dto){
        LearningTool tool = toolMap.get(task.getTaskType());
        if (tool == null){
            throw new RuntimeException("暂不支持的任务类型"+task.getTaskType());
        }
        return tool.evaluate(task, dto);
    }

}
