package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.*;
import demo16.backend.entity.StudentDiagnosisHistory;
import demo16.backend.entity.StudentProfile;
import demo16.backend.vo.student.StudentProfileVO;
import demo16.backend.vo.diagnosis.DiagnosisHistoryVO;
import demo16.backend.application.diagnosis.DiagnosisHistoryService;
import demo16.backend.service.DiagnosisFlowService;
import demo16.backend.service.DiagnosisService;
import demo16.backend.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/diagonsis")
@Slf4j
public class DiagonsisController {

    @Autowired
    private DiagnosisService diagnosisService;

    @Autowired
    private DiagnosisFlowService diagnosisFlowService;

    @Autowired
    private DiagnosisHistoryService diagnosisHistoryService;

    @Autowired
    private CurrentUser currentUser;
    @Autowired private demo16.backend.service.learning.DiagnosisSessionService sessions;

    //查询学生当前学情（用于学习计划页等展示，未诊断时 data 为 null）
    @GetMapping("/profile/{studentId}")
    public Result getProfile(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        StudentProfile profile = diagnosisService.getStudentProfile(studentId);
        return Result.success(StudentProfileVO.from(profile));
    }

    //查询学情诊断历史（最新在前）
    @GetMapping("/history/{studentId}")
    public Result getHistory(@PathVariable String studentId,
                             @RequestParam(defaultValue = "20") int limit) {
        studentId = currentUser.requiredStudentId();
        List<StudentDiagnosisHistory> history = diagnosisHistoryService.getByStudent(studentId, limit);
        return Result.success(history.stream().map(DiagnosisHistoryVO::from).toList());
    }

    //1、获取学生上传学习资料
    @PostMapping("/uploadfile")
    public Result diagnoseByFile(@ModelAttribute DiagnosisRequestDTO dto){
        dto.setStudentId(currentUser.requiredStudentId());
        if (dto.getStudentId() == null || dto.getStudentId().isEmpty()) {
            log.error("学生ID不能为空");
            return Result.error("学生ID不能为空");
        }

        if ((dto.getFile() == null || dto.getFile().isEmpty()) &&
                (dto.getDescription() == null || dto.getDescription().isEmpty())) {
            log.error("资料图片,文字描述为空");
            return Result.error("请上传资料图片或填写文字描述");
        }

        log.info("开始分析学生 {} 的学习资料", dto.getStudentId());
        try {
            StudentProfile profile = diagnosisService.diagnoseByFile(dto);
            log.info("分析完成");
            return Result.success(StudentProfileVO.from(profile));
        } catch (Exception e) {
            log.error("诊断失败: {}", e.getMessage(), e);
            return Result.error("诊断失败：" + e.getMessage());
        }
    }

    //2、提供试卷测试
    @PostMapping("/exam")
    public Result SubmitExam(@RequestBody TestRequestDTO request){
        request.setStudentId(currentUser.requiredStudentId());
        List<QuestionDTO> result = diagnosisService.SubmitExam(request);
        log.info("上传试卷");
        return Result.success(result);
    }

    //3、判断测试结果并分析
    @PostMapping("/submit")
    public Result submitTest(@RequestBody SubmitTestDTO dto) {
        try {
            dto.setStudentId(currentUser.requiredStudentId());
            StudentProfile result = diagnosisService.getExamResult(dto);
            return Result.success(result);
        } catch (Exception e) {
            log.error("测试诊断失败: {}", e.getMessage(), e);
            return Result.error("诊断失败：" + e.getMessage());
        }
    }

    //4、生成听力诊断题目
    @PostMapping("/listening/generate")
    public Result generateListening(@RequestBody Map<String, String> body) {
        try {
            String examType = body.getOrDefault("examType", "CET4");
            String student = currentUser.requiredStudentId();
            sessions.read(student, body.get("testId"));
            ListeningTestDTO result = diagnosisService.generateListeningTest(examType);
            Map<String, Object> stored = sessions.attach(student, body.get("testId"), "listening", new java.util.LinkedHashMap<>(com.alibaba.fastjson2.JSON.parseObject(com.alibaba.fastjson2.JSON.toJSONString(result))));
            result = com.alibaba.fastjson2.JSON.parseObject(com.alibaba.fastjson2.JSON.toJSONString(stored), ListeningTestDTO.class);
            result.setQuestions(demo16.backend.service.learning.DiagnosisSessionService.visible(result.getQuestions()));
            return Result.success(result);
        } catch (Exception e) {
            log.error("生成听力题目失败: {}", e.getMessage(), e);
            return Result.error("生成听力题目失败：" + e.getMessage());
        }
    }

    //5、生成口语诊断题目
    @PostMapping("/speaking/generate")
    public Result generateSpeaking(@RequestBody Map<String, String> body) {
        try {
            String examType = body.getOrDefault("examType", "CET4");
            String student = currentUser.requiredStudentId();
            sessions.read(student, body.get("testId"));
            SpeakingTestDTO result = diagnosisService.generateSpeakingTest(examType);
            Map<String, Object> stored = sessions.attach(student, body.get("testId"), "speaking", Map.of("prompts", result.getPrompts()));
            result = com.alibaba.fastjson2.JSON.parseObject(com.alibaba.fastjson2.JSON.toJSONString(stored), SpeakingTestDTO.class);
            return Result.success(result);
        } catch (Exception e) {
            log.error("生成口语题目失败: {}", e.getMessage(), e);
            return Result.error("生成口语题目失败：" + e.getMessage());
        }
    }

    //6、评估口语诊断结果
    @PostMapping("/speaking/evaluate")
    public Result evaluateSpeaking(@RequestBody SpeakingSubmitDTO dto) {
        try {
            dto.setStudentId(currentUser.requiredStudentId());
            Map<String, Object> result = diagnosisService.evaluateSpeaking(dto);
            return Result.success(result);
        } catch (Exception e) {
            log.error("口语评估失败: {}", e.getMessage(), e);
            return Result.error("口语评估失败：" + e.getMessage());
        }
    }

    //7、对话式诊断：开始诊断（AI 先发问）
    @PostMapping("/chat/start")
    public Result startChatDiagnosis(@RequestBody Map<String, String> body) {
        ChatRequestDTO dto = new ChatRequestDTO();
        dto.setStudentId(currentUser.requiredStudentId());
        // content 留空 => AI 先发第一个问题
        ChatResponseDTO resp = diagnosisFlowService.processDiagnosisStep(dto);
        return Result.success(resp);
    }

    //8、对话式诊断：学生回答后推进
    @PostMapping("/chat/answer")
    public Result answerChatDiagnosis(@RequestBody ChatRequestDTO dto) {
        dto.setStudentId(currentUser.requiredStudentId());
        ChatResponseDTO resp = diagnosisFlowService.processDiagnosisStep(dto);
        return Result.success(resp);
    }
}
