-- 2026-12-03 查询性能索引增量
-- 适用：MySQL 8+，目标库为 StudyHelper，且已存在当前源码使用的业务表。
-- 目的：覆盖聊天历史、知识图谱、资料与题库、计划任务、学习记录、诊断历史、掌握度、积分、幂等账本和错题重练的高频过滤与排序。
-- 执行前：确认 SELECT DATABASE() 为 StudyHelper，并备份目标库结构与数据。
-- 本脚本只新增二级索引，不修改业务数据。重复执行时已存在同名索引会跳过。
-- 回滚：确认索引由本脚本新增后，再按文件末尾的 DROP INDEX 语句逐项回滚。

USE StudyHelper;

DROP PROCEDURE IF EXISTS sp_add_query_index_20261203;
DELIMITER $$
CREATE PROCEDURE sp_add_query_index_20261203(
    IN p_table_name VARCHAR(64),
    IN p_index_name VARCHAR(64),
    IN p_index_definition VARCHAR(512)
)
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.tables
        WHERE table_schema = DATABASE()
          AND table_name = p_table_name
          AND table_type = 'BASE TABLE'
    ) AND NOT EXISTS (
        SELECT 1
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
          AND table_name = p_table_name
          AND index_name = p_index_name
    ) THEN
        SET @query_index_ddl = CONCAT(
            'ALTER TABLE `', p_table_name,
            '` ADD INDEX `', p_index_name, '` ', p_index_definition
        );
        PREPARE query_index_statement FROM @query_index_ddl;
        EXECUTE query_index_statement;
        DEALLOCATE PREPARE query_index_statement;
    END IF;
END$$
DELIMITER ;

-- 聊天历史按学生、会话读取，并按消息时间恢复上下文。
CALL sp_add_query_index_20261203(
    'chat_history',
    'idx_chat_student_session_time_id',
    '(student_id, session_id, created_at, id)'
);

-- 知识图谱按类型、父节点和难度查询时同时满足常用排序。
CALL sp_add_query_index_20261203(
    'knowledge_graph',
    'idx_knowledge_type_order',
    '(knowledge_type, recommended_order, difficulty)'
);
CALL sp_add_query_index_20261203(
    'knowledge_graph',
    'idx_knowledge_parent_order',
    '(parent_id, recommended_order)'
);
CALL sp_add_query_index_20261203(
    'knowledge_graph',
    'idx_knowledge_difficulty_order',
    '(difficulty, recommended_order)'
);

-- 资料推荐按发布状态、使用量和类型难度筛选排序。
CALL sp_add_query_index_20261203(
    'learning_material',
    'idx_material_published_usage',
    '(is_published, usage_count, view_count, id)'
);
CALL sp_add_query_index_20261203(
    'learning_material',
    'idx_material_published_type_diff_usage',
    '(is_published, material_type, difficulty, usage_count, id)'
);

-- 听力或阅读材料取题，以及按难度抽题时减少过滤和排序范围。
CALL sp_add_query_index_20261203(
    'question_bank',
    'idx_question_material_published_id',
    '(material_id, is_published, id)'
);
CALL sp_add_query_index_20261203(
    'question_bank',
    'idx_question_published_difficulty_id',
    '(is_published, difficulty, id)'
);

-- 首页今日任务和计划内任务按归属、日期、类型和优先级查询。
CALL sp_add_query_index_20261203(
    'plan_task',
    'idx_task_student_day_priority',
    '(student_id, week_number, day_number, priority DESC, id ASC)'
);
CALL sp_add_query_index_20261203(
    'plan_task',
    'idx_task_plan_owner_type_day',
    '(plan_id, student_id, task_type, week_number, day_number, priority DESC, id ASC)'
);

