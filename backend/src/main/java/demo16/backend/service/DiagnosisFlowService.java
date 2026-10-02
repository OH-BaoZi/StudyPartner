package demo16.backend.service;

import demo16.backend.dto.ChatRequestDTO;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.entity.StudentProfile;

public interface DiagnosisFlowService {
    ChatResponseDTO processDiagnosisStep(ChatRequestDTO dto);
    StudentProfile completeDiagnosis(String studentId, String sessionId);
}
