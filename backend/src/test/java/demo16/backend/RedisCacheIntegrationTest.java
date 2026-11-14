package demo16.backend;

import demo16.backend.entity.StudentProfile;
import demo16.backend.service.cache.ProfileCacheService;
import demo16.backend.util.RedisUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "P0_DB_TESTS", matches = "true")
@SpringBootTest(properties = {"jwt.secret=cache-integration-only-32-byte-secret", "vector.local.auto-build=false"})
class RedisCacheIntegrationTest {
    @Autowired ProfileCacheService cache;
    @Autowired RedisUtil redis;
    @Autowired JdbcTemplate jdbc;

    @Test void authenticatedRedisRoundTripRetainsProfileTypeAndSupportsEviction() {
        assertTrue(jdbc.queryForObject("select database()", String.class).startsWith("studyhelper_p0_"));
        String student = "cache_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String key = "student:profile:" + student;
        StudentProfile profile = new StudentProfile();
        profile.setStudentId(student); profile.setGrammarScore(67);
        try {
            cache.updateCache(student, profile);
            assertInstanceOf(StudentProfile.class, redis.get(key), "不能用静默回退 MySQL 冒充 Redis 可用");
            StudentProfile restored = (StudentProfile) redis.get(key);
            assertEquals(student, restored.getStudentId()); assertEquals(67, restored.getGrammarScore());
            assertNull(cache.getProfileWithCache(student), "缓存中的历史画像不得替代数据库当前画像");
            cache.evicProfileCache(student);
            assertNull(redis.get(key));
        } finally {
            redis.delete(key);
        }
    }
}
