package demo16.backend.application.learning;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LearningReportMapperTest {
    @Test
    void reportMappersBindIdentityAndTimeWithoutSilentlyTruncatingHistory() throws Exception {
        for (String mapper : new String[]{"LearningRecordMapper", "StudentDiagnosisHistoryMapper"}) {
            Configuration configuration = new Configuration();
            String resource = "mapper/" + mapper + ".xml";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(input);
                new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
            }
            Map<String, Object> params = new HashMap<>();
            params.put("studentId", "owner-only");
            params.put("end", LocalDateTime.parse("2026-11-12T15:00:00"));
            params.put("start", LocalDateTime.parse("2026-11-06T00:00:00"));
            String statement = "demo16.backend.mapper." + mapper + ".selectForReport";
            BoundSql weekly = configuration.getMappedStatement(statement).getBoundSql(params);
            String sql = weekly.getSql().replaceAll("\\s+", " ").toLowerCase();
            assertTrue(sql.contains("student_id = ?"));
            assertTrue(sql.contains("<= ?"));
            assertTrue(sql.contains(">= ?"));
            assertFalse(sql.contains("limit"));
            assertEquals(3, weekly.getParameterMappings().size());
            params.put("start", null);
            BoundSql overall = configuration.getMappedStatement(statement).getBoundSql(params);
            assertFalse(overall.getSql().contains(">="));
            assertEquals(2, overall.getParameterMappings().size());
        }
    }
}
