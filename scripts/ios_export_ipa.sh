#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/ios_env.sh"

usage() {
  cat <<'EOF'
用法:
  ./scripts/ios_export_ipa.sh [选项]

选项:
  --archive-path <path>             输入 xcarchive 路径
  --export-path <path>              输出目录，默认 build/ios/export/<method>
  --method <value>                  导出方式，默认 debugging
                                    可选: debugging, release-testing, app-store-connect
  --team-id <id>                    覆盖 teamID
  --bundle-id <id>                  可选，聚焦导出指定 bundle identifier
  --signing-style <automatic|manual>
                                    默认 automatic
  --destination <export|upload>     默认 export
  --allow-provisioning-updates      允许 Xcode 自动更新签名与描述文件
  --dry-run                         生成 ExportOptions.plist 并打印命令，不执行导出
  -h, --help                        显示帮助
EOF
}

archive_path="$REPO_ROOT/build/ios/archive/OrgDiary.xcarchive"
method="debugging"
export_path=""
team_id="${IOS_TEAM_ID:-}"
bundle_id="${IOS_BUNDLE_ID:-}"
signing_style="automatic"
destination="export"
allow_provisioning_updates=0
dry_run=0

while [[ $# -gt 0 ]]; do
  case "$1" in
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
    --signing-style)
      signing_style="$2"
      shift 2
      ;;
    --destination)
      destination="$2"
      shift 2
      ;;
    --allow-provisioning-updates)
      allow_provisioning_updates=1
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

if [[ "$dry_run" -eq 0 && ! -d "$archive_path" ]]; then
  echo "未找到 archive: $archive_path" >&2
  exit 1
fi

resolved_team_id="$(resolve_signing_value "TEAM_ID" "$team_id" || true)"
resolved_bundle_id="$(resolve_signing_value "BUNDLE_ID" "$bundle_id" || true)"

if [[ -z "$export_path" ]]; then
  export_path="$REPO_ROOT/build/ios/export/$method"
fi

mkdir -p "$export_path"
export_options_plist="$export_path/ExportOptions.plist"

cat > "$export_options_plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "https://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>destination</key>
	<string>$destination</string>
	<key>method</key>
	<string>$method</string>
	<key>signingStyle</key>
	<string>$signing_style</string>
	<key>stripSwiftSymbols</key>
	<true/>
EOF

if [[ -n "$resolved_team_id" ]]; then
  cat >> "$export_options_plist" <<EOF
	<key>teamID</key>
	<string>$resolved_team_id</string>
EOF
fi

if [[ -n "$resolved_bundle_id" ]]; then
  cat >> "$export_options_plist" <<EOF
	<key>distributionBundleIdentifier</key>
	<string>$resolved_bundle_id</string>
EOF
fi

if [[ "$method" == "app-store-connect" ]]; then
  cat >> "$export_options_plist" <<'EOF'
	<key>uploadSymbols</key>
	<true/>
EOF
fi

cat >> "$export_options_plist" <<'EOF'
</dict>
</plist>
EOF

cmd=(
  xcodebuild
  -exportArchive
  -archivePath "$archive_path"
  -exportPath "$export_path"
  -exportOptionsPlist "$export_options_plist"
)

if [[ "$allow_provisioning_updates" -eq 1 ]]; then
  cmd+=(-allowProvisioningUpdates -allowProvisioningDeviceRegistration)
fi

echo "导出配置:"
echo "  archive: $archive_path"
echo "  export path: $export_path"
echo "  method: $method"
echo "  signing style: $signing_style"
echo "  destination: $destination"
echo "  export options: $export_options_plist"
print_command "${cmd[@]}"

if [[ "$dry_run" -eq 1 ]]; then
  exit 0
fi

"${cmd[@]}"

echo "导出完成，目录: $export_path"
