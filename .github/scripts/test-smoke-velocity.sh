#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
runtime="$(mktemp -d)"
producer_pid=''
trap '[[ -z "$producer_pid" ]] || kill "$producer_pid" 2>/dev/null || true; rm -rf "$runtime"' EXIT

runtime_log="$runtime/runtime.log"
commands="$runtime/commands.log"
diagnostics="$runtime/diagnostics.log"
: > "$runtime_log"

VELOCITY_SMOKE_READY_TIMEOUT_SECONDS=3 \
VELOCITY_SMOKE_RELOAD_TIMEOUT_SECONDS=3 \
VELOCITY_SMOKE_POLL_SECONDS=0.01 \
  bash "$script_dir/smoke-velocity.sh" --commands "$runtime_log" \
  > "$commands" 2> "$diagnostics" &
producer_pid=$!

sleep 0.1
printf '%s\n' \
  '[00:00:00 INFO]: Booting up Velocity...' \
  '[00:00:06 INFO]: Loading plugins; startup has exceeded the former five-second delay.' \
  >> "$runtime_log"
sleep 0.1
if [[ -s "$commands" ]]; then
  echo 'Velocity smoke emitted a command before the readiness marker.' >&2
  exit 1
fi

printf '%s\n' '[00:00:07 INFO]: Done (7.00s)!' >> "$runtime_log"
expected=(eew mceew 'eew info tsunami' 'eew info special VYSE50' 'eew reload')
deadline=$((SECONDS + 2))
while (( SECONDS < deadline )) && (( $(wc -l < "$commands") < ${#expected[@]} )); do
  sleep 0.01
done
if ! diff -u <(printf '%s\n' "${expected[@]}") "$commands"; then
  echo 'Unexpected commands before reload completion.' >&2
  exit 1
fi

printf '%s\n' '[00:00:08 INFO]: Reload is still in progress.' >> "$runtime_log"
sleep 0.1
if (( $(wc -l < "$commands") != ${#expected[@]} )); then
  echo 'Velocity smoke emitted shutdown before reload completion.' >&2
  exit 1
fi

printf '%s\n' '[00:00:09 INFO]: [MCEEW] Configuration reloaded successfully.' >> "$runtime_log"
wait "$producer_pid"
producer_pid=''

diff -u <(printf '%s\n' "${expected[@]}" shutdown) "$commands"

echo 'Velocity smoke readiness regression passed.'
