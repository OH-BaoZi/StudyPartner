package demo16.backend.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/** Ensures existing installations have the role column expected by StudentMapper. */
@Slf4j
@Component
@RequiredArgsConstructor
public class StudentSchemaInitializer {

    private final DataSource dataSource;

    @PostConstruct
    public void ensureStudentRoleColumn() {
        try {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement columnQuery = connection.prepareStatement(
                         "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                                 + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student' AND COLUMN_NAME = 'role'")) {
                try (ResultSet resultSet = columnQuery.executeQuery()) {
                    if (resultSet.next() && resultSet.getInt(1) == 0) {
                        try (PreparedStatement alter = connection.prepareStatement(
                                "ALTER TABLE student ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'STUDENT' AFTER status")) {
                            alter.executeUpdate();
                        }
                        log.info("Added missing student.role column");
                    }
                }
                try (PreparedStatement normalize = connection.prepareStatement(
                        "UPDATE student SET role = 'STUDENT' WHERE role IS NULL OR role NOT IN ('STUDENT', 'ADMIN')")) {
                    normalize.executeUpdate();
                }
            }
        } catch (Exception e) {
            log.warn("Could not verify student.role schema; run backend/sql/2026-10-09-add-student-role.sql manually", e);
        }
    }
}
