#!/usr/bin/env bash
#
# verify.sh —— 项目健康检查（本项目唯一可信的「坏没坏」判定）
#
# 设计原则：机器判定 done，LLM 判定 good。
# 任何 agent 说「我改好了」都不算数，这个脚本退出码为 0 才算数。
#
# 用法:
#   ./scripts/verify.sh              # 后端测试 + 前端类型检查 + 前端构建
#   ./scripts/verify.sh --backend    # 只跑后端（小改通道常用，约 5 秒）
#   ./scripts/verify.sh --frontend   # 只跑前端（约 5 秒）
#   ./scripts/verify.sh --fast       # 只跑「快检查」：后端测试 + 前端类型检查（不做构建）
#
# 退出码: 0 = 全绿 ; 1 = 有失败项 ; 2 = 环境问题（找不到 JDK 17+ 等）
#
# 日志: target/verify/*.log（失败时只打印末尾若干行，完整内容看文件）

set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT/target/verify"
mkdir -p "$LOG_DIR"

if [[ -t 1 && -z "${NO_COLOR:-}" ]]; then
  RED=$'\033[31m'; GREEN=$'\033[32m'; YELLOW=$'\033[33m'; BOLD=$'\033[1m'; DIM=$'\033[2m'; NC=$'\033[0m'
else
  RED=''; GREEN=''; YELLOW=''; BOLD=''; DIM=''; NC=''
fi

MODE="all"
for arg in "$@"; do
  case "$arg" in
    --backend)  MODE="backend" ;;
    --frontend) MODE="frontend" ;;
    --fast)     MODE="fast" ;;
    -h|--help)  sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "${RED}未知参数: $arg${NC}"; exit 2 ;;
  esac
done

# ─────────────────────────────────────────────────────────────
# JDK 探测：本机默认 java 是 11，直接用 ./mvnw 会报
# "JAVA_HOME is not defined correctly"，所以这里自己找 17+。
# ─────────────────────────────────────────────────────────────
detect_jdk() {
  local candidates=() c v
  [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]] && candidates+=("$JAVA_HOME")
  candidates+=(
    "/opt/homebrew/opt/openjdk"                        # brew openjdk (23)
    "/opt/homebrew/opt/openjdk@21"
    "/opt/homebrew/opt/openjdk@17"
    "/usr/local/opt/openjdk"
    "/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home"   # IDEA 自带 JBR (21)
  )
  for c in "${candidates[@]}"; do
    [[ -x "$c/bin/java" ]] || continue
    v=$("$c/bin/java" -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+).*/\1/')
    if [[ "${v:-0}" -ge 17 ]] 2>/dev/null; then echo "$c"; return 0; fi
  done
  if [[ -x /usr/libexec/java_home ]]; then
    for c in 23 21 17; do
      if v=$(/usr/libexec/java_home -v "$c" 2>/dev/null) && [[ -n "$v" ]]; then echo "$v"; return 0; fi
    done
  fi
  return 1
}

FAILED=()
FAIL_LOGS=()
TOTAL=0

run_check() {
  local label="$1" log="$2"; shift 2
  local rc t0 t1
  TOTAL=$((TOTAL + 1))
  printf '  %s%*s' "$label" "$((22 - ${#label}))" ''
  t0=$(date +%s)
  "$@" >"$log" 2>&1
  rc=$?
  t1=$(date +%s)
  if [[ $rc -eq 0 ]]; then
    printf '%sPASS%s %s(%ss)%s\n' "$GREEN" "$NC" "$DIM" "$((t1 - t0))" "$NC"
  else
    printf '%sFAIL%s %s(exit=%s, %ss)%s\n' "$RED" "$NC" "$DIM" "$rc" "$((t1 - t0))" "$NC"
    FAILED+=("$label")
    FAIL_LOGS+=("$log")
  fi
}

backend_test()  { ( cd "$ROOT" &&          "$ROOT/mvnw" -B test ); }
frontend_tc()   {
  rm -f "$ROOT/frontend/node_modules/.tmp/tsconfig.app.tsbuildinfo"
  ( cd "$ROOT/frontend" && npm run --silent type-check )
}
frontend_bld()  { ( cd "$ROOT/frontend" && npm run --silent build-only ); }

# ─────────────────────────────────────────────────────────────
echo
echo "${BOLD}== verify: AiLegalAdvisor ==${NC}"

JDK_HOME=""
if [[ "$MODE" != "frontend" ]]; then
  if JDK_HOME=$(detect_jdk); then
    export JAVA_HOME="$JDK_HOME"
    export PATH="$JAVA_HOME/bin:$PATH"
    echo "  ${DIM}JDK   ${NC} $("$JAVA_HOME/bin/java" -version 2>&1 | head -1)"
  else
    echo "  ${RED}找不到 JDK 17+${NC}"
    echo "  安装: brew install openjdk   或让 IDEA 的 JBR 可用"
    echo "  也可直接 export JAVA_HOME=/path/to/jdk-17+ 后重试"
    exit 2
  fi
fi

if [[ "$MODE" != "frontend" && ! -d "$ROOT/frontend/node_modules" ]]; then
  [[ "$MODE" == "all" || "$MODE" == "fast" ]] && echo "  ${YELLOW}提示${NC} frontend/node_modules 不存在，前端检查会失败；先执行 (cd frontend && npm ci)"
fi

echo

if [[ "$MODE" == "all" || "$MODE" == "fast" || "$MODE" == "backend" ]]; then
  run_check "后端单元测试" "$LOG_DIR/backend-test.log" backend_test
fi
if [[ "$MODE" == "all" || "$MODE" == "fast" || "$MODE" == "frontend" ]]; then
  run_check "前端类型检查" "$LOG_DIR/frontend-typecheck.log" frontend_tc
fi
if [[ "$MODE" == "all" || "$MODE" == "frontend" ]]; then
  run_check "前端构建" "$LOG_DIR/frontend-build.log" frontend_bld
fi

echo
if [[ ${#FAILED[@]} -eq 0 ]]; then
  echo "${GREEN}${BOLD}结论：全部通过（$TOTAL 项）${NC}"
  exit 0
fi

echo "${RED}${BOLD}结论：失败 ${#FAILED[@]}/$TOTAL 项${NC}"
for i in "${!FAILED[@]}"; do
  echo
  echo "${BOLD}── ${FAILED[$i]} ──${NC} ${DIM}${FAIL_LOGS[$i]}${NC}"
  grep -E "error|ERROR|FAIL|Tests run|✗|✘" "${FAIL_LOGS[$i]}" 2>/dev/null | tail -15 \
    || tail -15 "${FAIL_LOGS[$i]}"
done
echo
echo "${DIM}完整日志: $LOG_DIR${NC}"
exit 1
