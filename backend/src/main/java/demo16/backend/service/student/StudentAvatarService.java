package demo16.backend.service.student;

import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.entity.Student;
import demo16.backend.mapper.StudentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class StudentAvatarService {
    private final StudentMapper studentMapper;
    private final AvatarStorageService storage;

    public StudentAvatarService(StudentMapper studentMapper, AvatarStorageService storage) {
        this.studentMapper = studentMapper;
        this.storage = storage;
    }

    @Transactional
    public Student updateAvatar(String studentId, MultipartFile file) {
        // 串行更新同一个账号，确保并发更换时清理的是被替换的头像。
        Student student = studentMapper.selectByIdForUpdate(studentId);
        if (student == null) throw new ResourceNotFoundException("学生不存在");
        String previousUrl = student.getAvatarUrl();
        String newUrl = storage.store(file);
        boolean synchronizedTransaction = TransactionSynchronizationManager.isSynchronizationActive();
        if (synchronizedTransaction) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) storage.delete(previousUrl);
                    else if (status == STATUS_ROLLED_BACK) storage.delete(newUrl);
                    // 提交结果未知时保留两份文件，避免删除可能已经生效的头像。
                }
            });
        }
        try {
            if (studentMapper.updateAvatar(studentId, newUrl) != 1) {
                throw new ResourceNotFoundException("学生不存在");
            }
            if (!synchronizedTransaction) storage.delete(previousUrl);
            student.setAvatarUrl(newUrl);
            return student;
        } catch (RuntimeException e) {
            if (!synchronizedTransaction) storage.delete(newUrl);
            throw e;
        }
    }
}
