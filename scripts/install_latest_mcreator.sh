#!/usr/bin/env bash
# Resolve the latest stable Linux MCreator release through authenticated GitHub
# CLI/API and install it side by side without mutating the validated baseline.
set -euo pipefail

ROOT="${MCREATOR_INSTALL_ROOT:-/home/ubuntu/repos}"
SET_CURRENT=0
PRESERVE_PLUGINS=0
REQUESTED_TAG=""

usage() {
  cat >&2 <<'EOF'
Usage: scripts/install_latest_mcreator.sh [--tag TAG] [--set-current] [--preserve-plugins]

By default this script is non-mutating with respect to the pinned baseline: it
installs the latest release in a version/build-specific side-by-side directory
and leaves /home/ubuntu/repos/mcreator-current unchanged when a baseline already
exists. Use --set-current only together with an explicit verified --tag after
the controlled migration verification rules allow a baseline switch.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --set-current) SET_CURRENT=1 ;;
    --preserve-plugins) PRESERVE_PLUGINS=1 ;;
    --tag)
      [[ $# -ge 2 ]] || { echo "--tag requires a value" >&2; exit 64; }
      REQUESTED_TAG="$2"
      shift
      ;;
    -h|--help) usage; exit 0 ;;
    *) usage; echo "Unknown argument: $1" >&2; exit 64 ;;
  esac
  shift
done

if [[ "$SET_CURRENT" == 1 && -z "$REQUESTED_TAG" ]]; then
  echo "--set-current requires --tag so the switch cannot race a newer upstream release" >&2
  exit 64
fi
if [[ -n "$REQUESTED_TAG" && ! "$REQUESTED_TAG" =~ ^[0-9]{4}\.[0-9]+\.[0-9]+$ ]]; then
  echo "--tag must use the stable MCreator tag form YEAR.MINOR.BUILD (for example 2026.3.51715)" >&2
  exit 64
fi

if ! command -v python3 >/dev/null 2>&1; then
  echo "python3 is required for installer path and release-metadata validation" >&2
  exit 69
fi

if ! command -v gh >/dev/null 2>&1; then
  echo "GitHub CLI 'gh' is required for authenticated latest-release detection" >&2
  exit 69
fi

mkdir -p "$ROOT"
ROOT="$(python3 -c 'import os,sys; print(os.path.realpath(sys.argv[1]))' "$ROOT")"

if [[ -n "$REQUESTED_TAG" ]]; then
  release_endpoint="repos/MCreator/MCreator/releases/tags/$REQUESTED_TAG"
  release_kind="requested-release"
else
  release_endpoint="repos/MCreator/MCreator/releases/latest"
  release_kind="latest-release"
fi
release_json="$(gh api "$release_endpoint" --jq '{tag_name,name,published_at,html_url,prerelease,draft}' 2>&1)" || {
  echo "Authenticated GitHub $release_kind check failed: $release_json" >&2
  exit 69
}
python3 - "$release_json" <<'PY' >/dev/null
import json,sys
try:
    data=json.loads(sys.argv[1])
except Exception:
    raise SystemExit('release response was not valid JSON')
if data.get('draft') or data.get('prerelease'):
    raise SystemExit('latest release is not a stable non-prerelease')
PY

tag="$(python3 - "$release_json" <<'PY'
import json,sys
print(json.loads(sys.argv[1])['tag_name'])
PY
)"
if [[ ! "$tag" =~ ^[0-9]{4}\.[0-9]+\.[0-9]+$ ]]; then
  echo "Unexpected stable MCreator tag from GitHub API: $tag" >&2
  exit 65
fi

major="${tag%.*}"
build="${tag##*.}"
year="${major%%.*}"
minor="${major##*.}"
family="${year}${minor}"
exact_dir="$ROOT/MCreator${family}-${build}"
legacy_dir="$ROOT/MCreator${family}"
marker_name=".mcreator-mcp-install-version"
install_dir=""

