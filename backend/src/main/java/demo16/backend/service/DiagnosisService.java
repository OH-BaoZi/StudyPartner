package demo16.backend.service;

import demo16.backend.dto.*;
import demo16.backend.entity.StudentProfile;

import java.util.List;
import java.util.Map;

public interface DiagnosisService {
    StudentProfile diagnoseByFile(DiagnosisRequestDTO dto);

    List<QuestionDTO> SubmitExam(TestRequestDTO request);

    StudentProfile getExamResult(SubmitTestDTO request);

    void saveStudentProfile(StudentProfile studentProfile);

    /** 带诊断来源保存：更新 student_profile 并写入 student_diagnosis_history（source: FILE/EXAM/CHAT） */
    void saveStudentProfile(StudentProfile studentProfile, String source);

    /** 查询学生当前学情（带缓存） */
    StudentProfile getStudentProfile(String studentId);

    /** 生成听力诊断题目 */
    ListeningTestDTO generateListeningTest(String examType);

    /** 生成口语诊断题目 */
    SpeakingTestDTO generateSpeakingTest(String examType);

    /** 评估口语诊断结果 */
    Map<String, Object> evaluateSpeaking(SpeakingSubmitDTO dto);
}
