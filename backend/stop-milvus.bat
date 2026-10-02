@echo off
chcp 65001
echo ========================================
echo 停止Milvus向量数据库
echo ========================================

docker-compose down

echo.
echo ✓ Milvus已停止
pause