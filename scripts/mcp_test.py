#!/usr/bin/env python3
"""
MCreatorMCP JSON-RPC test harness.

Usage:
    python3 scripts/mcp_test.py list          # tools/list validation (count, dupes, schema sanity)
    python3 scripts/mcp_test.py matrix        # call every advertised tool once, record results
    python3 scripts/mcp_test.py call NAME '{"arg": "val"}'   # call one tool
    python3 scripts/mcp_test.py resources     # resources/list + resources/read smoke test

Environment:
    MCP_URL   plugin endpoint (default http://localhost:5175/mcp)
    MCP_OUT   results file    (default /tmp/mcp_matrix_results.json)
    MCP_PROBE_DIR  parent for the isolated disposable matrix workspace
                   (default: a fresh /tmp/mcp_matrix_probe_* directory)

Matrix behavior:
    The matrix creates a unique workspace per run, exercises every advertised
    tool once with deterministic low-risk fixtures, restores the previously open
    workspace, and records per-tool statuses for exact regression comparisons.
"""

import json
import os
import sys
import urllib.request
import urllib.error
import tempfile
import uuid

MCP_URL = os.environ.get("MCP_URL", "http://localhost:5175/mcp")
OUT = os.environ.get("MCP_OUT", "/tmp/mcp_matrix_results.json")
PROBE_ROOT = os.environ.get("MCP_PROBE_DIR") or tempfile.mkdtemp(prefix="mcp_matrix_probe_")
MATRIX_WORKSPACE = os.path.join(PROBE_ROOT, "matrix_workspace_" + uuid.uuid4().hex[:8])
_id = [0]


def rpc(method, params=None, timeout=120):
    _id[0] += 1
    payload = {"jsonrpc": "2.0", "method": method, "id": _id[0]}
    if params is not None:
        payload["params"] = params
    req = urllib.request.Request(
        MCP_URL, data=json.dumps(payload).encode(),
        headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode())


def call_tool(name, arguments, timeout=120, text_limit=2000):
    res = rpc("tools/call", {"name": name, "arguments": arguments}, timeout=timeout)
    if "error" in res:
        return {"status": "rpc_error", "detail": res["error"]}
    result = res.get("result", {})
    text = ""
    for c in result.get("content", []):
        if c.get("type") == "text":
            text += c.get("text", "")
    if text_limit is not None:
        text = text[:text_limit]
    return {"status": "error" if result.get("isError") else "ok",
            "text": text}


def init():
    rpc("initialize", {"protocolVersion": "2025-06-18", "capabilities": {},
                       "clientInfo": {"name": "mcp-test", "version": "1.0"}})
    try:
        rpc("notifications/initialized")
    except Exception:
        pass


def list_tools():
    res = rpc("tools/list")
    return res["result"]["tools"]


def default_args(tool):
    """Synthesize arguments from the tool's required string properties."""
    schema = tool.get("inputSchema") or {}
    args = {}
    req = schema.get("required", [])
    props = schema.get("properties", {})
    for key in req:
        t = props.get(key, {}).get("type", "string")
        if t == "string":
            args[key] = synth_string(key, tool.get("name", "probe"))
        elif t in ("integer", "number"):
            args[key] = 0
        elif t == "boolean":
            args[key] = False
        elif t == "object":
            args[key] = {}
        elif t == "array":
            args[key] = []
    return args


import re as _re

def synth_string(key, seed="probe"):
    k = key.lower()
    if "name" in k:
        return "mp_" + _re.sub(r"[^a-z0-9]+", "_", seed.lower())[:24]
    if "elementtype" in k or k == "type":
        return "block"
    if "path" in k or "folder" in k:
        return PROBE_ROOT
    if "url" in k:
        return "http://localhost:1/invalid"
    if "xml" in k:
        return '<xml xmlns="https://developers.google.com/blockly/xml"></xml>'
    if "prompt" in k:
        return "test texture"
    if "command" in k:
        return "help"
    if "task" in k:
        return "tasks"
    if "version" in k:
        return "1.0"
    if "content" in k or "json" in k:
        return "{}"
    if "query" in k:
        return "mp_probe"
    return "mp_" + _re.sub(r"[^a-z0-9]+", "_", seed.lower())[:24]


# Tools that must not be invoked generically in the matrix, with reason.
SKIP = {
    "switchGenerator": "switches generator mid-run; covered separately",
    "stopMCreator": "launcher-only tool; not on plugin endpoint",
    "generateTextureFromPrompt": "needs external image API; schema/error path probed separately",
    "publishToModrinth": "outward-facing publish action; network-dependent and must never upload probe content",
    "publishToCurseForge": "outward-facing publish action; network-dependent and must never upload probe content",
}




