package demo16.backend.application.student;

import demo16.backend.entity.StudentProfile;

public interface StudentProfileService {
    StudentProfile getByStudentId(String studentId);
    void save(StudentProfile profile);
}
