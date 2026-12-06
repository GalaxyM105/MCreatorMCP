#!/usr/bin/env bash
# Prepare and optionally warm a minimal workspace using the newest NeoForge
# generator bundled with the current MCreator install. Keeping this generated
# workspace in step with MCreator avoids hard-coded Minecraft/NeoForge versions.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MCreator_HOME="${MCREATOR_HOME:-/home/ubuntu/repos/mcreator-current}"
TARGET="${CACHE_WARMER_DIR:-$ROOT/test-workspace/cache-warmer}"
PREPARE_ONLY=0
if [[ "${1:-}" == "--prepare-only" ]]; then
  PREPARE_ONLY=1
fi

if [[ ! -d "$MCreator_HOME/plugins" ]]; then
  echo "MCreator plugins folder not found: $MCreator_HOME/plugins" >&2
  exit 1
fi

export MCreator_HOME TARGET
python3 - <<'PY'
import os, re, shutil, zipfile
from pathlib import Path

home = Path(os.environ['MCreator_HOME'])
target = Path(os.environ['TARGET'])

def key_parts(name):
    parts = []
    for token in name.split('.'):
        parts.append(int(token) if token.isdigit() else -1)
    return tuple(parts)

best = None
for zip_path in sorted((home / 'plugins').glob('generator-*.zip')):
    with zipfile.ZipFile(zip_path) as zf:
        for name in zf.namelist():
            match = re.fullmatch(r'(neoforge-([^/]+))/generator\.yaml', name)
            if not match:
                continue
            yaml = zf.read(name).decode('utf-8', 'replace')
            build = re.search(r'^buildfileversion:\s*(\S+)', yaml, re.M)
            candidate = (key_parts(match.group(2)), zip_path, match.group(1), build.group(1) if build else '')
            if best is None or candidate[0] > best[0]:
                best = candidate

if best is None:
    raise SystemExit(f'No NeoForge generator found in {home}/plugins')

_, zip_path, generator, build_version = best
prefix = generator + '/workspacebase/'
marker = target / '.mcreator-mcp-cache-warmer'
if target.exists():
    cache_warmer_signature = (target / 'mcreator.gradle').exists() and (
        target / 'src/main/java/com/example/cachewarmer/CacheWarmer.java').exists()
    if any(target.iterdir()) and not marker.exists() and not cache_warmer_signature:
        raise SystemExit(
            f'Refusing to replace {target}: it does not look like an MCreatorMCP cache warmer. '
            'Choose an empty CACHE_WARMER_DIR or remove it manually.')
    shutil.rmtree(target)
target.mkdir(parents=True)
marker.write_text(generator + '\n')

with zipfile.ZipFile(zip_path) as zf:
    for member in zf.infolist():
        if not member.filename.startswith(prefix) or member.is_dir():
            continue
        rel = member.filename[len(prefix):]
        dest = target / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(zf.read(member.filename))

gradlew = target / 'gradlew'
if gradlew.exists():
    gradlew.chmod(0o755)

# MCreator expands workspacebase templates when creating a real workspace; the
# cache warmer is standalone, so expand the only generator token it needs here.
build_gradle = target / 'build.gradle'
build_gradle.write_text(build_gradle.read_text().replace('${generator.getGeneratorBuildFileVersion()}', build_version))
(target / 'mcreator.gradle').write_text('')

package = 'com.example.cachewarmer'
java_dir = target / 'src/main/java/com/example/cachewarmer'
res_dir = target / 'src/main/resources/META-INF'
java_dir.mkdir(parents=True, exist_ok=True)
res_dir.mkdir(parents=True, exist_ok=True)
(java_dir / 'CacheWarmer.java').write_text('''package com.example.cachewarmer;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("cachewarmer")
public class CacheWarmer {
    public CacheWarmer(IEventBus modEventBus) {
    }
}
''')
(res_dir / 'neoforge.mods.toml').write_text('''modLoader="javafml"
loaderVersion="[4,)"
license="MIT"

[[mods]]
modId="cachewarmer"
version="1.0"
displayName="Cache Warmer"
description="Pre-downloads NeoForge and Minecraft artifacts for MCreatorMCP testing."
''')

print(f'prepared cache warmer for {generator} (NeoForge {build_version}) at {target}')
PY

if [[ "$PREPARE_ONLY" == 1 ]]; then
  exit 0
fi

cd "$TARGET"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-/home/ubuntu/.mcreator/gradle}"
./gradlew downloadAssets createMinecraftArtifacts compileJava --no-daemon