# ---- Expanded deterministic matrix fixtures ----
#
# The expanded matrix seeds real low-risk fixtures into the isolated probe
# workspace before exercising tools, then routes fixture-dependent tools to
# positive-path arguments through OVERRIDES. Tools that stay negative either
# probe intentional negative paths (openWorkspace missing path), need a running
# game server (verify*/executeServerCommand/runTestScenario/runCIBuild), are
# environment-unsupported (deployToGameFolder), or are listed in SKIP.

FIXTURE_PNG_B64 = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAYAAAAf8/9hAAAAGUlEQVR4nGP4z8DwnxLMMGrAqAGjBgwXAwAwxP4QHCfkAAAAAABJRU5ErkJggg=="


def tiny_wav_path():
    import struct
    path = os.path.join(PROBE_ROOT, "mp_fixture.wav")
    if not os.path.exists(path):
        rate = 8000
        samples = int(rate * 0.25)
        frames = b"".join(struct.pack("<h", int(12000 * ((i % 40) / 40.0 - 0.5))) for i in range(samples))
        with open(path, "wb") as f:
            f.write(b"RIFF" + struct.pack("<I", 36 + len(frames)) + b"WAVEfmt " +
                    struct.pack("<IHHIIHH", 16, 1, 1, rate, rate * 2, 2, 16) +
                    b"data" + struct.pack("<I", len(frames)) + frames)
    return path


def tiny_obj_path():
    path = os.path.join(PROBE_ROOT, "mp_fixture.obj")
    if not os.path.exists(path):
        with open(path, "w") as f:
            f.write("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nv 0 0 1\nv 1 0 1\nv 1 1 1\nv 0 1 1\n"
                    "f 1 2 3 4\nf 5 6 7 8\nf 1 2 6 5\nf 3 4 8 7\nf 1 4 8 5\nf 2 3 7 6\n")
    return path


def tiny_bbmodel_path():
    path = os.path.join(PROBE_ROOT, "mp_fixture.bbmodel")
    if not os.path.exists(path):
        model = {"meta": {"format_version": "4.5", "model_format": "java block"},
                 "name": "mp_fixture", "resolution": {"width": 16, "height": 16},
                 "elements": [{"name": "cube", "from": [0, 0, 0], "to": [16, 16, 16],
                               "faces": {f: {"uv": [0, 0, 16, 16], "texture": 0}
                                         for f in ["north", "south", "east", "west", "up", "down"]}}],
                 "textures": [], "outliner": []}
        with open(path, "w") as f:
            json.dump(model, f)
    return path


def tiny_animation_path():
    path = os.path.join(PROBE_ROOT, "mp_fixture_animation.java")
    if not os.path.exists(path):
        with open(path, "w") as f:
            f.write("public class mp_fixture_animation {\n"
                    "\tpublic static final Object ANIMATION = AnimationDefinition.Builder.withLength(1.0F)\n"
                    "\t\t.addAnimation(\"bone\", new AnimationChannel(AnimationChannel.Targets.ROTATION,\n"
                    "\t\t\tnew Keyframe(0.0F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 0.0F), AnimationChannel.Interpolations.LINEAR)))\n"
                    "\t\t.build();\n"
                    "}\n")
    return path


# Seeding plan: (tool, args) pairs executed in order before the tool sweep.
# Destructive consumers get dedicated sacrificial fixtures so ordering within
# the sweep never matters.
def fixture_seed_calls():
    block = {"texture": "minecraft:block/stone"}
    return [
        ("createElementFolder", {"folderName": "mpfolder"}),
        ("createBlock", {"elementName": "MpFixtureBlock"}),
        ("createBlock", {"elementName": "MpDeleteBlock"}),
        ("createBlock", {"elementName": "MpRenameBlock"}),
        ("createBlock", {"elementName": "MpMoveBlock"}),
        ("createBlock", {"elementName": "MpCloneSource"}),
        ("createBlock", {"elementName": "MpRenameBatch"}),
        ("createLivingentity", {"elementName": "MpFixtureEntity"}),
        # exercise updateElementProperties during seeding with more realistic entity
        # values; the stock default entity already survives summoning (verified
        # in-world), so these are realism/coverage improvements, not a requirement
        ("updateElementProperties", {"elementName": "MpFixtureEntity",
                                     "properties": {"mobCreatureType": "CREATURE", "boundingBoxScale": 1.0}}),
        ("createProcedure", {"elementName": "MpFixtureProcedure", "xml": '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field></block></xml>'}),
        ("createProcedure", {"elementName": "MpDeleteProcedure", "xml": '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field></block></xml>'}),
        ("createProcedure", {"elementName": "MpAttachProcedure", "xml": '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field></block></xml>'}),
        ("createVariable", {"variableName": "mpfixturevar", "variableType": "number", "scope": "global", "defaultValue": 0}),
        ("createVariable", {"variableName": "mpdeletevar", "variableType": "number", "scope": "global", "defaultValue": 0}),
        ("createTag", {"tagType": "BLOCKS", "tagName": "mpfixturetag"}),
        ("createTag", {"tagType": "ITEMS", "tagName": "mpdeletetag"}),
        ("importTexture", {"textureName": "mpfixturetexture", "textureType": "BLOCK", "sourcePath": FIXTURE_PNG_B64}),
        ("importTexture", {"textureName": "mpdeletetexture", "textureType": "BLOCK", "sourcePath": FIXTURE_PNG_B64}),
        ("createSoundEvent", {"soundName": "mpfixturesound", "audioFile": tiny_wav_path(), "category": "master"}),
        ("createRecipe", {"elementName": "MpFixtureRecipe"}),
        # a default empty achievement serializes its icon as {"id": "minecraft:"}, which
        # crashes dedicated-server registry loading at boot; the create tool silently
        # ignores property args, so seed valid values via a follow-up update
        ("createAchievement", {"elementName": "MpFixtureAchievement"}),
        ("updateElementProperties", {"elementName": "MpFixtureAchievement",
                                     "properties": {"achievementIcon": "minecraft:diamond",
                                                    "achievementName": "Matrix Fixture",
                                                    "achievementDescription": "matrix fixture"}}),
        ("createLoottable", {"elementName": "MpFixtureLoottable"}),
        ("createCreativeTab", {"tabName": "MpFixtureTab"}),
        ("createCustomJava", {"className": "MpFixtureJava"}),
        ("convertModel", {"sourcePath": tiny_obj_path(), "modelName": "mpfixturemodel"}),
        ("convertModel", {"sourcePath": tiny_obj_path(), "modelName": "mpbindmodel"}),
        ("importAnimation", {"sourcePath": tiny_animation_path()}),
    ]


