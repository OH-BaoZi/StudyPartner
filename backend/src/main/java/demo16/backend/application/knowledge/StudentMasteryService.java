package demo16.backend.application.knowledge;

import demo16.backend.entity.StudentKnowledgeMastery;

import java.util.List;

public interface StudentMasteryService {
    List<StudentKnowledgeMastery> getByStudentId(String studentId);
}
