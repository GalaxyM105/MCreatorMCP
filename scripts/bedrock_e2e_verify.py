#!/usr/bin/env python3
"""Bedrock end-to-end verification harness.

Verifies the Bedrock addon surface of the mcpext extension against a real
Bedrock Dedicated Server (BDS): builds content through the canonical MCP
tools in a disposable addon-generator workspace, exports the .mcaddon,
installs it into a fresh BDS world, boots the server, and asserts

  1. LOAD: the pack enters the world pack stack with zero schema/content
     errors mentioning the addon identifiers,
  2. BEHAVIOR: console `summon`/`setblock`/`testfor` succeed for the custom
     entity and block (non-vacuous oracles — the same commands with bogus
     identifiers must fail as syntax errors).

Requirements:
  - MCreator 2026.3+ running locally with the plugin loaded (port 3025)
    and no workspace open other than the one this harness creates
    (restart MCreator fresh before running; an open IDE window can keep
    MCP selection on another workspace).
  - A Bedrock Dedicated Server installation directory (the extracted
    bedrock-server zip). Pass with --bds-dir or BDS_DIR env var.
    Download: https://www.minecraft.net/en-us/download/server/bedrock
    (note: Akamai filters curl's default user agent — use a browser UA).

Usage: python3 scripts/bedrock_e2e_verify.py --bds-dir /path/to/server
Exit code 0 when every check passes, 1 otherwise.
"""

import argparse
import re
import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
import zipfile

BUILTIN = 'http://localhost:3025/mcp'

ENTITY_COMPONENTS = {
    "minecraft:health": {"value": 200, "max": 200},
    "minecraft:movement": {"value": 0.3},
    "minecraft:physics": {},
    "minecraft:type_family": {"family": ["monster", "bedrocke2e"]},
    "minecraft:collision_box": {"width": 1.4, "height": 2.8},
    # NOTE: minecraft:pushable is intentionally absent — it was removed
    # from the Bedrock schema in favor of standalone components and a real
    # 1.26.x server rejects it at pack load. This harness exists to catch
    # exactly that class of drift.
}
ITEM_COMPONENTS = {
    "minecraft:max_stack_size": 16,
    "minecraft:icon": {"textures": {"default": "bedrocke2e_voidite_shard"}},
}
BLOCK_COMPONENTS = {
    "minecraft:destructible_by_mining": {"seconds_to_destroy": 3.0},
    "minecraft:destructible_by_explosion": {"explosion_resistance": 15.0},
}

results = []
failures = []


def record(name, ok, detail=''):
    results.append({'name': name, 'ok': bool(ok), 'detail': str(detail)[:600]})
    if not ok:
        failures.append(name)
    print(('PASS ' if ok else 'FAIL ') + name, flush=True)


def rpc(name, args, timeout=300):
    payload = {'jsonrpc': '2.0', 'id': 1, 'method': 'tools/call',
               'params': {'name': name, 'arguments': args}}
    req = urllib.request.Request(BUILTIN, data=json.dumps(payload).encode(),
                                 headers={'Content-Type': 'application/json'})
    data = json.load(urllib.request.urlopen(req, timeout=timeout)).get('result', {})
    text = ''.join(c.get('text', '') for c in data.get('content', []))
    return data.get('isError', False), text


def wait_mcp_ready(timeout=240):
    end = time.time() + timeout
    while time.time() < end:
        try:
            err, text = rpc('mcpext_extension_info', {}, timeout=30)
            if not err and text:
                return json.loads(text)
        except Exception:
            pass
        time.sleep(2)
    return {}


def wait_workspace_selected(modid, timeout=240):
    end = time.time() + timeout
    while time.time() < end:
        info = wait_mcp_ready(timeout=30)
        if info.get('workspaceModId') == modid and info.get('workspaceSelected'):
            return True
        time.sleep(2)
    return False