def seed_matrix_fixtures():
    results = []
    for name, args in fixture_seed_calls():
        try:
            r = call_tool(name, args, timeout=180)
        except Exception as e:
            r = {"status": "exception", "detail": str(e)}
        results.append({"tool": name, "args": {k: (str(v)[:80] if isinstance(v, str) else v) for k, v in args.items()},
                        "status": r.get("status"), "text": (r.get("text") or r.get("detail") or "")[:300]})
    # run/logs fixture so log-reading tools have deterministic positive input.
    try:
        runlogs = os.path.join(MATRIX_WORKSPACE, "run", "logs")
        os.makedirs(runlogs, exist_ok=True)
        with open(os.path.join(runlogs, "latest.log"), "w") as f:
            f.write("[12:00:00] [main/INFO]: matrix fixture log line\n")
    except Exception:
        pass
    try:
        r = call_tool("createBackup", {"backupName": "mpfixturebackup"}, timeout=180)
        results.append({"tool": "createBackup", "args": {"backupName": "mpfixturebackup"},
                        "status": r.get("status"), "text": (r.get("text") or r.get("detail") or "")[:300]})
    except Exception as e:
        results.append({"tool": "createBackup", "args": {}, "status": "exception", "text": str(e)[:300]})
    # Workspace zip fixture for importWorkspace: zip the probe .mcreator file.
    try:
        import zipfile as _zf
        mcfiles = [f for f in os.listdir(MATRIX_WORKSPACE) if f.endswith(".mcreator")]
        zpath = os.path.join(PROBE_ROOT, "mp_workspace_seed.zip")
        if mcfiles:
            with _zf.ZipFile(zpath, "w") as z:
                z.write(os.path.join(MATRIX_WORKSPACE, mcfiles[0]), mcfiles[0])
        results.append({"tool": "(seed zip)", "args": {}, "status": "ok" if mcfiles else "error",
                        "text": "workspace zip fixture " + (mcfiles[0] if mcfiles else "missing")})
    except Exception as e:
        results.append({"tool": "(seed zip)", "args": {}, "status": "exception", "text": str(e)[:300]})
    # Element export fixture for importElement.
    export_path = os.path.join(PROBE_ROOT, "mp_fixture_element_export.zip")
    try:
        r = call_tool("exportElement", {"elementName": "MpFixtureBlock", "outputPath": export_path}, timeout=120)
        results.append({"tool": "exportElement", "args": {"elementName": "MpFixtureBlock"},
                        "status": r.get("status"), "text": (r.get("text") or r.get("detail") or "")[:300]})
    except Exception as e:
        results.append({"tool": "exportElement", "args": {}, "status": "exception", "text": str(e)[:300]})
    return results


