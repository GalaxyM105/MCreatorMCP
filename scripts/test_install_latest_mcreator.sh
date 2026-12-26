#!/usr/bin/env bash
# Hermetic smoke test for controlled side-by-side MCreator installation behavior.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
ROOT="$WORK/root"
FAKEBIN="$WORK/fakebin"
SRC="$WORK/archive-src"
mkdir -p "$ROOT" "$FAKEBIN" "$SRC/payload/plugins" "$SRC/payload/lib"

cat > "$SRC/payload/mcreator.sh" <<'EOF'
#!/usr/bin/env bash
echo fake-mcreator
EOF
chmod +x "$SRC/payload/mcreator.sh"
touch "$SRC/payload/lib/mcreator.jar"
printf 'new-bundled\n' > "$SRC/payload/plugins/generator-test.zip"
tar -C "$SRC" -czf "$WORK/mcreator.tar.gz" payload

cat > "$FAKEBIN/gh" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' '{"tag_name":"2099.1.12345","name":"2099.1.12345","published_at":"2099-01-01T00:00:00Z","html_url":"https://example.invalid/release","prerelease":false,"draft":false}'
EOF
cat > "$FAKEBIN/curl" <<EOF
#!/usr/bin/env bash
out=""
prev=""
for arg in "\$@"; do
  if [[ "\$prev" == "-o" ]]; then out="\$arg"; fi
  prev="\$arg"
done
cp "$WORK/mcreator.tar.gz" "\$out"
EOF
chmod +x "$FAKEBIN/gh" "$FAKEBIN/curl"

mkdir -p "$ROOT/baseline"
ln -s "$ROOT/baseline" "$ROOT/mcreator-current"
export PATH="$FAKEBIN:$PATH"
export MCREATOR_INSTALL_ROOT="$ROOT"
script="$REPO_ROOT/scripts/install_latest_mcreator.sh"

bash "$script" > "$WORK/default-install.log" 2>&1
[[ -x "$ROOT/MCreator20991-12345/mcreator.sh" ]]
[[ "$(cat "$ROOT/MCreator20991-12345/.mcreator-mcp-install-version")" == "2099.1.12345" ]]
[[ "$(readlink "$ROOT/mcreator-current")" == "$ROOT/baseline" ]]
grep -q "current unchanged: $ROOT/baseline" "$WORK/default-install.log"

bash "$script" > "$WORK/repeat-noop.log" 2>&1
[[ "$(readlink "$ROOT/mcreator-current")" == "$ROOT/baseline" ]]
grep -q "already installed side by side" "$WORK/repeat-noop.log"

if bash "$script" --set-current > "$WORK/set-current-without-tag.log" 2>&1; then
  echo "--set-current unexpectedly succeeded without --tag" >&2
  exit 1
fi
grep -q -- "--set-current requires --tag" "$WORK/set-current-without-tag.log"
[[ "$(readlink "$ROOT/mcreator-current")" == "$ROOT/baseline" ]]

bash "$script" --tag 2099.1.12345 --set-current > "$WORK/set-current.log" 2>&1
[[ "$(readlink "$ROOT/mcreator-current")" == "$ROOT/MCreator20991-12345" ]]
grep -q "current=$ROOT/mcreator-current -> $ROOT/MCreator20991-12345" "$WORK/set-current.log"

ROOTP="$WORK/root-preserve"
mkdir -p "$ROOTP/baseline/plugins"
printf 'generator-test.zip\n' > "$ROOTP/baseline/.mcreator-mcp-bundled-plugins"
printf 'old-bundled\n' > "$ROOTP/baseline/plugins/generator-test.zip"
printf 'user-plugin\n' > "$ROOTP/baseline/plugins/custom-plugin.zip"
printf 'extension-plugin\n' > "$ROOTP/baseline/plugins/MCreatorMCP.zip"
ln -s "$ROOTP/baseline" "$ROOTP/mcreator-current"
MCREATOR_INSTALL_ROOT="$ROOTP" bash "$script" --preserve-plugins > "$WORK/preserve-install.log" 2>&1
[[ "$(cat "$ROOTP/MCreator20991-12345/plugins/custom-plugin.zip")" == "user-plugin" ]]
[[ "$(cat "$ROOTP/MCreator20991-12345/plugins/generator-test.zip")" == "new-bundled" ]]
[[ ! -e "$ROOTP/MCreator20991-12345/plugins/MCreatorMCP.zip" ]]

ROOTN="$WORK/root-no-manifest"
mkdir -p "$ROOTN/baseline/plugins"
printf 'user-plugin\n' > "$ROOTN/baseline/plugins/custom-plugin.zip"
ln -s "$ROOTN/baseline" "$ROOTN/mcreator-current"
if MCREATOR_INSTALL_ROOT="$ROOTN" bash "$script" --preserve-plugins > "$WORK/no-manifest.log" 2>&1; then
  echo "--preserve-plugins unexpectedly succeeded without a bundled-plugin manifest" >&2
  exit 1
fi
grep -q "Refusing --preserve-plugins" "$WORK/no-manifest.log"
[[ ! -e "$ROOTN/MCreator20991-12345" ]]


