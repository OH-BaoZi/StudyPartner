package demo16.backend.service;

import demo16.backend.application.student.StudentProfileServiceImpl;
import demo16.backend.common.PracticeGenerationException;
import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.StudentProfileMapper;
import demo16.backend.service.cache.ProfileCacheService;
import demo16.backend.util.RedisUtil;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileGenerationCacheTest {
    private static final String KEY = "student:profile:generation:student-1";

    private ProfileCacheService cache(StudentProfileMapper mapper, RedisUtil redis) {
        ProfileCacheService cache = new ProfileCacheService();
        ReflectionTestUtils.setField(cache, "studentProfileMapper", mapper);
        ReflectionTestUtils.setField(cache, "redisUtil", redis);
        return cache;
    }

    @Test
    void generationCacheHitAvoidsDatabaseRead() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student-1");
        when(redis.get(KEY)).thenReturn(profile);

        assertSame(profile, cache(mapper, redis).getProfileForGeneration("student-1"));

        verifyNoInteractions(mapper);
        verify(redis, never()).set(anyString(), any(), anyLong(), any(TimeUnit.class));
    }

    @Test
    void cacheMissLoadsDatabaseAndWritesShortLivedSnapshot() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student-1");
        when(mapper.selectStudentProfileById("student-1")).thenReturn(profile);

        assertSame(profile, cache(mapper, redis).getProfileForGeneration("student-1"));

        verify(mapper).selectStudentProfileById("student-1");
        verify(redis).set(KEY, profile, 2, TimeUnit.MINUTES);
    }

    @Test
    void redisFailureFallsBackToDatabase() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        StudentProfile profile = new StudentProfile();
        profile.setStudentId("student-1");
        when(redis.get(KEY)).thenThrow(new IllegalStateException("redis unavailable"));
        when(mapper.selectStudentProfileById("student-1")).thenReturn(profile);

        assertSame(profile, cache(mapper, redis).getProfileForGeneration("student-1"));
        verify(mapper).selectStudentProfileById("student-1");
    }

    @Test
    void failureDeletingOneProfileKeyDoesNotSkipTheOtherKey() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        doThrow(new IllegalStateException("redis unavailable"))
                .when(redis).delete("student:profile:student-1");

        cache(mapper, redis).evicProfileCache("student-1");

        verify(redis).delete("student:profile:student-1");
        verify(redis).delete(KEY);
    }

    @Test
    void databaseFailureIsNotSilentlyConvertedToMissingProfile() {
        StudentProfileMapper mapper = mock(StudentProfileMapper.class);
        RedisUtil redis = mock(RedisUtil.class);
        ProfileCacheService cache = cache(mapper, redis);
        when(mapper.selectStudentProfileById("student-1"))
                .thenThrow(new IllegalStateException("database unavailable"));
        var profiles = new StudentProfileServiceImpl(mapper, cache);

        PracticeGenerationException error = assertThrows(PracticeGenerationException.class,
                () -> profiles.getForGeneration("student-1"));

        assertTrue(error.getMessage().contains("无法读取最新学情"));
    }
}