-- 学习记录覆盖最近记录、按任务回读和按任务类型统计前的过滤排序。
CALL sp_add_query_index_20261203(
    'learning_record',
    'idx_record_student_time_id',
    '(student_id, created_at, id)'
);
CALL sp_add_query_index_20261203(
    'learning_record',
    'idx_record_task_student_time',
    '(task_id, student_id, created_at, id)'
);
CALL sp_add_query_index_20261203(
    'learning_record',
    'idx_record_student_type_time',
    '(student_id, task_type, created_at, id)'
);

CALL sp_add_query_index_20261203(
    'student_diagnosis_history',
    'idx_diagnosis_history_student_time_id',
    '(student_id, diagnosed_at, id)'
);
CALL sp_add_query_index_20261203(
    'student_knowledge_mastery',
    'idx_mastery_student_updated',
    '(student_id, updated_at, id)'
);
CALL sp_add_query_index_20261203(
    'point_record',
    'idx_point_record_student_reason_time',
    '(student_id, reason_type, created_at)'
);

-- 幂等请求的历史扫描按学生、完成状态和时间读取，JSON 内容仍由数据库过滤。
CALL sp_add_query_index_20261203(
    'operation_request',
    'idx_operation_student_status_time_scope',
    '(student_id, status, created_at, scope)'
);

-- 错题去重、列表、知识点详情、到期重练和语法错题摘要分别覆盖高频组合条件。
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_student_stem_id',
    '(student_id, stem(191), id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_listening_dedup',
    '(student_id, practice_type, material_id, stem(191), id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_student_time',
    '(student_id, created_at, id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_student_status_time',
    '(student_id, status, created_at, id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_knowledge_status_time',
    '(student_id, knowledge_id, status, created_at, id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_student_status_due',
    '(student_id, status, due_at, id)'
);
CALL sp_add_query_index_20261203(
    'wrong_question',
    'idx_wrong_practice_status_time',
    '(student_id, practice_type, status, updated_at, id)'
);

ANALYZE TABLE
    chat_history,
    knowledge_graph,
    learning_material,
    question_bank,
    plan_task,
    learning_record,
    student_diagnosis_history,
    student_knowledge_mastery,
    point_record,
    operation_request,
    wrong_question;

DROP PROCEDURE IF EXISTS sp_add_query_index_20261203;

-- 回滚示例。执行前确认对应索引由本迁移新增。
-- ALTER TABLE chat_history DROP INDEX idx_chat_student_session_time_id;
-- ALTER TABLE knowledge_graph DROP INDEX idx_knowledge_type_order;
-- ALTER TABLE knowledge_graph DROP INDEX idx_knowledge_parent_order;
-- ALTER TABLE knowledge_graph DROP INDEX idx_knowledge_difficulty_order;
-- ALTER TABLE learning_material DROP INDEX idx_material_published_usage;
-- ALTER TABLE learning_material DROP INDEX idx_material_published_type_diff_usage;
-- ALTER TABLE question_bank DROP INDEX idx_question_material_published_id;
-- ALTER TABLE question_bank DROP INDEX idx_question_published_difficulty_id;
-- ALTER TABLE plan_task DROP INDEX idx_task_student_day_priority;
-- ALTER TABLE plan_task DROP INDEX idx_task_plan_owner_type_day;
-- ALTER TABLE learning_record DROP INDEX idx_record_student_time_id;
-- ALTER TABLE learning_record DROP INDEX idx_record_task_student_time;
-- ALTER TABLE learning_record DROP INDEX idx_record_student_type_time;
-- ALTER TABLE student_diagnosis_history DROP INDEX idx_diagnosis_history_student_time_id;
-- ALTER TABLE student_knowledge_mastery DROP INDEX idx_mastery_student_updated;
-- ALTER TABLE point_record DROP INDEX idx_point_record_student_reason_time;
-- ALTER TABLE operation_request DROP INDEX idx_operation_student_status_time_scope;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_student_stem_id;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_listening_dedup;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_student_time;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_student_status_time;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_knowledge_status_time;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_student_status_due;
-- ALTER TABLE wrong_question DROP INDEX idx_wrong_practice_status_time;
