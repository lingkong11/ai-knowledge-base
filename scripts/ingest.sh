#!/usr/bin/env bash
# Day4 离线入库：先把文档元数据与切片写入 pgvector，再可检索。
# 用法：bash scripts/ingest.sh <文件> <docId> <kbId> <tenantId> [chunkSize] [overlap]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAR="$ROOT/server/target/knowledge-base-1.0.0.jar"

if [ "$#" -lt 4 ]; then
  echo "用法: bash scripts/ingest.sh <文件> <docId> <kbId> <tenantId> [chunkSize] [overlap]" >&2
  exit 2
fi

if [ ! -f "$JAR" ]; then
  echo "未找到 $JAR，请先构建：mvn -f server/pom.xml -q -DskipTests package" >&2
  exit 3
fi

CP="$JAR"
for dep in "$ROOT"/server/target/dependency/*.jar; do
  [ -f "$dep" ] && CP="$CP:$dep"
done

if [ -f "$ROOT/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$ROOT/.env"
  set +a
fi

java -cp "$CP" com.ai.kb.knowledge.infrastructure.IngestCli "$@"
