USE StudyHelper;

CREATE TABLE IF NOT EXISTS learning_memory (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    memory_type VARCHAR(32) NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_id VARCHAR(64) NULL,
    summary VARCHAR(1000) NOT NULL,
    facts JSON NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_learning_memory_student_time (student_id, created_at),
    KEY idx_learning_memory_type (student_id, memory_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='长期学习记忆与任务后摘要';