def positive_overrides():
    """Positive-path argument overrides keyed by tool name."""
    proc_xml = '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field></block></xml>'
    return {
        "getElementProperties": {"elementName": "MpFixtureBlock"},
        "validateElement": {"elementName": "MpFixtureBlock"},
        "deleteElement": {"elementName": "MpDeleteBlock"},
        "updateElementProperties": {"elementName": "MpFixtureBlock", "properties": {"description": "matrix fixture"}},
        "renameElement": {"elementName": "MpRenameBlock", "newName": "MpRenamedBlock"},
        "moveElement": {"elementName": "MpMoveBlock", "folderPath": "~/mpfolder"},
        "moveElementsToFolder": {"elementNames": ["MpFixtureBlock"], "folderPath": "~/mpfolder"},
        "cloneElement": {"sourceElementName": "MpCloneSource", "newElementName": "MpClonedBlock"},
        "cloneElements": {"mappings": {"MpCloneSource": "MpCloneBatchCopy"}},
        "renameElements": {"mappings": {"MpRenameBatch": "MpRenameBatchDone"}},
        "getEventProcedures": {"elementName": "MpFixtureBlock"},
        "updateEventProcedure": {"elementName": "MpFixtureBlock", "eventType": "onBlockAdded",
                                 "procedureName": "MpFixtureProcedure"},
        "registerEventListener": {"elementName": "MpFixtureBlock", "eventType": "onBlockAdded",
                                  "actionDefinition": "MpFixtureProcedure"},
        "applyProcedureTemplate": {"elementName": "MpFixtureBlock", "eventType": "onBlockAdded",
                                   "templateName": "basic_item", "procedureName": "MpTemplateProcedure"},
        "createProcedureAndAttach": {"elementName": "MpFixtureBlock", "eventType": "onBlockAdded",
                                     "procedureName": "MpAttachedProcedure", "xml": proc_xml},
        "addAIGoal": {"elementName": "MpFixtureEntity"},
        "importTexture": {"textureName": "mpimportedtexture", "textureType": "BLOCK", "sourcePath": FIXTURE_PNG_B64},
        "deleteTexture": {"textureName": "mpdeletetexture", "textureType": "BLOCK"},
        "processTexture": {"textureName": "mpfixturetexture", "textureType": "BLOCK",
                           "operations": {"resize": {"width": 16, "height": 16}}},
        "generateMcmeta": {"textureName": "mpfixturetexture", "textureType": "BLOCK", "frames": 2, "frameTime": 2},
        "createTag": {"tagType": "BLOCKS", "tagName": "mpcreatedtag"},
        "updateTag": {"tagType": "BLOCKS", "tagName": "mpfixturetag",
                      "entries": {"mpmatrix:mpfixtureblock": True}},
        "deleteTag": {"tagType": "ITEMS", "tagName": "mpdeletetag"},
        "createVariable": {"variableName": "mpcreatedvar", "variableType": "number", "scope": "global", "defaultValue": 0},
        "updateVariable": {"variableName": "mpfixturevar", "defaultValue": 1},
        "deleteVariable": {"variableName": "mpdeletevar"},
        "updateProcedure": {"elementName": "MpFixtureProcedure", "xml": proc_xml},
        "deleteProcedure": {"elementName": "MpDeleteProcedure"},
        "editRecipe": {"elementName": "MpFixtureRecipe", "properties": {"group": "mpfixture"}},
        "editAdvancement": {"elementName": "MpFixtureAchievement", "properties": {"description": "matrix fixture"}},
        "editLootTable": {"elementName": "MpFixtureLoottable", "properties": {"type": "block"}},
        "importAnimation": {"sourcePath": tiny_animation_path(), "overwrite": "true"},
        "deleteAnimation": {"animationName": "Animationsmp_fixture_animation"},
        "deleteModel": {"modelName": "mpfixturemodel.json"},
        "getAssetMetadata": {"assetName": "mpfixturetexture", "assetType": "texture"},
        "exportWorkspace": {"outputPath": os.path.join(PROBE_ROOT, "mp_workspace_export.zip"), "includeRunDir": "false"},
        "exportModrinth": {"outputPath": os.path.join(PROBE_ROOT, "mp_modrinth_export.mrpack")},
        "restoreBackup": {"backupName": "mpfixturebackup"},
        "editServerProperties": {"properties": {"difficulty": "easy", "max-players": "10"}},
        "updateCreativeTabs": {"tabName": "MpFixtureTab", "elementNames": ["MpFixtureBlock"]},
        "importElement": {"inputPath": os.path.join(PROBE_ROOT, "mp_fixture_element_export.zip"),
                          "newName": "MpImportedBlock"},
        "importWorkspace": {"zipPath": os.path.join(PROBE_ROOT, "mp_workspace_seed.zip"), "targetFolder": os.path.join(PROBE_ROOT, "imported_workspace_probe")},
        "editCustomJava": {"className": "MpFixtureJava", "code": "// matrix fixture edit\n"},
        "exportElement": {"elementName": "MpCloneSource", "outputPath": os.path.join(PROBE_ROOT, "mp_exportelement_out.zip")},
        "convertModel": {"sourcePath": tiny_obj_path(), "modelName": "mpconvertedmodel"},
        "convertBlockbenchModel": {"sourcePath": tiny_bbmodel_path(), "modelName": "mpconvertedbbmodel"},
        "createSoundEvent": {"soundName": "mpmatrixsound", "audioFile": tiny_wav_path(), "category": "master"},
        "bindCustomModel": {"elementName": "MpCloneSource", "modelName": "mpbindmodel", "modelType": "json"},
        "compareElementVersions": {"elementName": "MpFixtureBlock", "version1": "current", "version2": "current"},
        "enableModAPI": {"apiId": "mcreator_link"},
        "createRecipeChain": {"recipeName": "MpChain", "recipes": [{"output": "minecraft:stick", "inputs": ["minecraft:oak_planks"], "recipeType": "crafting"}]},
        "createModWithTemplate": {"templateName": "basic_item", "modName": "MpTemplateMod", "modId": "mptemplatemod"},
        # buildWorkspace runs earlier in the sweep and the harness waits for the jar,
        # so deployment can exercise its real positive path into a scratch game folder
        "deployToGameFolder": {"editionType": "java", "gameFolderPath": os.path.join(PROBE_ROOT, "mp_game_folder")},
        # without this the matrix probe boots an entire game server before timing out,
        # making the recorded status depend on boot timing; the validation error is
        # fast and deterministic, and positive coverage lives in matrix-deep
        "verifyInWorld": {"commands": ["say probe"], "postJoinCommands": ["say probe"],
                          "includeClientScreenshot": "false", "joinServer": "false"},
        # a 1-second timeout fails in ~3s with the same error the unoverridden probe
        # records only after the full default boot timeout, removing the last
        # boot-timing-dependent status from the parity sweep; positive coverage
        # (real client boot, video oracle) lives in matrix-deep
        "verifyClientInGame": {"timeoutSeconds": "1", "recordVideo": "false"},
    }


