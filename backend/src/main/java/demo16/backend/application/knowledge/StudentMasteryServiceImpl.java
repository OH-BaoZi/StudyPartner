package demo16.backend.application.knowledge;

import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.service.KnowledgeMasteryService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StudentMasteryServiceImpl implements StudentMasteryService {
    private final KnowledgeMasteryService knowledgeMasteryService;

    public StudentMasteryServiceImpl(KnowledgeMasteryService knowledgeMasteryService) {
        this.knowledgeMasteryService = knowledgeMasteryService;
    }

    @Override
    public List<StudentKnowledgeMastery> getByStudentId(String studentId) {
        return knowledgeMasteryService.getMasteryList(studentId);
    }
}
