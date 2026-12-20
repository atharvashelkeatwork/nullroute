#!/usr/bin/env bash
set -euo pipefail

MAX_BEATS="${MAX_BEATS:-30}"
MODEL="${OPENCODE_MODEL:-}"
LOG_DIR=".loop-logs"
mkdir -p "$LOG_DIR"
chmod +x scripts/verify.sh

# Auto-detect OpenCode CLI flags (v2 vs v1)
RUN_FLAGS=()
HELP_OUT="$(opencode run --help 2>&1 || true)"
if echo "$HELP_OUT" | grep -q -- "--auto"; then
  RUN_FLAGS+=(--auto)
elif echo "$HELP_OUT" | grep -q -- "--dangerously-skip-permissions"; then
  RUN_FLAGS+=(--dangerously-skip-permissions)
fi
if echo "$HELP_OUT" | grep -q -- "--archived"; then
  RUN_FLAGS+=(--archived)
fi

BEAT_PROMPT='You are running as an autonomous Loop Engineering worker.
1. Read AGENTS.md, SPEC.md, STATE.md (and GUIDANCE.md if it exists).
2. Complete ONLY the CURRENT_MILESTONE (or fix failures from the previous beat).
3. Run ./scripts/verify.sh and iterate until it passes.
4. Update STATE.md with completed work, modified files, verify.sh output summary, and next milestone.
5. Only set "STATUS: COMPLETE" in STATE.md after ALL milestones M1-M6 are finished and "./scripts/verify.sh --final" passes.'

FAIL_STREAK=0
LAST_MILESTONE=""

for ((i=1; i<=MAX_BEATS; i++)); do
  echo "=========================================="
  echo " Beat $i / $MAX_BEATS — $(date '+%H:%M:%S')"
  echo "=========================================="

  CMD=(opencode run "${RUN_FLAGS[@]}" --file AGENTS.md --file SPEC.md --file STATE.md)
  [ -f "GUIDANCE.md" ] && CMD+=(--file GUIDANCE.md)
  [ -n "$MODEL" ] && CMD+=(--model "$MODEL")
  CMD+=("$BEAT_PROMPT")

  "${CMD[@]}" | tee "$LOG_DIR/beat_$(printf '%02d' "$i").log"

  CUR_MILESTONE=$(grep "^CURRENT_MILESTONE:" STATE.md | awk '{print $2}' || echo "UNKNOWN")

  if grep -q "^STATUS: COMPLETE" STATE.md; then
    echo "Agent signaled COMPLETE. Running host-side final verification..."
    if ./scripts/verify.sh --final; then
      git add -A && git commit -m "chore(loop): beat $i — final verified build (M1-M6)" || true
      echo "SUCCESS: AdShield APK built and verified in $i beats!"
      echo "APK: app/build/outputs/apk/debug/app-debug.apk"
      exit 0
    else
      echo "Final verification FAILED. Reverting STATUS to IN_PROGRESS for next beat."
      sed -i.bak 's/^STATUS: COMPLETE/STATUS: IN_PROGRESS/' STATE.md && rm -f STATE.md.bak
    fi
  fi

  if ./scripts/verify.sh >/dev/null 2>&1; then
    FAIL_STREAK=0
    git add -A && git commit -m "chore(loop): beat $i checkpoint ($CUR_MILESTONE)" || true
  else
    if [ "$CUR_MILESTONE" = "$LAST_MILESTONE" ]; then
      FAIL_STREAK=$((FAIL_STREAK + 1))
    else
      FAIL_STREAK=1
    fi
    LAST_MILESTONE="$CUR_MILESTONE"

    if [ "$FAIL_STREAK" -ge 3 ]; then
      {
        echo "# HELP_REQUEST — Stuck on $CUR_MILESTONE (Beat $i)"
        echo -e "\n## STATE.md\n"; cat STATE.md
        echo -e "\n## Last verify.sh Output\n"; ./scripts/verify.sh 2>&1 || true
        echo -e "\n## Git Diff Stat\n"; git diff --stat
      } > HELP_REQUEST.md
      notify-send "OpenCode Loop Paused" "Stuck 3 beats on $CUR_MILESTONE. Check HELP_REQUEST.md." 2>/dev/null || true
      echo "PAUSED: Stuck 3 beats on $CUR_MILESTONE. Inspect HELP_REQUEST.md, put fixes in GUIDANCE.md, and re-run."
      exit 2
    fi
  fi
done

echo "Reached MAX_BEATS ($MAX_BEATS) without passing final verification. Inspect STATE.md and $LOG_DIR/."
exit 1
