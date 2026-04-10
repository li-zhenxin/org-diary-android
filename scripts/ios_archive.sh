#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/ios_env.sh"

usage() {
  cat <<'EOF'
用法:
  ./scripts/ios_archive.sh [选项]

选项:
  --configuration <Debug|Release>   构建配置，默认 Release
  --archive-path <path>             xcarchive 输出路径
  --derived-data-path <path>        DerivedData 输出路径
  --team-id <id>                    覆盖 TEAM_ID
  --bundle-id <id>                  覆盖 BUNDLE_ID
  --app-name <name>                 覆盖 APP_NAME
  --allow-provisioning-updates      允许 Xcode 自动更新签名与描述文件
  --unsigned                        不签名，仅验证 archive 流程
  --no-clean                        不执行 clean
  --dry-run                         只打印命令，不执行
  -h, --help                        显示帮助
EOF
}

configuration="Release"
archive_path="$REPO_ROOT/build/ios/archive/OrgDiary.xcarchive"
derived_data_path="$REPO_ROOT/build/ios/derived-data/archive"
team_id="${IOS_TEAM_ID:-}"
bundle_id="${IOS_BUNDLE_ID:-}"
app_name="${IOS_APP_NAME:-}"
allow_provisioning_updates=0
unsigned=0
run_clean=1
dry_run=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --configuration)
      configuration="$2"
      shift 2
      ;;
    --archive-path)
      archive_path="$2"
      shift 2
      ;;
    --derived-data-path)
      derived_data_path="$2"
      shift 2
      ;;
    --team-id)
      team_id="$2"
      shift 2
      ;;
    --bundle-id)
      bundle_id="$2"
      shift 2
      ;;
    --app-name)
      app_name="$2"
      shift 2
      ;;
    --allow-provisioning-updates)
      allow_provisioning_updates=1
      shift
      ;;
    --unsigned)
      unsigned=1
      shift
      ;;
    --no-clean)
      run_clean=0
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
ensure_java
setup_writable_caches

resolved_team_id="$(resolve_signing_value "TEAM_ID" "$team_id" || true)"
resolved_bundle_id="$(resolve_signing_value "BUNDLE_ID" "$bundle_id" || true)"
resolved_app_name="$(resolve_signing_value "APP_NAME" "$app_name" || true)"

if [[ -z "$resolved_app_name" ]]; then
  resolved_app_name="OrgDiary"
fi

if [[ "$unsigned" -eq 0 && -z "$resolved_team_id" ]]; then
  cat >&2 <<'EOF'
缺少 TEAM_ID，无法生成可安装的签名归档。
请二选一：
1. 复制 iosApp/Configuration/Config.local.example.xcconfig 为 Config.local.xcconfig 并填写 TEAM_ID
2. 在命令行追加 --team-id YOUR_TEAM_ID
EOF
  exit 1
fi

mkdir -p "$(dirname "$archive_path")" "$derived_data_path"

cmd=(
  xcodebuild
  -project "$IOS_PROJECT_PATH"
  -scheme "$IOS_SCHEME"
  -configuration "$configuration"
  -destination "generic/platform=iOS"
  -archivePath "$archive_path"
  -derivedDataPath "$derived_data_path"
)

if [[ "$allow_provisioning_updates" -eq 1 ]]; then
  cmd+=(-allowProvisioningUpdates -allowProvisioningDeviceRegistration)
fi

if [[ "$run_clean" -eq 1 ]]; then
  cmd+=(clean)
fi

cmd+=(archive)

if [[ "$unsigned" -eq 1 ]]; then
  cmd+=(CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO)
else
  cmd+=("TEAM_ID=$resolved_team_id")
fi

if [[ -n "$resolved_bundle_id" ]]; then
  cmd+=("BUNDLE_ID=$resolved_bundle_id")
fi

if [[ -n "$resolved_app_name" ]]; then
  cmd+=("APP_NAME=$resolved_app_name")
fi

echo "归档配置:"
echo "  project: $IOS_PROJECT_PATH"
echo "  scheme: $IOS_SCHEME"
echo "  configuration: $configuration"
echo "  archive: $archive_path"
echo "  derived data: $derived_data_path"
echo "  signing: $([[ "$unsigned" -eq 1 ]] && echo unsigned || echo automatic)"
print_command "${cmd[@]}"

if [[ "$dry_run" -eq 1 ]]; then
  exit 0
fi

"${cmd[@]}"

echo "归档完成: $archive_path"
