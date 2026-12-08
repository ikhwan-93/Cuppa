#!/usr/bin/env bash
set -euo pipefail
cd "$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mode="${1:?generate, unsigned or signed required}"
out="$PWD/build"
project="$PWD/Cuppa.xcodeproj"
if [[ "$mode" == generate ]]; then
  xcodebuild -version
  # A local build carries the account endpoint. The values come from the
  # repo-root .env.local, the same keys the Android build reads, and land in a
  # git-ignored companion config. CI checks out no .env.local, so its build
  # keeps the empty defaults and the app reports accounts as unavailable.
  env_file="../.env.local"
  if [[ -f "$env_file" ]]; then
    mkdir -p Config
    value() { { grep -m1 "^$1=" "$env_file" || true; } | cut -d= -f2- | tr -d '\r' | sed -e "s/^['\"]//" -e "s/['\"]\$//"; }
    url="$(value CUPPA_SUPABASE_URL)"
    key="$(value CUPPA_SUPABASE_ANON_KEY)"
    # Xcode reads `//` as a comment start, so the URL is written with an empty
    # `$()` expansion between its two slashes.
    printf 'CUPPA_SUPABASE_URL = %s\n' "$(printf '%s' "$url" | sed 's|//|/$()/|')" > Config/Supabase.local.xcconfig
    printf 'CUPPA_SUPABASE_ANON_KEY = %s\n' "$key" >> Config/Supabase.local.xcconfig
  fi
  xcodegen_ver=2.44.1
  tool_dir="$(mktemp -d)"
  trap 'rm -rf "$tool_dir"' EXIT
  curl -fsSL --retry 3 -o "$tool_dir/xcodegen.zip" \
    "https://github.com/yonaskolb/XcodeGen/releases/download/$xcodegen_ver/xcodegen.zip"
  printf '%s  %s\n' a2e905fb68446e9bb4008cdfe2e13e3f176d0cbcca828b71770f8e53fca91b73 \
    "$tool_dir/xcodegen.zip" | shasum -a 256 -c -
  ditto -x -k "$tool_dir/xcodegen.zip" "$tool_dir"
  "$tool_dir/xcodegen/bin/xcodegen" generate --spec project.yml
  exit 0
fi
[[ -d "$project" ]] || { printf 'Run generate first\n' >&2; exit 1; }
mkdir -p "$out/artifacts"
common=(-project "$project" -scheme Cuppa -configuration Release -destination 'generic/platform=iOS' -derivedDataPath "$out/DerivedData")
case "$mode" in
  unsigned)
    stage="$(mktemp -d)"
    trap 'rm -rf "$stage"' EXIT
    xcodebuild "${common[@]}" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
      CODE_SIGN_IDENTITY= CONFIGURATION_BUILD_DIR="$out/unsigned" build
    app="$out/unsigned/Cuppa.app"
    [[ -f "$app/Cuppa" && -f "$app/recipes.json" && ! -e "$app/embedded.mobileprovision" ]]
    xcrun lipo "$app/Cuppa" -verify_arch arm64
    xcrun vtool -show-build "$app/Cuppa" | grep -Eq 'platform IOS[[:space:]]*$'
    if codesign --display "$app" >/dev/null 2>&1; then
      # Some linker/toolchain combinations attach an ad hoc signature even
      # with project signing disabled. Strip only that kind of signature.
      codesign --display --verbose=4 "$app" 2>&1 | grep -Fx 'Signature=adhoc'
      codesign --remove-signature "$app/Cuppa"
    fi
    if codesign --display "$app" >/dev/null 2>&1; then
      printf 'Expected an unsigned device app\n' >&2
      exit 1
    fi
    mkdir -p "$stage/Payload"
    ditto "$app" "$stage/Payload/Cuppa.app"
    rm -f "$out/artifacts/Cuppa-unsigned.ipa"
    (cd "$stage" && /usr/bin/zip -qry "$out/artifacts/Cuppa-unsigned.ipa" Payload)
    ;;
  *) exit 2 ;;
esac