def bds_wait_log(log_path, needle, timeout=20):
    end = time.time() + timeout
    while time.time() < end:
        if os.path.exists(log_path) and needle in open(log_path, errors='replace').read():
            return True
        time.sleep(0.5)
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--bds-dir', default=os.environ.get('BDS_DIR', ''),
                        help='Extracted bedrock-server directory')
    parser.add_argument('--keep', action='store_true', help='Keep temp workspace/world')
    parser.add_argument('--out', default=os.path.expanduser('~/devin-evidence/bedrock-e2e/latest-run'),
                        help='Persistent evidence directory for results, console log, and mcaddon')
    args = parser.parse_args()
    if not args.bds_dir or not os.path.isfile(os.path.join(args.bds_dir, 'bedrock_server')):
        print('error: --bds-dir must point at an extracted bedrock-server directory', flush=True)
        return 1

    work = tempfile.mkdtemp(prefix='bedrock_e2e_')
    # unique modid per run: repeated runs in the same MCreator instance must
    # not collide with elements created in stale IDE windows
    modid = 'be2e' + str(int(time.time()))[-6:]
    modname = 'BedrockE2E' + str(int(time.time()))[-4:]
    log_path = os.path.join(work, 'bds-console.log')
    server_proc = None
    try:
        # --- phase 1: disposable addon workspace + canonical content ---
        ws = os.path.join(work, 'ws')
        err, text = rpc('mcpext_create_workspace', {
            'modid': modid, 'workspaceFolder': ws, 'generator': 'addon-26.5x',
            'modName': modname, 'openWorkspace': True}, timeout=180)
        record('create-addon-workspace', not err and 'created' in text and 'addon' in text, text)
        if failures:
            return finish(work, args.keep, args.out)
        record('workspace-selected', wait_workspace_selected(modid, timeout=90),
               'workspaceModId must become the new unique modid; when another window '
               'keeps selection, restart MCreator fresh (no workspace windows) before running')

        # initial workspace generation is asynchronous: the bedrock source
        # roots only exist once generation finishes — poll for them
        rp_dir = os.path.join(ws, 'src', 'main', modid + '_resourcepack')
        end = time.time() + 300
        generated = False
        while time.time() < end:
            if os.path.isdir(rp_dir):
                generated = True
                break
            time.sleep(2)
        record('workspace-generated', generated, rp_dir)
        if failures:
            return finish(work, args.keep, args.out)

        for element_type, ident, comps in (
                ('entity', modid + ':voidite_titan', ENTITY_COMPONENTS),
                ('item', modid + ':voidite_shard', ITEM_COMPONENTS),
                ('block', modid + ':voidite_ore', BLOCK_COMPONENTS)):
            extra = {'spawnable': True, 'summonable': True} if element_type == 'entity' else {}
            err, text = rpc('mcpext_create_bedrock_behavior_json', {
                'elementType': element_type, 'identifier': ident,
                'componentsJson': json.dumps(comps), **extra})
            record('create-' + element_type, not err and ('"created":true' in text.replace(' ', '') or 'created' in text), text)

        mcaddon = os.path.join(work, 'bedrocke2e.mcaddon')
        err, text = rpc('mcpext_export_bedrock_addon', {'outputPath': mcaddon, 'overwrite': True}, timeout=300)
        record('export-mcaddon', not err and os.path.isfile(mcaddon), text)
        if failures:
            return finish(work, args.keep, args.out)

        entries = []
        zf = zipfile.ZipFile(mcaddon)
        for inner in zf.namelist():
            iz = zipfile.ZipFile(io.BytesIO(zf.read(inner)))
            entries.extend(iz.namelist())
        record('mcaddon-contents',
               'entities/voidite_titan.json' in entries and 'items/voidite_shard.json' in entries
               and 'blocks/voidite_ore.json' in entries, sorted(entries))

        # --- phase 2: BDS world preparation ---
        bds = args.bds_dir
        props = os.path.join(bds, 'server.properties')
        text = open(props).read()
        # online-mode deliberately stays enabled: verification never needs a
        # client, and xbox-authenticated join requirements mean unverified
        # players cannot enter the test world while the server is reachable
        for key, val in (('allow-list', 'false'), ('allow-cheats', 'true'),
                         ('content-log-file-enabled', 'true'), ('content-log-console-output-enabled', 'true')):
            text = re.sub(rf'^{key}=.*$', f'{key}={val}', text, flags=re.M)
        open(props, 'w').write(text)
        disabled = os.path.join(bds, 'allowlist.json.disabled')
        allowlist = os.path.join(bds, 'allowlist.json')
        if os.path.isfile(allowlist):
            os.replace(allowlist, disabled)

        server_proc = boot_bds(bds, log_path)
        booted = bds_wait_log(log_path, 'Server started', timeout=90)
        record('bds-first-boot', booted, 'world generation boot')
        if not booted:
            return finish(work, args.keep, args.out)
        # let spawn generation settle before stopping — truncating it leaves
        # the second boot doing heavy generation while probes are running
        time.sleep(20)
        server_proc.stdin.write(b'stop\n')
        server_proc.stdin.flush()
        # wait for the process to actually exit: a fixed sleep races slow
        # world saves, and the reboot then hits the held world lock
        try:
            server_proc.wait(timeout=120)
        except subprocess.TimeoutExpired:
            record('first-server-shutdown', False, 'server did not exit within 120s of stop')
            return finish(work, args.keep, args.out)

        # install packs into the generated world — the world directory name
        # is the configured level-name, not a constant
        level_match = re.search(r'^level-name=(.*)$', open(props).read(), flags=re.M)
        level_name = level_match.group(1).strip() if level_match else 'Bedrock level'
        world = os.path.join(bds, 'worlds', level_name)
        install_packs(mcaddon, world)
        record('packs-installed',
               os.path.isfile(os.path.join(world, 'behavior_packs', 'be2e_bp', 'entities', 'voidite_titan.json'))
               and os.path.isfile(os.path.join(world, 'world_behavior_packs.json')), world)

        # --- phase 3: boot with the addon and assert load + behavior ---
        os.remove(log_path)
        server_proc = boot_bds(bds, log_path)
        booted = bds_wait_log(log_path, 'Server started', timeout=90)
        record('bds-addon-boot', booted, 'boot with addon installed')
        if not booted:
            return finish(work, args.keep, args.out)
        log = open(log_path, errors='replace').read()
        in_stack = modname in log and 'behavior_packs/be2e_bp' in log
        record('pack-in-stack', in_stack, 'pack stack entry')
        addon_errors = [line for line in log.splitlines()
                        if 'ERROR' in line and 'allow list' not in line
                        and (modid in line or 'be2e_bp' in line)]
        record('zero-addon-load-errors', not addon_errors, '; '.join(addon_errors)[:400])

        console_checks = [
            ('tickingarea add -4 0 -4 4 0 4 e2e' + modid[4:], 'Added ticking area', 'tickingarea'),
            ('summon ' + modid + ':voidite_titan 0 80 0', 'Object successfully summoned', 'summon-custom-entity'),
            ('setblock 5 80 0 ' + modid + ':voidite_ore', 'Block placed', 'place-custom-block'),
            ('testfor @e[type=' + modid + ':voidite_titan]', 'Found entity.' + modid + ':voidite_titan', 'entity-persists-queryable'),
        ]
        pos_before = len(open(log_path, errors='replace').read())
        for command, needle, name in console_checks:
            # fresh-world ticking areas force chunk generation that starves
            # command processing, and world-dependent commands (summon, testfor)
            # fail transiently while their chunks generate — retry within a
            # generous window instead of treating the first transient failure
            # as final
            deadline = time.time() + 90
            ok = False
            while time.time() < deadline and not ok:
                server_proc.stdin.write((command + '\n').encode())
                server_proc.stdin.flush()
                ok = bds_wait_log_tail(log_path, pos_before, needle, timeout=15)
            pos_before = len(open(log_path, errors='replace').read())
            record(name, ok, command + ' -> ' + needle)

        # negative controls: bogus identifiers must fail — proves the oracles
        # above are non-vacuous (the engine genuinely resolves our identifiers)
        pos_before = len(open(log_path, errors='replace').read())
        server_proc.stdin.write(('summon ' + modid + ':nonexistent_thing 0 80 0\n').encode())
        server_proc.stdin.flush()
        ok = bds_wait_log_tail(log_path, pos_before, 'Syntax error', timeout=75)
        record('negative-summon-rejected', ok, 'bogus entity must be a syntax error')
        pos_before = len(open(log_path, errors='replace').read())
        server_proc.stdin.write(('setblock 6 80 0 ' + modid + ':nonexistent_block\n').encode())
        server_proc.stdin.flush()
        ok = bds_wait_log_tail(log_path, pos_before, 'Syntax error', timeout=75)
        record('negative-setblock-rejected', ok, 'bogus block must be a syntax error')

        # --- component-level behavioral proofs ---
        # type_family: the entity JSON declares family ["monster","bedrocke2e"];
        # a family-selector query only resolves when that component genuinely
        # loaded, so this is behavioral evidence beyond mere entity existence
        pos_before = len(open(log_path, errors='replace').read())
        ok = False
        deadline = time.time() + 90
        while time.time() < deadline and not ok:
            server_proc.stdin.write(('testfor @e[family=bedrocke2e]\n').encode())
            server_proc.stdin.flush()
            ok = bds_wait_log_tail(log_path, pos_before, 'entity.' + modid + ':voidite_titan', timeout=15)
            pos_before = len(open(log_path, errors='replace').read()) if not ok else pos_before
        record('family-component-resolves', ok, 'testfor @e[family=bedrocke2e] must find the titan')

        # health component: the titan declares value/max 200 where the engine
        # default for a bare custom entity is far lower; surviving 199 damage
        # is only possible because the component loaded behaviorally
        # vacuity guard: a syntactically wrong damage command would leave the
        # titan trivially alive, so the syntax-error absence is part of the proof
        pos_before = len(open(log_path, errors='replace').read())
        server_proc.stdin.write(('damage @e[type=' + modid + ':voidite_titan] 199 entity_attack\n').encode())
        server_proc.stdin.flush()
        time.sleep(3)
        damage_tail = open(log_path, errors='replace').read()[pos_before:]
        record('damage-command-accepted', 'Syntax error' not in damage_tail and 'Unknown command' not in damage_tail,
               damage_tail.strip().replace('\n', ' | ')[:200])
        pos_before = len(open(log_path, errors='replace').read())
        ok = False
        deadline = time.time() + 60
        while time.time() < deadline and not ok:
            server_proc.stdin.write(('testfor @e[type=' + modid + ':voidite_titan]\n').encode())
            server_proc.stdin.flush()
            ok = bds_wait_log_tail(log_path, pos_before, 'Found entity.' + modid + ':voidite_titan', timeout=15)
            pos_before = len(open(log_path, errors='replace').read()) if not ok else pos_before
        record('health-component-survives-199', ok,
               'titan must survive 199 damage (impossible without the 200-health component)')

        # item resolution: the custom item has no in-world proof so far (no
        # player exists to /give). replaceitem into a chest resolves the
        # identifier through the same engine path, and the negative control
        # proves the oracle non-vacuous
        pos_before = len(open(log_path, errors='replace').read())
        ok = False
        deadline = time.time() + 90
        while time.time() < deadline and not ok:
            for cmd in ('setblock 7 80 0 minecraft:chest',
                        'replaceitem block 7 80 0 slot.container 0 ' + modid + ':voidite_shard'):
                server_proc.stdin.write((cmd + '\n').encode())
                server_proc.stdin.flush()
            ok = bds_wait_log_tail(log_path, pos_before, 'Replaced', timeout=15)
            pos_before = len(open(log_path, errors='replace').read()) if not ok else pos_before
        record('item-resolution-chest', ok, 'custom item must replaceitem into a chest slot')
        pos_before = len(open(log_path, errors='replace').read())
        server_proc.stdin.write(('replaceitem block 7 80 0 slot.container 1 ' + modid + ':nonexistent_item\n').encode())
        server_proc.stdin.flush()
        ok = bds_wait_log_tail(log_path, pos_before, 'Syntax error', timeout=75)
        record('negative-item-rejected', ok, 'bogus item must be a syntax error')
    finally:
        if server_proc and server_proc.poll() is None:
            try:
                server_proc.stdin.write(b'stop\n')
                server_proc.stdin.flush()
                time.sleep(4)
            except Exception:
                pass
        if server_proc and server_proc.poll() is None:
            server_proc.terminate()
    return finish(work, args.keep, args.out)