def cmd_list():
    tools = list_tools()
    names = [t["name"] for t in tools]
    dupes = sorted(n for n in set(names) if names.count(n) > 1)
    bad = [t["name"] for t in tools
           if not t.get("name") or not t.get("description")
           or not isinstance(t.get("inputSchema"), dict)
           or t["inputSchema"].get("type") != "object"]
    print(f"tool count: {len(tools)}")
    print(f"duplicate names: {dupes or 'none'}")
    print(f"malformed tools: {bad or 'none'}")
    return 0 if not dupes and not bad else 1


def cmd_resources():
    init()
    res = rpc("resources/list")
    resources = res.get("result", {}).get("resources", [])
    print(f"resources: {[r.get('uri') for r in resources]}")
    for r in resources:
        try:
            out = rpc("resources/read", {"uri": r["uri"]})
            ok = "result" in out
            print(f"  read {r['uri']}: {'ok' if ok else out}")
        except Exception as e:
            print(f"  read {r['uri']}: FAIL {e}")
    return 0


def wait_for_plugin(timeout=120):
    import time
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            if len(list_tools()) > 3:
                return True
        except Exception:
            pass
        time.sleep(2)
    return False


def current_workspace_folder():
    try:
        r = call_tool("getWorkspaceInfo", {}, text_limit=None)
        text = r.get("text", "")
        if r.get("status") == "ok" and "{" in text:
            return json.loads(text[text.index("{"):]).get("workspaceFolder")
    except Exception:
        pass
    return None


def wait_for_file(path, timeout=240):
    import time
    deadline = time.time() + timeout
    while time.time() < deadline:
        if os.path.exists(path):
            return True
        time.sleep(2)
    return False


def wait_for_workspace(workspace_folder, timeout=180):
    import time
    expected = os.path.abspath(workspace_folder)
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            if current_workspace_folder() == expected:
                return True
        except Exception:
            pass
        time.sleep(2)
    return False


def prepare_isolated_workspace():
    workspace = MATRIX_WORKSPACE
    if os.path.exists(workspace):
        return "refusing to reuse existing matrix workspace: " + workspace
    try:
        r = call_tool("createWorkspace", {
            "workspacePath": workspace,
            "modid": "mpmatrix",
            "modName": "MCP Matrix Probe",
            "openWorkspace": "true",
        })
    except Exception as e:
        r = {"status": "exception", "detail": str(e)}
    if not wait_for_workspace(workspace):
        return "could not open isolated matrix workspace: " + (r.get("text") or r.get("detail", ""))
    setup_info = os.path.join(workspace, ".mcreator", "setupInfo")
    if not wait_for_file(setup_info, timeout=300):
        return "generator setup did not complete in isolated matrix workspace"
    fixture_dir = os.path.join(workspace, "src", "main", "resources", "data", "mpmatrix", "function")
    os.makedirs(fixture_dir, exist_ok=True)
    with open(os.path.join(fixture_dir, "mp_fixture.mcfunction"), "w") as f:
        f.write("say matrix fixture\n")
    return None


