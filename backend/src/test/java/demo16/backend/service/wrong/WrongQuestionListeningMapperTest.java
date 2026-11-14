package demo16.backend.service.wrong;

import demo16.backend.entity.WrongQuestion;
import demo16.backend.mapper.WrongQuestionMapper;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

/** 只建连接私有的临时表，遮蔽同名业务表；断开后自动清除，不迁移实际数据库。 */
@EnabledIfEnvironmentVariable(named = "LISTENING_DB_TESTS", matches = "true")
class WrongQuestionListeningMapperTest {
    Connection connection;
    SqlSession session;
    WrongQuestionMapper mapper;

    @BeforeEach
    void setup() throws Exception {
        String url = System.getenv().getOrDefault("LISTENING_DB_URL",
                "jdbc:mysql://localhost:3306/StudyHelper?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true");
        connection = DriverManager.getConnection(url, System.getenv().getOrDefault("DB_USERNAME", "root"),
                System.getenv().getOrDefault("DB_PASSWORD", ""));
        try (var sql = connection.createStatement()) {
            sql.execute("""
                    CREATE TEMPORARY TABLE wrong_question (
                        id BIGINT PRIMARY KEY AUTO_INCREMENT, student_id VARCHAR(32), source_type VARCHAR(20),
                        source_question_id BIGINT, stem TEXT, options TEXT, user_answer TEXT, correct_answer TEXT,
                        analysis TEXT, knowledge_id VARCHAR(32), knowledge_name VARCHAR(100), difficulty INT,
                        status VARCHAR(20), wrong_count INT, last_practiced_at DATETIME, due_at DATETIME,
                        created_at DATETIME DEFAULT CURRENT_TIMESTAMP, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
            sql.execute("""
                    CREATE TEMPORARY TABLE question_bank (
                        id BIGINT PRIMARY KEY, material_id BIGINT, stem TEXT, is_published BOOLEAN
                    )
                    """);
            sql.execute("""
                    CREATE TEMPORARY TABLE learning_material (
                        id BIGINT PRIMARY KEY, title VARCHAR(100), material_type VARCHAR(32),
                        content TEXT, audio_url VARCHAR(255), is_published BOOLEAN
                    )
                    """);
            sql.execute("INSERT INTO learning_material VALUES (31,'原录音','LISTENING',NULL,'/audio/one.mp3',1),"
                    + "(32,'另一段录音','LISTENING','A real transcript.','/audio/two.mp3',1)");
            sql.execute("INSERT INTO question_bank VALUES (11,31,'Same stem',1)");
            sql.execute("""
                    INSERT INTO wrong_question (id,student_id,source_type,source_question_id,stem,options,status,wrong_count,knowledge_id,due_at)
                    VALUES (7,'s1','TASK_SUBMIT',11,'Same stem','[]','UNRESOLVED',1,'kg1',NOW()),
                           (8,'s2','TASK_SUBMIT',11,'Same stem','[]','UNRESOLVED',1,'kg1',NOW()),
                           (9,'s1','WORD_TRAIN',11,'Same stem','[]','UNRESOLVED',1,'kg1',NOW()),
                           (10,'s1','MANUAL',11,'Same stem','[]','UNRESOLVED',1,'kg1',NOW())
                    """);
            String migration = Files.readString(Path.of("sql/2026-11-13-wrong-question-listening.sql"))
                    .replaceAll("(?m)^--.*$", "");
            for (String statement : migration.split(";")) {
                if (!statement.isBlank()) sql.execute(statement);
            }
        }
        Configuration config = new Configuration(new Environment("temporary-listening-test",
                new JdbcTransactionFactory(), new SingleConnectionDataSource(connection, true)));
        config.setMapUnderscoreToCamelCase(true);
        try (var xml = getClass().getResourceAsStream("/mapper/WrongQuestionMapper.xml")) {
            new XMLMapperBuilder(xml, config, "mapper/WrongQuestionMapper.xml", config.getSqlFragments()).parse();
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession(true);
        mapper = session.getMapper(WrongQuestionMapper.class);
    }

    @AfterEach
    void close() throws Exception {
        if (session != null) session.close();
        if (connection != null) connection.close();
    }

    @Test
    void migrationAndReadsKeepOwnerAndOriginalAudioWithoutInventingTranscript() {
        WrongQuestion question = mapper.selectByIdAndStudentId(7L, "s1");
        assertEquals("LISTENING", question.getPracticeType());
        assertEquals(31L, question.getMaterialId());
        assertEquals("原录音", question.getMaterialTitle());
        assertEquals("/audio/one.mp3", question.getAudioUrl());
        assertNull(question.getListeningTranscript());
        assertEquals("UNRESOLVED", question.getStatus());
        assertNull(mapper.selectByIdAndStudentId(8L, "s1"));
        assertEquals(3, mapper.selectByStudent("s1", "UNRESOLVED", "kg1", 100).size());
        assertEquals(3, mapper.selectUnresolvedByKnowledge("s1", "kg1", 100).size());
        assertEquals(3, mapper.selectDue("s1", "2099-01-01 00:00:00", 100).size());
    }

    @Test
    void wordAndManualIdsDoNotAccidentallyLinkToListeningBank() {
        for (long id : new long[] {9, 10}) {
            WrongQuestion question = mapper.selectByIdAndStudentId(id, "s1");
            assertNull(question.getPracticeType());
            assertNull(question.getMaterialId());
            assertNull(question.getAudioUrl());
        }
    }

    @Test
    void differentRecordingsStaySeparateAndUnpublishedAudioDisappears() throws Exception {
        WrongQuestion second = new WrongQuestion();
        second.setStudentId("s1");
        second.setSourceType("TASK_SUBMIT");
        second.setPracticeType("LISTENING");
        second.setMaterialId(32L);
        second.setStem("Same stem");
        second.setOptions("[]");
        second.setStatus("UNRESOLVED");
        assertEquals(1, mapper.insert(second));
        assertEquals(7L, mapper.selectListeningByMaterial("s1", "Same stem", "[]", 31L).getId());
        assertEquals(second.getId(), mapper.selectListeningByMaterial("s1", "Same stem", "[]", 32L).getId());
        assertNull(mapper.selectListeningByMaterial("s1", "Same stem", "[\"A. different\"]", 32L));
        assertEquals("A real transcript.", mapper.selectByIdAndStudentId(second.getId(), "s1").getListeningTranscript());
        try (var sql = connection.createStatement()) {
            sql.execute("UPDATE learning_material SET is_published=0 WHERE id=32");
        }
        session.clearCache();
        WrongQuestion unpublished = mapper.selectByIdAndStudentId(second.getId(), "s1");
        assertEquals("LISTENING", unpublished.getPracticeType());
        assertNull(unpublished.getAudioUrl());
        assertNull(unpublished.getListeningTranscript());
    }
}
