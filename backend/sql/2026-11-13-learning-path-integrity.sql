-- 用途：补充当前训练需要的规范知识点，修正已核对的题库117选项与解析。
-- 前置：MySQL8，已有 knowledge_graph/question_bank；不会回填或改写历史学习分数。
-- 可重复执行。请先确认 SELECT DATABASE() 是目标开发库。
SET NAMES utf8mb4;
START TRANSACTION;
INSERT INTO knowledge_graph(knowledge_id,knowledge_name,knowledge_type,description,difficulty,created_at,updated_at)
SELECT 'KG_GRAMMAR_ARTICLES','冠词','GRAMMAR','不定冠词、定冠词和零冠词的用法',2,NOW(),NOW()
WHERE NOT EXISTS(SELECT 1 FROM knowledge_graph WHERE knowledge_id='KG_GRAMMAR_ARTICLES');
INSERT INTO knowledge_graph(knowledge_id,knowledge_name,knowledge_type,description,difficulty,created_at,updated_at)
SELECT 'KG_GRAMMAR_NONFINITE','非谓语动词','GRAMMAR','不定式、动名词和分词的用法',3,NOW(),NOW()
WHERE NOT EXISTS(SELECT 1 FROM knowledge_graph WHERE knowledge_id='KG_GRAMMAR_NONFINITE');
INSERT INTO knowledge_graph(knowledge_id,knowledge_name,knowledge_type,description,difficulty,created_at,updated_at)
SELECT 'KG_VOCAB_PLURAL','名词复数','VOCABULARY','名词规则和不规则复数',2,NOW(),NOW()
WHERE NOT EXISTS(SELECT 1 FROM knowledge_graph WHERE knowledge_id='KG_VOCAB_PLURAL');
INSERT INTO knowledge_graph(knowledge_id,knowledge_name,knowledge_type,description,difficulty,created_at,updated_at)
SELECT 'KG_VOCAB_WORD_FORM','词形变化','VOCABULARY','语境中的词形与构词',3,NOW(),NOW()
WHERE NOT EXISTS(SELECT 1 FROM knowledge_graph WHERE knowledge_id='KG_VOCAB_WORD_FORM');
INSERT INTO knowledge_graph(knowledge_id,knowledge_name,knowledge_type,description,difficulty,created_at,updated_at)
SELECT 'KG_READING_WORD_BANK','选词填空','SKILL','根据全文语法和语义从公共词库选词填空',3,NOW(),NOW()
WHERE NOT EXISTS(SELECT 1 FROM knowledge_graph WHERE knowledge_id='KG_READING_WORD_BANK');
UPDATE question_bank
SET options=JSON_SET(options,'$[1]','B. hasn''t he'),
    analysis='反意疑问句：前句为肯定的现在完成时，附加问句用否定形式 hasn''t he。未缩写形式应为 has he not，不能使用 has not he。'
WHERE id=117 AND stem='He has been to Beijing twice, _____?' AND correct_answer='B'
  AND JSON_UNQUOTE(JSON_EXTRACT(options,'$[1]'))='B. has not he';
COMMIT;
-- 回滚：117仅在仍为上述修订值且确需回滚时，恢复原有选项/解析（原值见修复报告）。
-- 新知识点已被学习记录使用后应保留；未被使用时，可按上述五个knowledge_id窄条件删除。
