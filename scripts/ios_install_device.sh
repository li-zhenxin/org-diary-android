#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/ios_env.sh"

usage() {
  cat <<'EOF'
用法:
  ./scripts/ios_install_device.sh --device <udid|name> [--archive-path <path> | --app-path <path>]
  ./scripts/ios_install_device.sh --list-devices

说明:
  devicectl 只能直接安装 .app 包。
  如果传入 --archive-path，脚本会自动从 xcarchive 中找到 .app。
EOF
}

device=""
archive_path=""
app_path=""
list_devices=0
dry_run=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --device)
      device="$2"
      shift 2
      ;;
    --archive-path)
      archive_path="$2"
      shift 2
      ;;
    --app-path)
      app_path="$2"
      shift 2
      ;;
    --list-devices)
      list_devices=1
      shift
      ;;
    --dry-run)
      dry_run=1
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "未知参数: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

ensure_xcode

if [[ "$list_devices" -eq 1 ]]; then
  exec xcrun devicectl list devices
fi

if [[ -z "$device" ]]; then
  echo "缺少 --device。" >&2
  usage >&2
  exit 1
fi

if [[ -n "$archive_path" ]]; then
  if [[ ! -d "$archive_path" ]]; then
    echo "未找到 archive: $archive_path" >&2
    exit 1
  fi
  app_path="$(find "$archive_path/Products/Applications" -type d -name '*.app' | head -n 1)"
fi

if [[ -z "$app_path" || ! -d "$app_path" ]]; then
  echo "未找到可安装的 .app。请提供 --app-path 或有效的 --archive-path。" >&2
  exit 1
fi

cmd=(
  xcrun
  devicectl
  device
  install
  app
  --device "$device"
  "$app_path"
)

print_command "${cmd[@]}"

if [[ "$dry_run" -eq 1 ]]; then
  exit 0
fi

"${cmd[@]}"
