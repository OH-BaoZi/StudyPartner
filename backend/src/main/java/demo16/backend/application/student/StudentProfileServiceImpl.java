package demo16.backend.application.student;

import demo16.backend.entity.StudentProfile;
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
        return profileCacheService.getProfileWithCache(studentId);
    }

    @Override
    public void save(StudentProfile profile) {
        if (profile == null || profile.getStudentId() == null || profile.getStudentId().isBlank()) {
            throw new IllegalArgumentException("学生画像缺少 studentId");
        }
        StudentProfile existing = profileMapper.selectStudentProfileById(profile.getStudentId());
        if (existing != null) {
            profile.setId(existing.getId());
            profileMapper.updateStudentProfile(profile);
        } else {
            profileMapper.insertStudentProfile(profile);
        }
        profileCacheService.updateCache(profile.getStudentId(), profile);
        log.info("保存学生画像，studentId={}", profile.getStudentId());
    }
}
