#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

usage() {
  cat <<'EOF'
用法:
  ./scripts/ios_release.sh [选项]

默认行为:
  1. 执行 signed archive
  2. 导出 IPA

常用示例:
  ./scripts/ios_release.sh --method debugging --team-id YOUR_TEAM_ID --allow-provisioning-updates
  ./scripts/ios_release.sh --method release-testing --team-id YOUR_TEAM_ID --allow-provisioning-updates
  ./scripts/ios_release.sh --unsigned --skip-export
EOF
}

configuration="Release"
archive_path="$REPO_ROOT/build/ios/archive/OrgDiary.xcarchive"
export_path=""
method="debugging"
team_id=""
bundle_id=""
app_name=""
allow_provisioning_updates=0
unsigned=0
skip_export=0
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
    --export-path)
      export_path="$2"
      shift 2
      ;;
    --method)
      method="$2"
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
    --skip-export)
      skip_export=1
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

archive_args=(
  --configuration "$configuration"
  --archive-path "$archive_path"
)

[[ -n "$team_id" ]] && archive_args+=(--team-id "$team_id")
[[ -n "$bundle_id" ]] && archive_args+=(--bundle-id "$bundle_id")
[[ -n "$app_name" ]] && archive_args+=(--app-name "$app_name")
[[ "$allow_provisioning_updates" -eq 1 ]] && archive_args+=(--allow-provisioning-updates)
[[ "$unsigned" -eq 1 ]] && archive_args+=(--unsigned)
[[ "$dry_run" -eq 1 ]] && archive_args+=(--dry-run)

"$SCRIPT_DIR/ios_archive.sh" "${archive_args[@]}"

if [[ "$skip_export" -eq 1 ]]; then
  exit 0
fi

if [[ "$unsigned" -eq 1 ]]; then
  echo "unsigned archive 不能导出可安装 IPA，请移除 --unsigned 或追加 --skip-export。" >&2
  exit 1
fi

export_args=(
  --archive-path "$archive_path"
  --method "$method"
)

if [[ -n "$export_path" ]]; then
  export_args+=(--export-path "$export_path")
fi

[[ -n "$team_id" ]] && export_args+=(--team-id "$team_id")
[[ -n "$bundle_id" ]] && export_args+=(--bundle-id "$bundle_id")
[[ "$allow_provisioning_updates" -eq 1 ]] && export_args+=(--allow-provisioning-updates)
[[ "$dry_run" -eq 1 ]] && export_args+=(--dry-run)

"$SCRIPT_DIR/ios_export_ipa.sh" "${export_args[@]}"
