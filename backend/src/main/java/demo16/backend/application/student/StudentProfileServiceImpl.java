package demo16.backend.application.student;

import demo16.backend.entity.StudentProfile;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.service.cache.ProfileCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class StudentProfileServiceImpl implements StudentProfileService {
    private final StudentProfileMapper profileMapper;
    private final ProfileCacheService profileCacheService;

    public StudentProfileServiceImpl(StudentProfileMapper profileMapper,
                                     ProfileCacheService profileCacheService) {
        this.profileMapper = profileMapper;
        this.profileCacheService = profileCacheService;
    }

    @Override
    public StudentProfile getByStudentId(String studentId) {
        return getLatestByStudentId(studentId);
    }

    @Override
    public StudentProfile getLatestByStudentId(String studentId) {
        return profileMapper.selectStudentProfileById(studentId);
    }

    @Override
    public StudentProfile getForGeneration(String studentId) {
        try {
            return profileCacheService.getProfileForGeneration(studentId);
        } catch (RuntimeException e) {
            log.warn("语法出题无法读取当前学生画像，studentId={} type={}",
                    studentId, e.getClass().getSimpleName());
            throw new PracticeGenerationException("暂时无法读取最新学情，语法练习未生成，请稍后重试");
        }
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void save(StudentProfile profile) {
        if (profile == null || profile.getStudentId() == null || profile.getStudentId().isBlank()) {
            throw new IllegalArgumentException("学生画像缺少 studentId");
        }
        StudentProfile existing = profileMapper.selectStudentProfileById(profile.getStudentId());
        if (existing != null) {
            profile.setId(existing.getId());
            if (profileMapper.updateStudentProfile(profile) != 1) throw new IllegalStateException("画像更新失败");
        } else {
            if (profileMapper.insertStudentProfile(profile) != 1) throw new IllegalStateException("画像保存失败");
        }
        // 数据库提交后再失效缓存，回滚时继续保留原有有效画像。
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() {
                            profileCacheService.evicProfileCache(profile.getStudentId());
                        }
                    });
        } else {
            profileCacheService.evicProfileCache(profile.getStudentId());
        }
        log.info("保存学生画像，studentId={}", profile.getStudentId());
    }
}