def restore_workspace(workspace_folder):
    if not workspace_folder:
        return False
    try:
        call_tool("openWorkspace", {"workspacePath": workspace_folder})
    except Exception:
        pass
    return wait_for_workspace(workspace_folder)


def cmd_matrix():
    init()
    original_workspace = current_workspace_folder()
    setup_error = prepare_isolated_workspace()
    if setup_error:
        print("ERROR matrix setup:", setup_error)
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
        return 1
    seeding = seed_matrix_fixtures()
    seed_ok = sum(1 for x in seeding if x["status"] == "ok")
    print(f"fixture seeding: {seed_ok}/{len(seeding)} ok")
    if seed_ok != len(seeding):
        print("ERROR matrix setup: fixture seeding incomplete; refusing to run a degraded matrix")
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
        return 1
    with open(OUT + ".seeding", "w") as f:
        json.dump(seeding, f, indent=2)
    overrides = positive_overrides()
    tools = list_tools()
    results = {}
    try:
        for tool in tools:
            name = tool["name"]
            if name in SKIP:
                results[name] = {"status": "skipped", "detail": SKIP[name]}
                print(f"SKIP {name}: {SKIP[name]}")
                continue
            args = dict(default_args(tool))
            if name in overrides:
                args = dict(overrides[name])
            if name == "createWorkspace":
                args["openWorkspace"] = "false"
                args["workspacePath"] = os.path.join(PROBE_ROOT, "created_workspace_probe")
            elif name == "openWorkspace":
                args["workspacePath"] = os.path.join(PROBE_ROOT, "missing_workspace_probe")
            try:
                # Composite lifecycle tools can legitimately regenerate dozens of
                # intentionally varied matrix elements before reaching a validation
                # failure. Give them enough time to return their real result instead
                # of turning a slow expected error into an RPC timeout exception.
                # verifyServerLoads/verifyClientLoads also use a 120-second internal
                # polling budget, so their RPC deadline must include response overhead.
                if name == "runCIBuild":
                    timeout = 420
                elif name in {"verifyServerLoads", "verifyClientLoads"}:
                    timeout = 150
                else:
                    timeout = 120
                r = call_tool(name, args, timeout=timeout)
            except Exception as e:
                r = {"status": "exception", "detail": str(e)}
            if name in {"openWorkspace", "createWorkspace"} and r.get("status") == "ok":
                if not wait_for_plugin():
                    r = {"status": "exception", "detail": "plugin did not return after workspace open"}
            if name == "buildWorkspace" and r.get("status") == "ok":
                jar = os.path.join(MATRIX_WORKSPACE, "build", "libs", "modid-1.0.jar")
                if not wait_for_file(jar):
                    r = {"status": "exception", "detail": "workspace build did not produce " + jar}
                else:
                    # content oracle: a jar that exists but silently dropped the seeded
                    # fixtures is a regression even when the build reports success
                    try:
                        import zipfile as _zf
                        names = [n.lower() for n in _zf.ZipFile(jar).namelist()]
                        missing = [m for m in ("mpfixtureblock", "mp_fixture.mcfunction")
                                   if not any(m in n for n in names)]
                        if missing:
                            r = {"status": "exception",
                                 "detail": "built jar is missing seeded fixture content: " + ",".join(missing)}
                        else:
                            r["jarEntries"] = len(names)
                    except Exception as je:
                        r = {"status": "exception", "detail": "built jar unreadable: " + str(je)}
            r["args"] = args
            results[name] = r
            line = r.get("text") or r.get("detail") or ""
            print(f"{r['status'].upper():9} {name}: {str(line)[:140]}")
    finally:
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
    with open(OUT, "w") as f:
        json.dump(results, f, indent=2)
    from collections import Counter
    print("\nsummary:", dict(Counter(v["status"] for v in results.values())))
    print("results written to", OUT)
    print("isolated probe workspace:", PROBE_ROOT)
    return 0


def deep_status(r, marker=None):
    """Deep-mode verdict: transport ok plus an optional content marker in the text."""
    if r.get("status") != "ok":
        return r
    if marker and marker not in (r.get("text") or ""):
        return {"status": "error", "text": (r.get("text") or "")[:300],
                "detail": "missing expected content marker: " + marker}
    return r


