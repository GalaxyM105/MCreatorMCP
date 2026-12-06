#!/usr/bin/env bash
# Install the latest stable Linux MCreator release beside any older versions.
# The script deliberately avoids the GitHub API: releases/latest redirects to the
# current tag, while API calls are often rate-limited on shared CI egress IPs.
set -euo pipefail

ROOT="${MCREATOR_INSTALL_ROOT:-/home/ubuntu/repos}"
RELEASES_URL="https://github.com/MCreator/MCreator/releases/latest"
mkdir -p "$ROOT"

redirect_url="$(curl -fsSIL -o /dev/null -w '%{url_effective}' "$RELEASES_URL")"
tag="${redirect_url##*/}"
if [[ ! "$tag" =~ ^[0-9]{4}\.[0-9]+\.[0-9]+$ ]]; then
  echo "Could not resolve latest stable MCreator tag from $RELEASES_URL (got: $redirect_url)" >&2
  exit 1
fi

major="${tag%.*}"
year="${major%%.*}"
minor="${major##*.}"
install_dir="$ROOT/MCreator${year}${minor}"
marker="$install_dir/.mcreator-mcp-install-version"
archive="$ROOT/MCreator.$major.Linux.64bit.tar.gz"
download_url="https://github.com/MCreator/MCreator/releases/download/$tag/MCreator.$major.Linux.64bit.tar.gz"

if [[ -x "$install_dir/mcreator.sh" && -f "$marker" && "$(cat "$marker")" == "$tag" ]]; then
  ln -sfn "$install_dir" "$ROOT/mcreator-current"
  echo "MCreator $tag already installed at $install_dir"
  echo "current=$ROOT/mcreator-current"
  exit 0
fi

if [[ -d "$install_dir" ]] && pgrep -f 'java .*net\.mcreator\.Launcher' >/dev/null; then
  echo "MCreator is running; stop it before replacing $install_dir" >&2
  exit 2
fi

tmp_dir="$ROOT/.MCreator${year}${minor}.tmp"
tmp_archive="$archive.download"
rm -rf "$tmp_dir"
mkdir -p "$tmp_dir"

echo "Downloading MCreator $tag from $download_url"
curl -fL --retry 3 --retry-delay 5 -o "$tmp_archive" "$download_url"
tar -xzf "$tmp_archive" -C "$tmp_dir" --strip-components=1
rm -f "$tmp_archive"

# Reinstalling a newer build of the same release replaces the install directory.
# Preserve user-installed plugin files that are not part of the extracted release;
# built-in generator/core zips always come from the fresh extraction.
if [[ -d "$install_dir/plugins" ]]; then
  mkdir -p "$tmp_dir/plugins"
  while IFS= read -r -d '' plugin_file; do
    plugin_name="$(basename "$plugin_file")"
    if [[ ! -e "$tmp_dir/plugins/$plugin_name" ]]; then
      cp -a "$plugin_file" "$tmp_dir/plugins/$plugin_name"
    fi
  done < <(find "$install_dir/plugins" -mindepth 1 -maxdepth 1 -type f -print0)
fi

rm -rf "$install_dir.partial"
mv "$tmp_dir" "$install_dir.partial"
chmod +x "$install_dir.partial/mcreator.sh"
printf '%s\n' "$tag" > "$install_dir.partial/.mcreator-mcp-install-version"
rm -rf "$install_dir"
mv "$install_dir.partial" "$install_dir"
ln -sfn "$install_dir" "$ROOT/mcreator-current"

echo "Installed MCreator $tag at $install_dir"
echo "current=$ROOT/mcreator-current"
