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
    private static final long CACHE_EXPIRE_MINUTES = 30;

    @Autowired
    private StudentProfileMapper studentProfileMapper;

    @Autowired
    private RedisUtil redisUtil;

    //清除具体学生画像缓存
    public void evicProfileCache(String studentId) {
        try {
            String cacheKey = CACHE_PREFIX + studentId;
            redisUtil.delete(cacheKey);
            log.info("清除缓存，学生画像：{}",studentId);
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过缓存清除：{}", e.getMessage());
        }
    }

    /** 兼容旧调用方：当前画像始终读取数据库，已有 Redis 画像不再作为业务依据。 */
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
}