def assertion_verdicts(text):
    """Parse the verifyInWorld responses JSON and check non-vacuous content assertions.

    `execute if ...` probes are the only fail-closed server assertions: they print
    "Test passed" / "Test failed" in the command response, unlike `run say` tokens
    which echo in the command text regardless of outcome. Returns a list of
    (label, ok, detail) verdicts.
    """
    verdicts = []
    blob = None
    start = (text or "").find("{")
    if start >= 0:
        try:
            blob, _ = json.JSONDecoder().raw_decode(text[start:])
        except Exception:
            blob = None
    if not isinstance(blob, dict) or ("responses" not in blob and "postJoinResponses" not in blob):
        return [("response-json", False, "verifyInWorld text did not contain a parseable responses object")]
    responses = list(blob.get("responses") or []) + list(blob.get("postJoinResponses") or [])
    for entry in responses:
        if " -> " not in entry:
            continue
        command, _, response = entry.partition(" -> ")
        stripped = command.strip()
        if stripped.startswith("execute if ") or stripped.startswith("execute unless "):
            verdicts.append((stripped, "Test passed" in response,
                             "probe response: " + response.strip()[:120]))
        elif stripped.startswith("function "):
            verdicts.append((stripped, "unknown function" not in response.lower(),
                             "function response: " + response.strip()[:120]))
    return verdicts


