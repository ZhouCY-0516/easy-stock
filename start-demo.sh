#!/usr/bin/env bash
# 存易通 EasyStock · 答辩演示一键启动（Git Bash / Linux / macOS 版）
# 用法：在项目根目录执行  bash start-demo.sh
# 作用：起后端 8080 + 前端 5173（真后端模式，非 mock）
# 前置：MySQL 已启动、easy_stock 库已灌好 fixture 基线

set -u
ROOT="$(cd "$(dirname "$0")" && pwd)"

JAVA_HOME="${JAVA_HOME:-D:/dev/jdk-17.0.20.1+1}"
MVN="${MVN:-D:/dev/apache-maven-3.9.16/bin/mvn}"
M2REPO="${M2REPO:-D:/dev/maven-repo}"

echo
echo "  ============================================================"
echo "   存易通 EasyStock · 答辩演示环境"
echo "  ============================================================"
echo

if [ ! -f "$MVN" ]; then
  echo "  [错误] 找不到 Maven：$MVN"
  echo "         请修改脚本顶部的 MVN / JAVA_HOME / M2REPO。"
  exit 1
fi

# 端口占用提示
if command -v netstat >/dev/null 2>&1; then
  netstat -ano 2>/dev/null | grep -q ':8080 ' && echo "  [提示] 8080 可能已被占用。"
  netstat -ano 2>/dev/null | grep -q ':5173 ' && echo "  [提示] 5173 可能已被占用。"
fi

echo "  [1/3] 启动后端  (http://localhost:8080)"
echo "  [2/3] 启动前端  (http://localhost:5173，真后端模式)"
echo "  [3/3] 稍后打开浏览器"
echo
echo "  停止服务：Ctrl+C，或关闭对应终端。"
echo

LOGDIR="$ROOT/.logs"
mkdir -p "$LOGDIR"

(
  cd "$ROOT/easy-stock-server" || exit 1
  JAVA_HOME="$JAVA_HOME" "$MVN" -o -Dmaven.repo.local="$M2REPO" \
    spring-boot:run -Dspring-boot.run.arguments="--server.port=8080"
) >"$LOGDIR/backend.log" 2>&1 &
BACKEND_PID=$!

(
  cd "$ROOT/easy-stock-web" || exit 1
  VITE_USE_MOCK=false \
  NODE_OPTIONS= \
  CODEBUDDY_SAFE_DELETE_BULK_THRESHOLD=100000 \
  npm run dev -- --host 127.0.0.1 --port 5173 --strictPort
) >"$LOGDIR/frontend.log" 2>&1 &
FRONTEND_PID=$!

echo "  后端 PID=$BACKEND_PID  日志：$LOGDIR/backend.log"
echo "  前端 PID=$FRONTEND_PID  日志：$LOGDIR/frontend.log"
echo

# 等服务起来再开浏览器
sleep 15
if command -v start >/dev/null 2>&1; then
  start "" "http://localhost:5173"
elif command -v xdg-open >/dev/null 2>&1; then
  xdg-open "http://localhost:5173"
elif command -v open >/dev/null 2>&1; then
  open "http://localhost:5173"
else
  echo "  请手动打开 http://localhost:5173"
fi

echo "  已打开 http://localhost:5173，登录页点「一键填充演示账号」。"
echo "  接口文档：http://localhost:8080/doc.html"
echo

# 任一子进程退出则收掉另一个
trap 'kill $BACKEND_PID $FRONTEND_PID 2>/dev/null' EXIT
wait
