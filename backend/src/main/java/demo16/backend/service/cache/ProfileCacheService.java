package demo16.backend.service.cache;

import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.util.RedisUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;


@Slf4j
@Service

public class ProfileCacheService {

    private static final String CACHE_PREFIX = "student:profile:";
    private static final String GENERATION_CACHE_PREFIX = "student:profile:generation:";
    private static final long CACHE_EXPIRE_MINUTES = 30;
    private static final long GENERATION_CACHE_EXPIRE_MINUTES = 2;

    @Autowired
    private StudentProfileMapper studentProfileMapper;

    @Autowired
    private RedisUtil redisUtil;

    //清除具体学生画像缓存
    public void evicProfileCache(String studentId) {
        if (studentId == null || studentId.isBlank()) return;
        evictKey(CACHE_PREFIX + studentId);
        evictKey(GENERATION_CACHE_PREFIX + studentId);
    }

    /** 语法生成使用的短时缓存；Redis 故障或未命中时始终回源数据库。 */
    public StudentProfile getProfileForGeneration(String studentId) {
        if (studentId == null || studentId.isBlank()) return null;

        String cacheKey = GENERATION_CACHE_PREFIX + studentId;
        try {
            Object cached = redisUtil.get(cacheKey);
            if (cached instanceof StudentProfile profile && studentId.equals(profile.getStudentId())) {
                log.debug("画像缓存命中，studentId={}", studentId);
                return profile;
            }
        } catch (Exception e) {
            log.warn("Redis 画像读取失败，回源数据库：{}", e.getMessage());
        }

        StudentProfile profile = studentProfileMapper.selectStudentProfileById(studentId);
        if (profile != null) updateGenerationCache(studentId, profile);
        return profile;
    }

    /** 兼容旧调用方：只读数据库，不把缓存快照当作最新画像。 */
    @Deprecated
    public StudentProfile getProfileWithCache(String studentId){
        return studentProfileMapper.selectStudentProfileById(studentId);
    }

    //手动更新缓存
    public void updateCache(String studentId, StudentProfile profile){
        try {
            String cacheKey = CACHE_PREFIX + studentId;
            redisUtil.set(cacheKey, profile,CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
            log.debug("手动更新redis,学生画像:{}",studentId);
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过手动更新缓存：{}", e.getMessage());
        }
    }

    private void updateGenerationCache(String studentId, StudentProfile profile) {
        try {
            redisUtil.set(GENERATION_CACHE_PREFIX + studentId, profile,
                    GENERATION_CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过语法生成画像缓存写入：{}", e.getMessage());
        }
    }

    private void evictKey(String key) {
        try {
            redisUtil.delete(key);
            log.info("清除画像缓存 key={}", key);
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过画像缓存清除 key={} reason={}", key, e.getMessage());
        }
    }
}
