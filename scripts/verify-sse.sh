#!/usr/bin/env bash
# Day2 验证脚本：先看非流式 JSON，再用 curl -N 观察逐块到达。
# 用法：bash scripts/verify-sse.sh [base-url] [question]
set -euo pipefail

BASE="${1:-http://localhost:8080}"
QUESTION="${2:-差旅报销标准是什么？}"

echo "== 1) 非流式 POST /api/chat =="
curl -sS -X POST "$BASE/api/chat" \
  -H 'Content-Type: application/json' \
  --data "{\"question\":\"$QUESTION\"}"
echo

echo "== 2) 流式 GET /api/chat/stream（curl -N 关闭缓冲）=="
curl -N -sS --get "$BASE/api/chat/stream" --data-urlencode "question=$QUESTION"
echo
