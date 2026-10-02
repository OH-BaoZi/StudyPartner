package demo16.backend.service.cache;

import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.util.RedisUtil;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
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

    //获取学生画像带redis缓存 没有再查询Mysql
    public StudentProfile getProfileWithCache(String studentId){
        //先查redis（Redis 不可用时直接静默跳过，回退查 MySQL）
        try {
            String cacheKey = CACHE_PREFIX + studentId;
            Object cached = redisUtil.get(cacheKey);
            if(cached != null && cached instanceof StudentProfile){
                log.info("redis命中,学生画像：{}",studentId);
                return (StudentProfile) cached;
            }
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过缓存读取：{}", e.getMessage());
        }

        //未命中 / Redis 不可用，查询mysql
        log.debug("从mysql中获取学生画像:{}",studentId);
        StudentProfile profile = studentProfileMapper.selectStudentProfileById(studentId);

        //写入redis缓存（Redis 不可用时静默跳过）
        if(profile != null){
            try {
                String cacheKey = CACHE_PREFIX + studentId;
                redisUtil.set(cacheKey, profile,CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
                log.debug("已缓存到redis,学生画像为：{}",studentId);
            } catch (Exception e) {
                log.warn("Redis 不可用，跳过缓存写入：{}", e.getMessage());
            }
        }
        return profile;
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
