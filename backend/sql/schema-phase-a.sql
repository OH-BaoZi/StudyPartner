-- ============================================================================
-- Phase A 数据底座：间隔复习调度表 + 错题本
-- 执行：mysql -uroot -p -D StudyHelper < schema-phase-a.sql
-- 幂等：CREATE TABLE IF NOT EXISTS，可重复执行
-- ============================================================================

USE StudyHelper;

-- ----------------------------------------------------------------------------
-- SM-2 间隔复习调度（词级）
-- quality 取值 0-5（认识=5 / 模糊=3 / 不认识=1），由 SrsScheduler 计算下次到期
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS student_word_review (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    student_id    VARCHAR(32)  NOT NULL,
    word_id       BIGINT       NOT NULL,
    ease_factor   DOUBLE       NOT NULL DEFAULT 2.5,
    interval_days INT          NOT NULL DEFAULT 0,
    reps          INT          NOT NULL DEFAULT 0,
    lapses        INT          NOT NULL DEFAULT 0,
    due_at        DATETIME     NOT NULL,
    last_quality  INT          NULL,
    last_reviewed_at DATETIME  NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_word (student_id, word_id),
    KEY idx_student_due (student_id, due_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'SM-2 单词间隔复习调度';

-- ----------------------------------------------------------------------------
-- 错题本
-- source_type: AGENT_EVAL(Agent批改) / TASK_SUBMIT(计划任务) / WORD_TRAIN(单词) / MANUAL(手动/拍照)
-- status:      UNRESOLVED / RESOLVED
-- knowledge_id 由 KnowledgeNodeMatcher 按知识图谱节点名匹配填入，可空
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS wrong_question (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    student_id      VARCHAR(32)  NOT NULL,
    source_type     VARCHAR(20)  NOT NULL DEFAULT 'AGENT_EVAL',
    source_question_id BIGINT    NULL,
    stem            TEXT         NOT NULL,
    options         TEXT         NULL,
    user_answer     TEXT         NULL,
    correct_answer  TEXT         NULL,
    analysis        TEXT         NULL,
    knowledge_id    VARCHAR(32)  NULL,
    knowledge_name  VARCHAR(100) NULL,
    difficulty      INT          NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'UNRESOLVED',
    wrong_count     INT          NOT NULL DEFAULT 1,
    last_practiced_at DATETIME   NULL,
    due_at          DATETIME     NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_wrong_student_stem_id (student_id, stem(191), id),
    KEY idx_wrong_student_time (student_id, created_at, id),
    KEY idx_wrong_student_status_time (student_id, status, created_at, id),
    KEY idx_wrong_knowledge_status_time (student_id, knowledge_id, status, created_at, id),
    KEY idx_wrong_student_status_due (student_id, status, due_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '错题本';
