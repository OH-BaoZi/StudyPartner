package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.entity.LearningRecord;
import demo16.backend.entity.PlanTask;
import demo16.backend.entity.Word;

import java.util.List;

public interface LearningService {

    PlanOverviewDTO getActivePlanOverview(String studentId);

    List<PlanSectionDTO> getPlanSections(Long planId, String studentId);

    List<PlanTask> getTasksBySection(TaskQueryDTO query, String studentId);

    Object getTaskDetail(Long taskId, String studentId);

    TaskResultDTO startTask(StartTaskDTO dto);

    LearningRecord submitTask(SubmitTaskDTO dto);

    LearningRecord submitSpeech(SpeechSubmissionDTO dto);

    List<LearningRecord> getRecords(String studentId, Integer limit);

    // 获取随机单词（供无任务ID时直接训练使用）
    List<Word> getRandomWords(String category, int count);

    // 获取听力材料列表（按类型筛选）
    List<LearningMaterial> getListeningMaterials(String category);

    // 获取听力材料可用的年份列表
    List<String> getListeningYears();

    // 根据ID获取听力材料详情
    LearningMaterial getMaterialById(Long id);
}
