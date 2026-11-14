package demo16.backend.service;

import demo16.backend.entity.StudentProfile;
import demo16.backend.mapper.StudentProfileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "PROFILE_FRESHNESS_DB_TESTS", matches = "true")
@MybatisTest(properties = {
        "mybatis.mapper-locations=classpath:mapper/StudentProfileMapper.xml",
        "mybatis.configuration.map-underscore-to-camel-case=true",
        "mybatis.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class StudentProfileMapperLatestTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired StudentProfileMapper profiles;
    private String student;

    @BeforeEach
    void seed() {
        assertTrue(jdbc.queryForObject("SELECT DATABASE()", String.class)
                .toLowerCase(Locale.ROOT).startsWith("studyhelper_p0_"), "只能使用隔离验收库");
        student = "latest_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        // 仅在本测试连接中模拟兼容旧结构的多条画像，不改动现有表及唯一约束。
        jdbc.execute("CREATE TEMPORARY TABLE student_profile (id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                + "student_id VARCHAR(32),writing_score INT,speaking_score INT NULL,is_active BOOLEAN,diagnosed_at DATETIME)");
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("DROP TEMPORARY TABLE IF EXISTS student_profile");
    }

    private void profile(int score, String time, boolean active) {
        jdbc.update("INSERT INTO student_profile(student_id,writing_score,is_active,diagnosed_at) VALUES(?,?,?,?)",
                student, score, active, time);
    }

    @Test
    void newestAssessmentWinsEvenWhenItIsZeroAndAnOlderAssessmentHasALargerId() {
        profile(0, "2026-11-14 09:22:19", true);
        profile(80, "2026-11-13 14:50:14", true);
        profile(99, "2026-11-14 10:00:00", false);

        StudentProfile latest = profiles.selectStudentProfileById(student);

        assertEquals(0, latest.getWritingScore());
        assertNull(latest.getSpeakingScore());
        assertEquals(student, latest.getStudentId());
    }

    @Test
    void equalAssessmentTimesUseTheMostRecentlySavedRow() {
        profile(80, "2026-11-14 09:22:19", true);
        profile(0, "2026-11-14 09:22:19", true);

        assertEquals(0, profiles.selectStudentProfileById(student).getWritingScore());
    }
}
