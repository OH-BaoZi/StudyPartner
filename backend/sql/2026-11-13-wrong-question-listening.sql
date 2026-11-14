-- 用途：让听力错题保留原材料，缺少原文时仍可重播原录音。
-- 前置：MySQL 8+，已存在 wrong_question、question_bank、learning_material。
-- 部署前先 SELECT DATABASE() 核对目标库并备份结构；先执行本增量，再启动新版后端。
-- 两列均可空，兼容已有错题；不猜测无法追溯的历史 AI 听力音频。
ALTER TABLE wrong_question
    ADD COLUMN practice_type VARCHAR(32) NULL COMMENT '原练习类型，如 LISTENING',
    ADD COLUMN material_id BIGINT NULL COMMENT '原学习材料 ID，用于听力回顾';

-- 只回填题干相符、来源明确且已发布的题库听力；单词训练 ID 不参与题库关联。
UPDATE wrong_question w
JOIN question_bank q ON w.source_question_id = q.id AND w.stem = q.stem AND q.is_published = 1
JOIN learning_material m ON q.material_id = m.id AND m.material_type = 'LISTENING' AND m.is_published = 1
SET w.practice_type = 'LISTENING', w.material_id = m.id
WHERE w.source_type IN ('TASK_SUBMIT', 'AGENT_EVAL') AND w.material_id IS NULL;

-- 回滚：先回退本次前后端代码，再备份两列的关联数据，按需单独执行：
-- ALTER TABLE wrong_question DROP COLUMN practice_type, DROP COLUMN material_id;
-- 回滚仅移除音频关联，不删除错题、作答或学习记录。