ROOTS="$WORK/root-staged"
mkdir -p "$ROOTS/baseline/plugins"
printf 'generator-test.zip\n' > "$ROOTS/baseline/.mcreator-mcp-bundled-plugins"
printf 'old-bundled\n' > "$ROOTS/baseline/plugins/generator-test.zip"
printf 'staged-user-plugin\n' > "$ROOTS/baseline/plugins/staged-plugin.zip"
ln -s "$ROOTS/baseline" "$ROOTS/mcreator-current"
MCREATOR_INSTALL_ROOT="$ROOTS" bash "$script" > "$WORK/staged-default.log" 2>&1
[[ ! -e "$ROOTS/MCreator20991-12345/plugins/staged-plugin.zip" ]]
MCREATOR_INSTALL_ROOT="$ROOTS" bash "$script" --preserve-plugins > "$WORK/staged-preserve.log" 2>&1
[[ "$(cat "$ROOTS/MCreator20991-12345/plugins/staged-plugin.zip")" == "staged-user-plugin" ]]
[[ "$(cat "$ROOTS/MCreator20991-12345/plugins/generator-test.zip")" == "new-bundled" ]]


ROOTF="$WORK/root-copy-failure"
mkdir -p "$ROOTF/baseline/plugins"
printf 'generator-test.zip\n' > "$ROOTF/baseline/.mcreator-mcp-bundled-plugins"
printf 'bad-user-plugin\n' > "$ROOTF/baseline/plugins/a-bad-plugin.zip"
printf 'good-user-plugin\n' > "$ROOTF/baseline/plugins/z-good-plugin.zip"
chmod 000 "$ROOTF/baseline/plugins/a-bad-plugin.zip"
ln -s "$ROOTF/baseline" "$ROOTF/mcreator-current"
if MCREATOR_INSTALL_ROOT="$ROOTF" bash "$script" --preserve-plugins > "$WORK/copy-failure.log" 2>&1; then
  chmod 644 "$ROOTF/baseline/plugins/a-bad-plugin.zip"
  echo "--preserve-plugins unexpectedly succeeded after a plugin copy failure" >&2
  exit 1
fi
[[ ! -e "$ROOTF/MCreator20991-12345" ]]
chmod 644 "$ROOTF/baseline/plugins/a-bad-plugin.zip"

ROOTC="$WORK/root-clean"
mkdir -p "$ROOTC"
MCREATOR_INSTALL_ROOT="$ROOTC" bash "$script" > "$WORK/clean-install.log" 2>&1
[[ "$(readlink "$ROOTC/mcreator-current")" == "$ROOTC/MCreator20991-12345" ]]
grep -q "current initialized: $ROOTC/mcreator-current -> $ROOTC/MCreator20991-12345" "$WORK/clean-install.log"


mkdir -p "$WORK/relroot"
(cd "$WORK" && MCREATOR_INSTALL_ROOT=relroot bash "$script" > "$WORK/relative-root-install.log" 2>&1)
[[ "$(readlink "$WORK/relroot/mcreator-current")" == "$WORK/relroot/MCreator20991-12345" ]]
[[ -x "$WORK/relroot/mcreator-current/mcreator.sh" ]]
grep -q "current initialized: $WORK/relroot/mcreator-current -> $WORK/relroot/MCreator20991-12345" "$WORK/relative-root-install.log"


mkdir -p "$WORK/cdpathroot" "$WORK/cdcwd"
(cd "$WORK/cdcwd" && CDPATH="$WORK" MCREATOR_INSTALL_ROOT=cdpathroot bash "$script" > "$WORK/cdpath-install.log" 2>&1)
[[ "$(readlink "$WORK/cdcwd/cdpathroot/mcreator-current")" == "$WORK/cdcwd/cdpathroot/MCreator20991-12345" ]]
[[ -x "$WORK/cdcwd/cdpathroot/mcreator-current/mcreator.sh" ]]
[[ ! -e "$WORK/cdpathroot/mcreator-current" ]]

SYMB="$WORK/symlink-case"
mkdir -p "$SYMB" "$WORK/physical-target" "$WORK/physical-inner"
ln -s "$WORK/physical-target" "$SYMB/link"
MCREATOR_INSTALL_ROOT="$SYMB/link/../physical-inner" bash "$script" > "$WORK/symlink-dotdot-install.log" 2>&1
[[ "$(readlink "$WORK/physical-inner/mcreator-current")" == "$WORK/physical-inner/MCreator20991-12345" ]]
[[ -x "$WORK/physical-inner/mcreator-current/mcreator.sh" ]]
[[ ! -e "$SYMB/inner/mcreator-current" ]]


NOPYBIN="$WORK/no-python-bin"
mkdir -p "$NOPYBIN"
ln -s /usr/bin/bash "$NOPYBIN/bash"
ln -s /usr/bin/cat "$NOPYBIN/cat"
env PATH="$NOPYBIN" bash "$script" --help > "$WORK/help-without-python.log" 2>&1
grep -q "Usage: scripts/install_latest_mcreator.sh" "$WORK/help-without-python.log"

echo "controlled installer smoke test passed"
