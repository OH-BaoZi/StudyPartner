#!/bin/bash
# 本地启动后端（环境变量取自 IDEA 工程配置，勿提交真实值）
# 用法: bash start-backend-dev.sh   （Git Bash 下运行；日志输出到 /tmp/backend.log）
cd "$(dirname "$0")"
export MSYS2_ENV_CONV_EXCL="EMBEDDING_PATH;EMBEDDING_API_URL;EMBEDDING_MODEL"
WS=".idea/workspace.xml"
unxml() { sed "s/&quot;/\"/g; s/&amp;/\&/g"; }
V1=$(grep -o 'name="DB_PASSWORD" value="[^"]*"' $WS | head -1 | sed 's/.*value="//; s/"$//' | unxml)
V2=$(grep -o 'name="JWT_SECRET" value="[^"]*"' $WS | head -1 | sed 's/.*value="//; s/"$//' | unxml)
V3=$(grep -o 'name="DEEPSEEK_API_KEY" value="[^"]*"' $WS | head -1 | sed 's/.*value="//; s/"$//' | unxml)
V4=$(grep -o 'name="ZHIPU_API_KEY" value="[^"]*"' $WS | head -1 | sed 's/.*value="//; s/"$//' | unxml)
DB_PASSWORD="$V1" JWT_SECRET="$V2" DEEPSEEK_API_KEY="$V3" ZHIPU_API_KEY="$V4" \
  java -Dfile.encoding=UTF-8 -jar target/backend-0.0.1-SNAPSHOT.jar > /tmp/backend.log 2>&1 &
echo "backend pid $!"