def cmd_matrix_deep():
    """Positive-path verification of the server/client-dependent tools.

    These tools cannot join the parity matrix: each boots its own game server or
    client (minutes of runtime) and boot timing is inherently less deterministic
    than the fixture probes, which would break exact status parity. Deep mode
    runs them once serially in a controlled order in the isolated workspace and
    validates response content, not just error absence. It is run on demand
    (never concurrently with the parity matrix or in-world captures).
    """
    init()
    original_workspace = current_workspace_folder()
    setup_error = prepare_isolated_workspace()
    if setup_error:
        print("ERROR deep setup:", setup_error)
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
        return 1
    seeding = seed_matrix_fixtures()
    seed_ok = sum(1 for x in seeding if x["status"] == "ok")
    print(f"fixture seeding: {seed_ok}/{len(seeding)} ok")
    if seed_ok != len(seeding):
        print("ERROR deep setup: fixture seeding incomplete")
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
        return 1
    results = {}
    # random per-run password: the probe server binds RCON on all interfaces and a
    # password published in source would authenticate anyone who can reach it
    password = uuid.uuid4().hex
    try:
        # the server needs a compiled mod, so build first and wait for the jar
        r = call_tool("buildWorkspace", {}, timeout=120)
        results["buildWorkspace"] = r
        print(f"{r['status'].upper():9} buildWorkspace")
        jar = os.path.join(MATRIX_WORKSPACE, "build", "libs", "modid-1.0.jar")
        if not wait_for_file(jar, timeout=420):
            print("ERROR deep setup: workspace build did not produce", jar)
            return 1

        # 1. verifyInWorld: server boot + RCON command execution, no video.
        #    beyond transport success the commands assert that seeded fixture content
        #    actually works inside the booted server: the fixture block places and is
        #    detectable, the fixture entity type summons and is detectable, and the
        #    fixture mcfunction resolves. `execute if` probes print "Test passed"/
        #    "Test failed" — the only non-vacuous server-side oracle.
        #    the assertions must run post-join with a player online: entity data only
        #    loads in entity-ticking chunks, which require a nearby player — verified
        #    empirically that even a vanilla zombie summoned server-only cannot be
        #    found by @e probes (`execute if entity @e` fails for everything). the
        #    player spawns at world spawn, inside simulation distance of the 0,0 area.
        assertion_commands = [
            "forceload add 0 0",
            "setblock 0 100 0 mpmatrix:mp_fixture_block",
            "execute if block 0 100 0 mpmatrix:mp_fixture_block",
            "summon mpmatrix:mp_fixture_entity 1 100 0",
            "execute if entity @e[type=mpmatrix:mp_fixture_entity]",
            "function mpmatrix:mp_fixture",
            "kill @e[type=mpmatrix:mp_fixture_entity]",
            "setblock 0 100 0 air",
            "forceload remove 0 0",
        ]
        r = call_tool("verifyInWorld", {
            "commands": ["say matrix-deep-probe", "time set noon"],
            "postJoinCommands": assertion_commands,
            "joinServer": "true", "recordVideo": "false", "includeClientScreenshot": "true",
            # probe-scoped screenshot path: the shared default would replace any
            # earlier verification screenshot, even from a different workspace
            "outputPath": os.path.join(PROBE_ROOT, "deep_inworld_screenshot.png"),
            "timeoutSeconds": "240", "rconPassword": password, "scenarioName": "matrix_deep"}, timeout=420)
        r = deep_status(r, '"serverReady":true')
        if r.get("status") == "ok":
            verdicts = assertion_verdicts(r.get("text") or "")
            failed = [v for v in verdicts if not v[1]]
            if not verdicts:
                r = {"status": "error", "detail": "no assertion verdicts parseable from verifyInWorld responses",
                     "text": (r.get("text") or "")[:300]}
            elif failed:
                r = {"status": "error",
                     "detail": "in-world content assertions failed: " + "; ".join(f"{v[0]} ({v[2]})" for v in failed),
                     "text": (r.get("text") or "")[:4000]}
            else:
                r["assertions"] = [{"probe": v[0], "detail": v[2]} for v in verdicts]
        results["verifyInWorld"] = r
        print(f"{r['status'].upper():9} verifyInWorld: {(r.get('text') or r.get('detail') or '')[:120]}")

        # 2. runTestScenario: server boot + scenario commands + log check
        r = call_tool("runTestScenario", {
            "scenarioName": "matrix_deep_scenario",
            "commands": ["say matrix-deep-scenario", "time set day"],
            "timeoutSeconds": "240", "rconPassword": password}, timeout=300)
        results["runTestScenario"] = r
        print(f"{r['status'].upper():9} runTestScenario: {(r.get('text') or r.get('detail') or '')[:120]}")

        # 3. executeServerCommand: bracket a real server started through runServer;
        #    the command tool itself is the readiness probe, and 'stop' cleans up.
        #    runServer does not configure RCON itself (verifyInWorld/runTestScenario
        #    manage their own server.properties internally), so write the RCON
        #    settings into the workspace run properties before starting it.
        run_dir = os.path.join(MATRIX_WORKSPACE, "run")
        os.makedirs(run_dir, exist_ok=True)
        props_path = os.path.join(run_dir, "server.properties")
        props = ""
        if os.path.exists(props_path):
            with open(props_path) as pf:
                props = pf.read()
        for key, val in (("enable-rcon", "true"), ("rcon.port", "25575"), ("rcon.password", password)):
            if key + "=" in props:
                props = "\n".join((key + "=" + val) if line.startswith(key + "=") else line
                                   for line in props.split("\n"))
            else:
                props += ("\n" if props and not props.endswith("\n") else "") + key + "=" + val + "\n"
        with open(props_path, "w") as pf:
            pf.write(props)
        r0 = call_tool("runServer", {}, timeout=60)
        results["runServer"] = r0
        print(f"{r0['status'].upper():9} runServer: {(r0.get('text') or '')[:100]}")
        import time as _time
        deadline = _time.time() + 300
        ready = None
        while _time.time() < deadline:
            probe = call_tool("executeServerCommand",
                              {"command": "say matrix-deep-rcon", "rconPassword": password,
                               "rconPort": 25575, "timeoutSeconds": 10}, timeout=30)
            if probe.get("status") == "ok":
                ready = probe
                break
            _time.sleep(10)
        if ready is None:
            results["executeServerCommand"] = {"status": "error",
                "detail": "server did not accept RCON commands within 300s of runServer"}
        else:
            results["executeServerCommand"] = deep_status(ready, "Server response")
        print(f"{results['executeServerCommand']['status'].upper():9} executeServerCommand: "
              f"{(results['executeServerCommand'].get('text') or results['executeServerCommand'].get('detail') or '')[:120]}")
        call_tool("executeServerCommand", {"command": "stop", "rconPassword": password}, timeout=30)

        # 4. runCIBuild: full CI build + server boot verification
        r = call_tool("runCIBuild", {}, timeout=420)
        results["runCIBuild"] = r
        print(f"{r['status'].upper():9} runCIBuild: {(r.get('text') or r.get('detail') or '')[:120]}")

        # 5. verifyClientInGame: client boot verification
        # probe-scoped screenshot path: the shared default would replace any
        # earlier verification screenshot, even from a different workspace
        r = call_tool("verifyClientInGame", {
            "outputPath": os.path.join(PROBE_ROOT, "deep_client_screenshot.png")}, timeout=420)
        results["verifyClientInGame"] = r
        print(f"{r['status'].upper():9} verifyClientInGame: {(r.get('text') or r.get('detail') or '')[:120]}")
    finally:
        if original_workspace and not restore_workspace(original_workspace):
            print("WARNING: failed to restore original workspace:", original_workspace)
    # distinct default from the parity sweep: running both modes without MCP_OUT
    # must not replace the full parity report with the seven deep results
    out_path = os.environ.get("MCP_OUT", "/tmp/mcp_matrix_deep_results.json")
    with open(out_path, "w") as f:
        json.dump(results, f, indent=2)
    from collections import Counter
    print("\nsummary:", dict(Counter(v["status"] for v in results.values())))
    print("results written to", out_path)
    bad = [n for n, v in results.items() if v["status"] != "ok"]
    return 1 if bad else 0


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "list"
    if mode == "list":
        sys.exit(cmd_list())
    elif mode == "resources":
        sys.exit(cmd_resources())
    elif mode == "matrix":
        sys.exit(cmd_matrix())
    elif mode == "matrix-deep":
        sys.exit(cmd_matrix_deep())
    elif mode == "call":
        init()
        name = sys.argv[2]
        args = json.loads(sys.argv[3]) if len(sys.argv) > 3 else {}
        print(json.dumps(call_tool(name, args), indent=2))
    else:
        print(__doc__)
        sys.exit(2)
