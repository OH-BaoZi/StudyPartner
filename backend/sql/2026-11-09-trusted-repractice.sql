-- P0-01：服务端练习快照、归属和一次性批改结果。
-- 前置：已存在 student、wrong_question、learning_record、student_knowledge_mastery、
-- learning_memory；这些表须使用 InnoDB。请先在目标库 SELECT DATABASE() 并备份结构。
-- 不自动导入种子，不修改已有题目/成绩。旧客户端须先调用 similar 或 practice 获取 practiceId，
-- 再仅提交 {practiceId,userAnswer}；无 practiceId 的旧请求明确失败，不回退客户端判分。
CREATE TABLE IF NOT EXISTS wrong_question_practice (
    id VARCHAR(36) NOT NULL,
    student_id VARCHAR(32) NOT NULL,
    wrong_question_id BIGINT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    source_question_id BIGINT NULL,
    stem TEXT NOT NULL,
    options TEXT NULL,
    correct_answer TEXT NOT NULL,
    analysis TEXT NULL,
    knowledge_id VARCHAR(64) NULL,
    knowledge_name VARCHAR(100) NULL,
    difficulty INT NOT NULL,
    expires_at DATETIME NOT NULL,
    submitted_at DATETIME NULL,
    user_answer TEXT NULL,
    result_json JSON NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_practice_owner (student_id, wrong_question_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务端可信重练快照和幂等结果';
-- 回滚：先停用新版重练入口并导出本表，再单独执行 DROP TABLE wrong_question_practice。
-- 回滚只撤销快照表；已提交产生的学习事实不应删除，不恢复旧版不可信判分。
