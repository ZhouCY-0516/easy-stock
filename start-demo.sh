#!/usr/bin/env bash
# 存易通 EasyStock · 答辩演示一键启动（Git Bash / Linux / macOS 版）
# 用法：在项目根目录执行  bash start-demo.sh
# 作用：起后端 8080 + 前端 5173（真后端模式，非 mock）
# 前置：MySQL 已启动、easy_stock 库已灌好 fixture 基线
#
# 依赖解析顺序：外部环境变量 > 自动探测 > 可覆盖的兜底默认值
#   JAVA_HOME=... MVN=... M2REPO=... bash start-demo.sh
# 三项任一找不到都打印可读提示并退出，不抛异常堆栈。
#
# 注：前端启动命令沿用本文件原有写法，逐字未改（T-ITER-01 约束 4 / A8）。
#     Windows 侧 _start_frontend.bat 的预览模式与本文件不同，属既有事实，
#     按 2026-12-09 复核口径不统一、不互相拉齐。

set -u
ROOT="$(cd "$(dirname "$0")" && pwd)"

# ---------- 1. 依赖解析：外部指定 > 自动探测 > 兜底默认 ----------
if [ -z "${JAVA_HOME:-}" ]; then
  java_bin="$(command -v java 2>/dev/null || true)"
  if [ -n "$java_bin" ]; then
    java_bin="$(readlink -f "$java_bin" 2>/dev/null || printf '%s' "$java_bin")"
    JAVA_HOME="$(cd "$(dirname "$java_bin")/.." 2>/dev/null && pwd || true)"
  fi
fi
JAVA_HOME="${JAVA_HOME:-D:/dev/jdk-17.0.20.1+1}"

if [ -z "${MVN:-}" ]; then
  MVN="$(command -v mvn 2>/dev/null || true)"
fi
MVN="${MVN:-D:/dev/apache-maven-3.9.16/bin/mvn}"

if [ -z "${M2REPO:-}" ]; then
  _home="${USERPROFILE:-${HOME}}"
  _home="${_home//\\//}"
  if [ -d "${_home}/.m2/repository" ]; then
    M2REPO="${_home}/.m2/repository"
  else
    M2REPO="D:/dev/maven-repo"
  fi
fi

echo
echo "  ============================================================"
echo "   存易通 EasyStock · 答辩演示环境"
echo "  ============================================================"
echo

# ---------- 2. 三项依赖统一检查：缺什么、怎么设、退出 ----------
missing=0
if [ ! -x "${JAVA_HOME}/bin/java" ] && [ ! -x "${JAVA_HOME}/bin/java.exe" ]; then
  echo "  [错误] 找不到 JDK：JAVA_HOME=${JAVA_HOME}"
  echo "         期望该目录下有 bin/java（或 bin/java.exe）。"
  echo "         设置方式：JAVA_HOME=/path/to/jdk-17 bash start-demo.sh"
  missing=1
fi
if [ ! -f "$MVN" ]; then
  echo "  [错误] 找不到 Maven：MVN=${MVN}"
  echo "         期望 MVN 指向可执行的 mvn 文件。"
  echo "         设置方式：MVN=/path/to/apache-maven/bin/mvn bash start-demo.sh"
  missing=1
fi
if [ ! -d "$M2REPO" ]; then
  echo "  [错误] 找不到 Maven 本地仓库：M2REPO=${M2REPO}"
  echo "         期望该目录已存在且已下载好依赖。"
  echo "         设置方式：M2REPO=/path/to/.m2/repository bash start-demo.sh"
  missing=1
fi
if [ "$missing" -ne 0 ]; then
  echo "  [退出] 依赖检查未通过，未启动任何服务。"
  exit 1
fi

echo "  JAVA_HOME = ${JAVA_HOME}"
echo "  MVN       = ${MVN}"
echo "  M2REPO    = ${M2REPO}"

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
