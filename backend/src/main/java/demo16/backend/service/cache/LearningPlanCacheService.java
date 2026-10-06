package demo16.backend.service.cache;

import demo16.backend.entity.LearningPlan;
import demo16.backend.mapper.LearningPlanMapper;
import demo16.backend.util.RedisUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class LearningPlanCacheService {

    private static final String CACHE_PREFIX = "student:plan";
    private static final long CACHE_EXPIRE_MINUTES = 60;

    @Autowired
    private LearningPlanMapper learningPlanMapper;

    @Autowired
    private RedisUtil redisUtil;

    //查询当前学习计划
    public LearningPlan getLearningPlan(String studentId) {

        //先查redis（Redis 不可用时静默跳过，回退查 MySQL）
        try {
            String cacheKey = CACHE_PREFIX + studentId;
            Object cached = redisUtil.get(cacheKey);
            if (cached != null && cached instanceof LearningPlan) {
                log.debug("redis命中，学习计划：{}", studentId);
                return (LearningPlan) cached;
            }
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过缓存读取：{}", e.getMessage());
        }

        //未命中 / Redis 不可用，从mysql中查询
        log.debug("从mysql中查询学习计划：{}", studentId);
        LearningPlan plan = learningPlanMapper.selectPlanByStudentId(studentId);

        //写入缓存（Redis 不可用时静默跳过，只有查到数据才缓存）
        if (plan != null) {
            try {
                String cacheKey = CACHE_PREFIX + studentId;
                redisUtil.set(cacheKey, plan, CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
                log.debug("已缓存学习计划：{}", studentId);
            } catch (Exception e) {
                log.warn("Redis 不可用，跳过缓存写入：{}", e.getMessage());
            }
        }
        return plan;
    }

    //清除缓存
    public void evictLearningPlan(String studentId) {
        try {
            String cacheKey = CACHE_PREFIX + studentId;
            redisUtil.delete(cacheKey);
            log.info("清除缓存,学习计划：{}", studentId);
        } catch (Exception e) {
            log.warn("Redis 不可用，跳过缓存清除：{}", e.getMessage());
        }
    }
}