def bds_wait_log_tail(log_path, pos, needle, timeout=20):
    end = time.time() + timeout
    while time.time() < end:
        if os.path.exists(log_path):
            if needle in open(log_path, errors='replace').read()[pos:]:
                return True
        time.sleep(0.5)
    return False


def boot_bds(bds, log_path):
    # direct stdin pipe: no fifo, no tail — the server reads console commands
    # from stdin, so write them straight into the process pipe
    log = open(log_path, 'wb')
    server = subprocess.Popen(['./bedrock_server'], cwd=bds, stdin=subprocess.PIPE,
                              stdout=log, stderr=subprocess.STDOUT)
    return server


def install_packs(mcaddon, world):
    zf = zipfile.ZipFile(mcaddon)
    for inner in zf.namelist():
        iz = zipfile.ZipFile(io.BytesIO(zf.read(inner)))
        manifest = json.loads(iz.read('manifest.json'))
        uuid = manifest['header']['uuid']
        version = manifest['header']['version']
        kind = 'behavior_packs' if 'behaviourpack' in inner else 'resource_packs'  # inner pack names end with _behaviourpack/_resourcepack
        dest = os.path.join(world, kind, 'be2e_' + ('bp' if kind == 'behavior_packs' else 'rp'))
        os.makedirs(dest, exist_ok=True)
        for name in iz.namelist():
            if name.endswith('/'):
                continue
            path = os.path.join(dest, name)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, 'wb') as out:
                out.write(iz.read(name))
        reg = 'world_behavior_packs.json' if kind == 'behavior_packs' else 'world_resource_packs.json'
        reg_path = os.path.join(world, reg)
        existing = json.load(open(reg_path)) if os.path.exists(reg_path) else []
        if not any(e.get('pack_id') == uuid for e in existing):
            existing.append({'pack_id': uuid, 'version': version})
        json.dump(existing, open(reg_path, 'w'), indent=2)


def finish(work, keep, out_dir=None):
    total = len(results)
    passed = total - len(failures)
    print(f'bedrock-e2e: {passed}/{total} checks passed', flush=True)
    out = os.path.join(work, 'bedrock-e2e-results.json')
    with open(out, 'w') as handle:
        json.dump({'results': results, 'passed': passed, 'total': total}, handle, indent=2)
    print('results: ' + out, flush=True)
    if out_dir:
        os.makedirs(out_dir, exist_ok=True)
        for name in ('bedrock-e2e-results.json', 'bds-console.log', 'bedrocke2e.mcaddon'):
            src = os.path.join(work, name)
            if os.path.isfile(src):
                shutil.copy2(src, os.path.join(out_dir, name))
        print('evidence: ' + out_dir, flush=True)
    if not keep and not failures:
        shutil.rmtree(work, ignore_errors=True)
    return 0 if not failures else 1




if __name__ == '__main__':
    sys.exit(main())