preserve_plugins_into() {
  local target_dir="$1"
  [[ "$PRESERVE_PLUGINS" == 1 && -d "$ROOT/mcreator-current/plugins" ]] || return 0

  mkdir -p "$target_dir/plugins"
  local -A bundled_plugins=()
  local bundled_manifest="$ROOT/mcreator-current/.mcreator-mcp-bundled-plugins"
  if [[ ! -f "$bundled_manifest" ]]; then
    echo "Refusing --preserve-plugins because $bundled_manifest is missing; cannot distinguish user plugins from bundled plugins" >&2
    return 73
  fi
  local plugin_name plugin_file
  while IFS= read -r plugin_name; do
    [[ -n "$plugin_name" ]] && bundled_plugins["$plugin_name"]=1
  done < "$bundled_manifest"
  local copy_failed=0
  while IFS= read -r -d '' plugin_file; do
    plugin_name="$(basename "$plugin_file")"
    if [[ -z "${bundled_plugins[$plugin_name]:-}" && "$plugin_name" != "MCreatorMCP.zip" && ! -e "$target_dir/plugins/$plugin_name" ]]; then
      local tmp_copy="$target_dir/plugins/.$plugin_name.copy.$$"
      rm -f -- "$tmp_copy"
      if cp -a -- "$plugin_file" "$tmp_copy" && mv -f -- "$tmp_copy" "$target_dir/plugins/$plugin_name"; then
        :
      else
        copy_failed=1
      fi
      rm -f -- "$tmp_copy"
    fi
  done < <(find "$ROOT/mcreator-current/plugins" -mindepth 1 -maxdepth 1 -type f -print0)
  return "$copy_failed"
}

for candidate in "$exact_dir" "$legacy_dir"; do
  if [[ -x "$candidate/mcreator.sh" && -f "$candidate/$marker_name" && "$(cat "$candidate/$marker_name")" == "$tag" ]]; then
    install_dir="$candidate"
    break
  fi
done

if [[ -n "$install_dir" ]]; then
  if ! preserve_plugins_into "$install_dir"; then
    exit 73
  fi
  echo "MCreator $tag already installed side by side at $install_dir"
else
  if [[ -e "$exact_dir" ]]; then
    echo "Refusing to mutate existing unverified directory $exact_dir; move it aside or verify its marker first" >&2
    exit 73
  fi

  archive="$ROOT/MCreator.$major.Linux.64bit.tar.gz"
  download_url="https://github.com/MCreator/MCreator/releases/download/$tag/MCreator.$major.Linux.64bit.tar.gz"
  tmp_dir="$ROOT/.MCreator${family}-${build}.tmp"
  tmp_archive="$archive.download"
  rm -rf "$tmp_dir"
  mkdir -p "$tmp_dir"

  echo "Downloading MCreator $tag from $download_url"
  curl -fL --retry 3 --retry-delay 5 -o "$tmp_archive" "$download_url"
  tar -xzf "$tmp_archive" -C "$tmp_dir" --strip-components=1
  rm -f "$tmp_archive"

  if [[ -d "$tmp_dir/plugins" ]]; then
    find "$tmp_dir/plugins" -mindepth 1 -maxdepth 1 -type f -printf '%f\n' | sort > "$tmp_dir/.mcreator-mcp-bundled-plugins"
  else
    : > "$tmp_dir/.mcreator-mcp-bundled-plugins"
  fi

  if ! preserve_plugins_into "$tmp_dir"; then
    rm -rf "$tmp_dir"
    exit 73
  fi

  partial="$exact_dir.partial"
  rm -rf "$partial"
  mv "$tmp_dir" "$partial"
  chmod +x "$partial/mcreator.sh"
  printf '%s\n' "$tag" > "$partial/$marker_name"
  mv "$partial" "$exact_dir"
  install_dir="$exact_dir"
  echo "Installed MCreator $tag side by side at $install_dir"
fi

if [[ "$SET_CURRENT" == 1 ]]; then
  ln -sfn "$install_dir" "$ROOT/mcreator-current"
  echo "current=$ROOT/mcreator-current -> $install_dir"
elif [[ ! -e "$ROOT/mcreator-current" && ! -L "$ROOT/mcreator-current" ]]; then
  ln -s "$install_dir" "$ROOT/mcreator-current"
  echo "current initialized: $ROOT/mcreator-current -> $install_dir"
else
  current_target=""
  if [[ -L "$ROOT/mcreator-current" ]]; then
    current_target="$(readlink "$ROOT/mcreator-current")"
  fi
  echo "current unchanged: ${current_target:-<absent>}"
fi
