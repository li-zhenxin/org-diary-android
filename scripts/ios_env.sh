#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
IOS_PROJECT_PATH="$REPO_ROOT/iosApp/iosApp.xcodeproj"
IOS_SCHEME="${IOS_SCHEME:-iosApp}"

ensure_xcode() {
  export DEVELOPER_DIR="${DEVELOPER_DIR:-/Applications/Xcode.app/Contents/Developer}"

  if [[ ! -x "$DEVELOPER_DIR/usr/bin/xcodebuild" ]]; then
    echo "未找到可用的 Xcode。请确认 /Applications/Xcode.app 已安装。" >&2
    exit 1
  fi
}

ensure_java() {
  if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
    return
  fi

  local detected=""
  if [[ -x /usr/libexec/java_home ]]; then
    detected="$(/usr/libexec/java_home -v 17+ 2>/dev/null || true)"
  fi

  for candidate in \
    "$detected" \
    "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
    "/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home" \
    "/Applications/IntelliJ IDEA CE.app/Contents/jbr/Contents/Home" \
    "/Applications/PyCharm.app/Contents/jbr/Contents/Home" \
    "/Applications/PyCharm CE.app/Contents/jbr/Contents/Home"
  do
    if [[ -n "$candidate" && -x "$candidate/bin/java" ]]; then
      export JAVA_HOME="$candidate"
      export PATH="$JAVA_HOME/bin:$PATH"
      return
    fi
  done

  echo "未找到 Java 17+ 运行时。请先安装 JDK，或设置 JAVA_HOME。" >&2
  exit 1
}

setup_writable_caches() {
  local cache_root="$REPO_ROOT/.xcode-cache"
  local default_gradle_home="$HOME/.gradle"
  local default_android_home="$HOME/.android"
  local default_konan_home="$HOME/.konan"

  if [[ -z "${GRADLE_USER_HOME:-}" ]] && ! mkdir -p "$default_gradle_home" 2>/dev/null; then
    export GRADLE_USER_HOME="$cache_root/gradle"
  fi

  if [[ -z "${ANDROID_USER_HOME:-}" ]] && ! mkdir -p "$default_android_home" 2>/dev/null; then
    export ANDROID_USER_HOME="$cache_root/android"
  fi

  if [[ -z "${KONAN_DATA_DIR:-}" ]] && ! mkdir -p "$default_konan_home" 2>/dev/null; then
    export KONAN_DATA_DIR="$cache_root/konan"
  fi

  mkdir -p \
    "${GRADLE_USER_HOME:-$default_gradle_home}" \
    "${ANDROID_USER_HOME:-$default_android_home}" \
    "${KONAN_DATA_DIR:-$default_konan_home}"
}

read_xcconfig_value() {
  local key="$1"
  local file="$2"
  local value=""

  [[ -f "$file" ]] || return 1

  value="$(
    awk -F '=' -v key="$key" '
      {
        lhs = $1
        gsub(/^[[:space:]]+|[[:space:]]+$/, "", lhs)
        if (lhs == key) {
          val = $2
        }
      }
      END {
        gsub(/^[[:space:]]+|[[:space:]]+$/, "", val)
        print val
      }
    ' "$file"
  )"

  [[ -n "$value" ]] || return 1
  printf '%s\n' "$value"
}

resolve_signing_value() {
  local key="$1"
  local explicit_value="${2:-}"
  local value=""

  if [[ -n "$explicit_value" ]]; then
    printf '%s\n' "$explicit_value"
    return 0
  fi

  for file in \
    "$REPO_ROOT/iosApp/Configuration/Config.local.xcconfig" \
    "$REPO_ROOT/iosApp/Configuration/Config.xcconfig"
  do
    value="$(read_xcconfig_value "$key" "$file" || true)"
    if [[ -n "$value" ]]; then
      printf '%s\n' "$value"
      return 0
    fi
  done

  return 1
}

bool_to_plist_tag() {
  case "$1" in
    1|yes|YES|true|TRUE) echo "true" ;;
    *) echo "false" ;;
  esac
}

print_command() {
  printf '执行命令:'
  printf ' %q' "$@"
  printf '\n'
}
