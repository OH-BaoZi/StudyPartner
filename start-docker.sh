#!/usr/bin/env sh
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"

command -v docker >/dev/null 2>&1 || { echo 'Install Docker with the Compose plugin first.' >&2; exit 1; }
docker info >/dev/null 2>&1 || { echo 'Start Docker Engine, then retry.' >&2; exit 1; }
docker compose version >/dev/null

if [ ! -e .env ]; then
    command -v openssl >/dev/null 2>&1 || { echo 'openssl is required to generate random secrets.' >&2; exit 1; }
    db_root_password=$(openssl rand -hex 32)
    db_password=$(openssl rand -hex 32)
    redis_password=$(openssl rand -hex 32)
    jwt_secret=$(openssl rand -hex 32)
    # noclobber 防止覆盖另一进程刚创建的配置。
    (
        umask 077
        set -C
        sed -e "s/__GENERATE_DB_ROOT_PASSWORD__/$db_root_password/g" \
            -e "s/__GENERATE_DB_PASSWORD__/$db_password/g" \
            -e "s/__GENERATE_REDIS_PASSWORD__/$redis_password/g" \
            -e "s/__GENERATE_JWT_SECRET__/$jwt_secret/g" .env.example > .env
    )
    echo 'Created .env with random database, Redis and JWT secrets. Add your model keys there for AI features.'
fi

if grep -q '__GENERATE_' .env; then
    echo 'Replace secret placeholders in .env with independent random passwords and a JWT_SECRET of at least 32 bytes.' >&2
    exit 1
fi
# 只在这个脚本进程内清除同名开发配置，让 Compose 使用仓库 .env。
for config_name in $(sed -nE 's/^[[:space:]]*(export[[:space:]]+)?((APP_|DB_|REDIS_|JWT_|CORS_|DEEPSEEK_|VISION_|EMBEDDING_|VECTOR_|MILVUS_)[A-Z0-9_]+)[[:space:]]*=.*/\2/p' .env); do
    unset "$config_name"
done
docker compose config --quiet
case "${1:-}" in
    --no-build) docker compose up -d --no-build --wait --wait-timeout 240 ;;
    '') docker compose up -d --build --wait --wait-timeout 240 ;;
    *) echo 'Usage: sh start-docker.sh [--no-build]' >&2; exit 1 ;;
esac
docker compose ps
echo 'StudyAgent is ready. Use the published port above (default: http://localhost:8088).'
