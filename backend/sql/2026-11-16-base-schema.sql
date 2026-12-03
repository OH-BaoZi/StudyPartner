-- 伴学助手基础建库脚本（空库基线）
-- 适用：MySQL 8+；仅创建当前源码需要的表结构，不导入账号、题库、词库或学习数据。
-- 首次使用前请确认目标库；已有数据库请先备份，不要用本脚本覆盖或升级已有数据。
-- 后续增量迁移位于同目录，按环境配置文档核对后执行。
CREATE DATABASE IF NOT EXISTS StudyHelper DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE StudyHelper;
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS=0;
-- Docker 新实例的空库基线，按 2026-11-11 的实体、Mapper 和增量 SQL 核对。
-- 前置：MySQL 8+；由官方镜像在全新 mysql-data 卷上选中 StudyHelper 后执行。
-- 仅建立结构，不导入账号、词库、题库、资料或历史学习数据。
-- 不用于升级已有库；后续升级仍需审查并手动执行 backend/sql 中的增量 SQL。
-- 回滚：停止本次 Compose 应用并保留数据卷；需要撤销结构时先备份并人工处理，
-- 不自动 DROP/TRUNCATE/DELETE，也不访问宿主机上的 StudyHelper。

SET NAMES utf8mb4;

CREATE TABLE student (
    id VARCHAR(32) NOT NULL,
    username VARCHAR(64) NOT NULL,
    password VARCHAR(255) NOT NULL,
    nickname VARCHAR(100) NULL,
    avatar_url VARCHAR(1000) NULL,
    email VARCHAR(255) NULL,
    phone VARCHAR(32) NULL,
    status INT NOT NULL DEFAULT 1,
    role VARCHAR(16) NOT NULL DEFAULT 'STUDENT',
    last_login_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_username (username),
    UNIQUE KEY uk_student_email (email),
    UNIQUE KEY uk_student_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE student_profile (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    exam_type VARCHAR(32) NULL,
    target_score INT NULL,
    deadline DATE NULL,
    vocabulary_score INT NULL,
    grammar_score INT NULL,
    reading_score INT NULL,
    listening_score INT NULL,
    writing_score INT NULL,
    speaking_score INT NULL,
    vocabulary_count INT NULL,
    daily_minutes INT NULL,
    weekly_days INT NULL,
    weaknesses JSON NULL,
    strengths JSON NULL,
    learning_style VARCHAR(100) NULL,
    profile_json JSON NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    diagnosed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_profile_student_active (student_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE chat_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    role VARCHAR(16) NOT NULL,
    content LONGTEXT NOT NULL,
    intent VARCHAR(64) NULL,
    metadata JSON NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_chat_student_session_time_id (student_id, session_id, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE diagnosis_session (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    current_state VARCHAR(64) NULL,
    collected_data JSON NULL,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_diagnosis_session (session_id),
    KEY idx_diagnosis_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE student_diagnosis_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    source VARCHAR(32) NULL,
    exam_type VARCHAR(32) NULL,
    target_score INT NULL,
    vocabulary_score INT NULL,
    grammar_score INT NULL,
    reading_score INT NULL,
    listening_score INT NULL,
    writing_score INT NULL,
    speaking_score INT NULL,
    weaknesses JSON NULL,
    strengths JSON NULL,
    diagnosed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_diagnosis_history_student_time_id (student_id, diagnosed_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE learning_plan (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    plan_name VARCHAR(255) NULL,
    long_term_goal TEXT NULL,
    milestones JSON NULL,
    plan_json JSON NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    start_date DATE NULL,
    end_date DATE NULL,
    progress INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_plan_student_active (student_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE plan_task (
    id BIGINT NOT NULL AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    student_id VARCHAR(32) NOT NULL,
    task_type VARCHAR(32) NOT NULL,
    task_title VARCHAR(255) NULL,
    task_desc TEXT NULL,
    task_data JSON NULL,
    week_number INT NULL,
    day_number INT NULL,
    estimated_minutes INT NULL,
    priority INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    score INT NULL,
    completed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_plan_owner_type_day (plan_id, student_id, task_type, week_number, day_number, priority DESC, id ASC),
    KEY idx_task_student_day_priority (student_id, week_number, day_number, priority DESC, id ASC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE learning_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    task_id BIGINT NULL,
    task_type VARCHAR(32) NOT NULL,
    content LONGTEXT NULL,
    score INT NULL,
    duration INT NULL,
    correct_count INT NULL,
    total_count INT NULL,
    weak_points JSON NULL,
    error_details JSON NULL,
    ai_feedback TEXT NULL,
    sentiment_score DECIMAL(8,4) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_record_student_time_id (student_id, created_at, id),
    KEY idx_record_task_student_time (task_id, student_id, created_at, id),
    KEY idx_record_student_type_time (student_id, task_type, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE knowledge_graph (
    id BIGINT NOT NULL AUTO_INCREMENT,
    knowledge_id VARCHAR(64) NOT NULL,
    knowledge_name VARCHAR(255) NOT NULL,
    knowledge_type VARCHAR(32) NULL,
    parent_id VARCHAR(64) NULL,
    prerequisites JSON NULL,
    successors JSON NULL,
    related JSON NULL,
    description TEXT NULL,
    difficulty INT NULL,
    estimated_hours DECIMAL(10,2) NULL,
    recommended_order INT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_id (knowledge_id),
    KEY idx_knowledge_type_order (knowledge_type, recommended_order, difficulty),
    KEY idx_knowledge_parent_order (parent_id, recommended_order),
    KEY idx_knowledge_difficulty_order (difficulty, recommended_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE student_knowledge_mastery (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    knowledge_id VARCHAR(64) NOT NULL,
    mastery_level INT NOT NULL DEFAULT 0,
    attempt_count INT NOT NULL DEFAULT 0,
    correct_count INT NOT NULL DEFAULT 0,
    last_practiced_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mastery_student_knowledge (student_id, knowledge_id),
    KEY idx_mastery_student_updated (student_id, updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE learning_material (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(500) NOT NULL,
    material_type VARCHAR(32) NOT NULL,
    content LONGTEXT NULL,
    content_html LONGTEXT NULL,
    audio_url VARCHAR(1000) NULL,
    audio_duration INT NULL,
    difficulty INT NULL,
    category VARCHAR(32) NULL,
    topic VARCHAR(255) NULL,
    tags JSON NULL,
    source VARCHAR(255) NULL,
    source_url VARCHAR(1000) NULL,
    view_count INT NOT NULL DEFAULT 0,
    usage_count INT NOT NULL DEFAULT 0,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_material_published_usage (is_published, usage_count, view_count, id),
    KEY idx_material_published_type_diff_usage (is_published, material_type, difficulty, usage_count, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_bank (
    id BIGINT NOT NULL AUTO_INCREMENT,
    material_id BIGINT NULL,
    question_type VARCHAR(32) NOT NULL,
    difficulty INT NULL,
    stem TEXT NOT NULL,
    options JSON NULL,
    correct_answer TEXT NULL,
    analysis TEXT NULL,
    analysis_audio_url VARCHAR(1000) NULL,
    knowledge_point VARCHAR(255) NULL,
    knowledge_graph_id VARCHAR(64) NULL,
    tags JSON NULL,
    usage_count INT NOT NULL DEFAULT 0,
    correct_rate DECIMAL(8,4) NULL,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_question_material_published_id (material_id, is_published, id),
    KEY idx_question_published_difficulty_id (is_published, difficulty, id),
    KEY idx_question_knowledge (knowledge_graph_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE word (
    id BIGINT NOT NULL AUTO_INCREMENT,
    word VARCHAR(255) NOT NULL,
    phonetic VARCHAR(255) NULL,
    translation TEXT NULL,
    part_of_speech VARCHAR(64) NULL,
    examples JSON NULL,
    synonyms JSON NULL,
    antonyms JSON NULL,
    difficulty INT NULL,
    category VARCHAR(32) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_word_category (category),
    KEY idx_word_text (word)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE student_points (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    total_points INT NOT NULL DEFAULT 0,
    current_streak INT NOT NULL DEFAULT 0,
    max_streak INT NOT NULL DEFAULT 0,
    last_study_date DATE NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_points_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE point_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    points INT NOT NULL,
    reason VARCHAR(500) NULL,
    reason_type VARCHAR(32) NULL,
    task_type VARCHAR(32) NULL,
    task_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_point_record_student_time (student_id, created_at),
    KEY idx_point_record_student_reason_time (student_id, reason_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE study_group (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    description TEXT NULL,
    creator_id VARCHAR(32) NOT NULL,
    invite_code VARCHAR(64) NOT NULL,
    max_members INT NOT NULL DEFAULT 20,
    current_members INT NOT NULL DEFAULT 0,
    total_points BIGINT NOT NULL DEFAULT 0,
    group_streak INT NOT NULL DEFAULT 0,
    all_studied_today BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_invite (invite_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE study_group_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    student_id VARCHAR(32) NOT NULL,
    contribution_points INT NOT NULL DEFAULT 0,
    studied_today BOOLEAN NOT NULL DEFAULT FALSE,
    last_study_date DATE NULL,
    joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_group_student (group_id, student_id),
    KEY idx_group_member_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 与 backend/sql/schema-phase-a.sql 对应。
CREATE TABLE student_word_review (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    word_id BIGINT NOT NULL,
    ease_factor DOUBLE NOT NULL DEFAULT 2.5,
    interval_days INT NOT NULL DEFAULT 0,
    reps INT NOT NULL DEFAULT 0,
    lapses INT NOT NULL DEFAULT 0,
    due_at DATETIME NOT NULL,
    last_quality INT NULL,
    last_reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_word (student_id, word_id),
    KEY idx_student_due (student_id, due_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wrong_question (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(32) NOT NULL,
    source_type VARCHAR(20) NOT NULL DEFAULT 'AGENT_EVAL',
    source_question_id BIGINT NULL,
    stem TEXT NOT NULL,
    options TEXT NULL,
    user_answer TEXT NULL,
    correct_answer TEXT NULL,
    analysis TEXT NULL,
    knowledge_id VARCHAR(64) NULL,
    knowledge_name VARCHAR(100) NULL,
    difficulty INT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'UNRESOLVED',
    wrong_count INT NOT NULL DEFAULT 1,
    last_practiced_at DATETIME NULL,
    due_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_wrong_student_stem_id (student_id, stem(191), id),
    KEY idx_wrong_listening_dedup (student_id, practice_type, material_id, stem(191), id),
    KEY idx_wrong_student_time (student_id, created_at, id),
    KEY idx_wrong_student_status_time (student_id, status, created_at, id),
    KEY idx_wrong_knowledge_status_time (student_id, knowledge_id, status, created_at, id),
    KEY idx_wrong_student_status_due (student_id, status, due_at, id),
    KEY idx_wrong_practice_status_time (student_id, practice_type, status, updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 包含 2026-10-11、2026-11-09、2026-11-10 增量中需要的结构。
CREATE TABLE learning_memory (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wrong_question_practice (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE operation_request (
    student_id VARCHAR(64) NOT NULL,
    scope VARCHAR(80) NOT NULL,
    request_id VARCHAR(128) NOT NULL,
    fingerprint CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    result_json LONGTEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (student_id, scope, request_id),
    KEY idx_operation_student_status_time_scope (student_id, status, created_at, scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET FOREIGN_KEY_CHECKS=1;
