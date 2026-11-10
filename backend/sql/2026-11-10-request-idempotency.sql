-- P1：依赖现有 student/chat_history 表；新增独立请求账本，不修改学习数据。
-- 在目标库执行一次（IF NOT EXISTS 可重跑）。旧客户端无 requestId 时由服务端分配。
-- RUNNING 的写操作在崩溃后保留未知状态，人工核对结果后才决定后续动作，不自动重写。
-- 回滚：先回退依赖此表的应用，再 DROP TABLE operation_request；会丢失去重记录。
CREATE TABLE IF NOT EXISTS operation_request (
  student_id VARCHAR(64) NOT NULL,
  scope VARCHAR(80) NOT NULL,
  request_id VARCHAR(128) NOT NULL,
  fingerprint CHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL,
  result_json LONGTEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (student_id,scope,request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
