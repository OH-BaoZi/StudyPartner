@echo off
chcp 65001
echo ========================================
echo 启动Milvus向量数据库
echo ========================================

REM 创建数据目录
if not exist "volumes\etcd" mkdir volumes\etcd
if not exist "volumes\minio" mkdir volumes\minio
if not exist "volumes\milvus" mkdir volumes\milvus

REM 启动Docker容器
docker-compose up -d

echo.
echo ========================================
echo 等待Milvus启动中... (约30秒)
echo ========================================

REM 等待30秒让服务完全启动
timeout /t 30 /nobreak

REM 检查健康状态
echo 检查Milvus健康状态...
curl -f http://localhost:9091/healthz

if %ERRORLEVEL% EQU 0 (
    echo.
    echo ========================================
    echo ✓ Milvus启动成功！
    echo 端口: 19530 (Milvus)
    echo 端口: 9091 (健康检查)
    echo 端口: 9000 (MinIO)
    echo ========================================
) else (
    echo.
    echo × Milvus启动失败，请检查日志:
    echo docker-compose logs -f
)

pause