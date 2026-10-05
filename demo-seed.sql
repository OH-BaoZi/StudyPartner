-- ============================================================================
-- 演示种子数据脚本 demo-seed.sql
--
-- 用途：一键重置演示账号「demo1234」的全部学习痕迹，并预置
--      「考前 30 天 · CET-4 语法薄弱生」演示画像（对应《演示分镜脚本.md》人设）。
--
-- 使用前提：
--   1. 演示账号 demo1234 / Test123456 必须已存在。
--      密码是 BCrypt 存储，无法用 SQL 直接造号——请先在前端注册页创建一次。
--   2. 执行方式（任选其一）：
--        mysql -uroot -p < demo-seed.sql
--        或在 mysql 客户端里 SOURCE demo-seed.sql;
--
-- 特性：
--   - 幂等：可反复执行，每次先清空该账号的学习数据再重新预置；
--   - 安全：只操作 demo1234 一个账号的数据，不影响其他数据；
--   - 掌握度按知识图谱节点名匹配插入，图谱节点缺失时自动跳过。
-- ============================================================================

USE StudyHelper;

-- 演示账号（必须已通过前端注册创建）
SET @sid = (SELECT id FROM student WHERE username = 'demo1234');
SELECT IF(@sid IS NULL,
          '!! 未找到 demo1234，请先在前端注册 demo1234 / Test123456，再重跑本脚本 !!',
          'OK：演示账号存在，开始重置') AS guard;

-- ============================================================================
-- 第一步：清空该账号的全部学习痕迹（@sid 为 NULL 时以下语句自然不命中任何行）
-- ============================================================================
DELETE FROM chat_history            WHERE student_id = @sid;
DELETE FROM learning_record         WHERE student_id = @sid;
DELETE FROM plan_task               WHERE student_id = @sid;
DELETE FROM learning_plan           WHERE student_id = @sid;
DELETE FROM point_record            WHERE student_id = @sid;
DELETE FROM student_points          WHERE student_id = @sid;
DELETE FROM diagnosis_session       WHERE student_id = @sid;
DELETE FROM student_diagnosis_history WHERE student_id = @sid;
DELETE FROM student_knowledge_mastery WHERE student_id = @sid;
DELETE FROM student_profile         WHERE student_id = @sid;
DELETE FROM wrong_question          WHERE student_id = @sid;
DELETE FROM student_word_review     WHERE student_id = @sid;

-- ============================================================================
-- 第二步：预置画像（当前值 = 第二次快照，与下面的诊断历史保持一致）
-- 人设：CET-4，目标 550，距截止 30 天；语法/口语/听力偏弱，语法最弱
-- ============================================================================
INSERT INTO student_profile (
    student_id, exam_type, target_score, deadline,
    vocabulary_score, grammar_score, reading_score, listening_score, writing_score, speaking_score,
    vocabulary_count, daily_minutes, weekly_days,
    weaknesses, strengths, learning_style, profile_json, is_active, diagnosed_at
)
SELECT
    @sid, 'CET4', 550, CURDATE() + INTERVAL 30 DAY,
    52, 42, 55, 44, 50, 40,
    60, 45, 5,
    '["虚拟语气","定语从句","听力长对话"]',
    '["阅读细节题","基础词汇量"]',
    '视觉型',
    '{"goal":"CET4 550+","focus":"语法专项突破"}',
    1, NOW()
FROM DUAL WHERE @sid IS NOT NULL;

-- ============================================================================
-- 第三步：预置两份诊断历史快照，让「能力成长对比」直接有一条可见曲线
--   快照1：25 天前初诊（试卷诊断）——学习前基线
--   快照2：8 天前 AI 反思重估——当前画像（= student_profile）
--   演示中幕 6 的实时重估会追加第 3 个点
-- ============================================================================
INSERT INTO student_diagnosis_history (
    student_id, source, exam_type, target_score,
    vocabulary_score, grammar_score, reading_score, listening_score, writing_score, speaking_score,
    weaknesses, strengths, diagnosed_at
)
SELECT @sid, 'EXAM', 'CET4', 550, 45, 38, 50, 40, 45, 38,
       '["虚拟语气","定语从句","听力长对话"]', '["基础词汇量"]',
       NOW() - INTERVAL 25 DAY
FROM DUAL WHERE @sid IS NOT NULL;

INSERT INTO student_diagnosis_history (
    student_id, source, exam_type, target_score,
    vocabulary_score, grammar_score, reading_score, listening_score, writing_score, speaking_score,
    weaknesses, strengths, diagnosed_at
)
SELECT @sid, 'REFLECTION', 'CET4', 550, 52, 42, 55, 44, 50, 40,
       '["虚拟语气","定语从句","听力长对话"]', '["阅读细节题","基础词汇量"]',
       NOW() - INTERVAL 8 DAY
FROM DUAL WHERE @sid IS NOT NULL;

-- ============================================================================
-- 第四步：预置知识点掌握度（按图谱节点名匹配，节点不存在自动跳过）
--   虚拟语气 0%：演示「最薄弱点」，供出题/批改/回写闭环使用
-- ============================================================================
INSERT INTO student_knowledge_mastery
    (student_id, knowledge_id, mastery_level, attempt_count, correct_count, last_practiced_at)
SELECT @sid, kg.knowledge_id, m.mastery, m.attempt, m.correct, NOW() - INTERVAL 3 DAY
FROM (
    SELECT '虚拟语气' AS name,  0 AS mastery, 2 AS attempt, 0 AS correct
    UNION ALL SELECT '定语从句',    40, 5, 2
    UNION ALL SELECT '现在完成时',  45, 4, 2
    UNION ALL SELECT '四级核心词汇', 55, 6, 3
    UNION ALL SELECT '听力技巧',    35, 4, 1
    UNION ALL SELECT '写作技巧',    50, 2, 1
) m
JOIN knowledge_graph kg ON kg.knowledge_name = m.name
WHERE @sid IS NOT NULL;

-- ============================================================================
-- 完成：输出核对信息
-- ============================================================================
SELECT '重置完成，核对画像：' AS message;
SELECT exam_type, target_score, deadline,
       vocabulary_score, grammar_score, reading_score, listening_score, writing_score, speaking_score
FROM student_profile WHERE student_id = @sid;

SELECT '诊断快照（应 2 条，升序）：' AS message;
SELECT source, vocabulary_score, grammar_score, listening_score, diagnosed_at
FROM student_diagnosis_history WHERE student_id = @sid ORDER BY diagnosed_at;

SELECT '知识点掌握度（虚拟语气应为 0）：' AS message;
SELECT kg.knowledge_name, m.mastery_level
FROM student_knowledge_mastery m JOIN knowledge_graph kg ON kg.knowledge_id = m.knowledge_id
WHERE m.student_id = @sid ORDER BY m.mastery_level;
