#!/usr/bin/env bash
set -euo pipefail

if (( $# < 3 || $# > 4 )) || [[ $# == 4 && $4 != --invalid-metrics-config ]]; then
  echo "Usage: $0 <MCEEW-BungeeCord.jar> <proxy.jar> <runtime-label> [--invalid-metrics-config]"
  exit 2
fi

plugin_jar="$(realpath "$1")"
proxy_jar="$(realpath "$2")"
runtime_label="$3"
runtime="$(mktemp -d)"
trap 'rm -rf "$runtime"' EXIT

expected_version="$(unzip -p "$plugin_jar" bungee.yml | awk -F': ' '$1 == "version" { print $2 }')"
if [[ -z "$expected_version" ]]; then
  echo "Bungee metadata contains no version."
  exit 1
fi

mkdir -p "$runtime/plugins/MCEEW"
cp "$plugin_jar" "$runtime/plugins/"
cp "$proxy_jar" "$runtime/proxy.jar"
unzip -p "$plugin_jar" config.yml | awk '
  /^language: auto$/ { sub(/auto/, "en") }
  /^[^ #]/ { in_global = ($0 == "global:") }
  in_global && /^  enabled: true$/ { sub(/true/, "false"); disabled++ }
  { print }
  END { if (disabled != 1) exit 1 }
' > "$runtime/expected-config.yml"
cp "$runtime/expected-config.yml" "$runtime/plugins/MCEEW/config.yml"
mkdir -p "$runtime/plugins/bStats"
cat > "$runtime/plugins/bStats/config.yml" <<'EOF'
enabled: false
serverUuid: "00000000-0000-0000-0000-000000000000"
logFailedRequests: false
logSentData: false
logResponseStatusText: false
EOF

# Exercise a real metrics startup failure once, then verify that commands and reload still work.
if [[ ${4:-} == --invalid-metrics-config ]]; then
  echo 'invalid: [' >> "$runtime/plugins/bStats/config.yml"
fi

# Disable optional proxy modules through the proxy's own supported modules.yml.
# The MCEEW smoke exercises only the plugin and avoids unrelated module downloads.
printf 'version: 2\nmodules: []\n' > "$runtime/modules.yml"

# Bind this disposable proxy only to loopback on an available port.
printf 'listeners:\n- host: 127.0.0.1:0\n' > "$runtime/config.yml"
cd "$runtime"
set -o pipefail
(sleep 6; printf '%s\n' eew mceew 'eew info jma' 'eew info cenc' \
  'eew info tsunami' 'eew info special VYSE50' 'eew reload'; sleep 2; echo end) | \
  timeout 30s java -jar proxy.jar 2>&1 | tee runtime.log

grep -F 'Listening on /127.0.0.1:' runtime.log
grep -F "Loaded plugin MCEEW version $expected_version" runtime.log
grep -F "Enabled plugin MCEEW version $expected_version" runtime.log
grep -F "MCEEW BungeeCord $expected_version platform shell initialized." runtime.log
grep -F 'MCEEW BungeeCord operational runtime is disabled by configuration.' runtime.log
test "$(grep -Fc 'Plugin version: v' runtime.log)" -ge 2
grep -F 'Platform: BungeeCord / Waterfall' runtime.log
test "$(grep -Fc 'MCEEW runtime is not currently available.' runtime.log)" -eq 4
grep -F 'Configuration reloaded successfully.' runtime.log
grep -F 'MCEEW BungeeCord platform shell shut down.' runtime.log
cmp expected-config.yml plugins/MCEEW/config.yml
grep -Fx '  enabled: false' plugins/MCEEW/config.yml
grep -Fx 'enabled: false' plugins/bStats/config.yml

if [[ ${4:-} == --invalid-metrics-config ]]; then
  awk '
    /MCEEW BungeeCord bStats metrics could not be initialized/ { warnings++ }
    /MCEEW BungeeCord operational runtime is disabled by configuration/ && warnings != 1 { exit 1 }
    END { if (warnings != 1) exit 1 }
  ' runtime.log
elif grep -Fq 'MCEEW BungeeCord bStats metrics could not be initialized' runtime.log; then
  echo "$runtime_label failed to initialize metrics with a valid configuration." >&2
  exit 1
fi

if grep -Fq 'Connected to WebSocket API.' runtime.log; then
  echo "$runtime_label unexpectedly opened the Wolfx WebSocket."
  exit 1
fi
if grep -Eq 'ClassNotFoundException|NoClassDefFoundError|UnsupportedClassVersionError|NoSuchMethodError|AbstractMethodError|LinkageError' runtime.log; then
  echo "$runtime_label found a linkage failure."
  exit 1
fi

echo "$runtime_label smoke passed with MCEEW BungeeCord $expected_version."
