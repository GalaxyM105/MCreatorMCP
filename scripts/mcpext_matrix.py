#!/usr/bin/env python3
"""Unified mcpext_* regression matrix.

Probes every mcpext_* extension tool in an isolated disposable probe workspace and
records per-tool statuses for baseline parity comparison, mirroring the legacy
endpoint matrix in scripts/mcp_test.py.

Usage:
    python3 scripts/mcpext_matrix.py run        # execute the sweep, write results
    python3 scripts/mcpext_matrix.py compare    # compare results against the baseline

Environment:
    MCPEXT_MATRIX_OUT      results path (default /tmp/mcpext-matrix-results.json)
    MCPEXT_MATRIX_BASELINE baseline path (default scripts/mcpext-matrix-baseline.json)
    MCPEXT_MATRIX_WS       probe workspace dir (default /tmp/mcpext_matrix_ws)
"""
import base64
import io
import json
import os
import struct
import sys
import time
import urllib.request
from pathlib import Path

OUT = os.environ.get("MCPEXT_MATRIX_OUT", "/tmp/mcpext-matrix-results.json")
BASELINE = os.environ.get("MCPEXT_MATRIX_BASELINE", str(Path(__file__).parent / "mcpext-matrix-baseline.json"))
WS_DIR = Path(os.environ.get("MCPEXT_MATRIX_WS", "/tmp/mcpext_matrix_ws"))
WS_FILE = WS_DIR / "mpmatrix.mcreator"
LEGACY = "http://localhost:5175/mcp"
BUILTIN = "http://localhost:3025/mcp"

results = {}
LOG = []


def rpc(name, args, port=3025, timeout=420):
    p = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": name, "arguments": args}}
    url = BUILTIN if port == 3025 else LEGACY
    try:
        env = json.load(urllib.request.urlopen(urllib.request.Request(
            url, data=json.dumps(p).encode(), headers={"Content-Type": "application/json"}), timeout=timeout))
    except Exception as e:
        return {"isError": True, "transportFailed": True,
                "text": f"transport error: {type(e).__name__}: {e}", "parsed": None}
    if "error" in env:
        return {"isError": True, "transportFailed": True,
                "text": f"envelope error: {json.dumps(env['error'])[:300]}", "parsed": None}
    if "result" not in env:
        return {"isError": True, "transportFailed": True,
                "text": "malformed reply: no result or error in envelope", "parsed": None}
    d = env["result"]
    text = "".join(c.get("text", "") for c in d.get("content", []))
    try:
        parsed = json.loads(text) if text.strip().startswith("{") else None
    except Exception:
        parsed = None
    return {"isError": bool(d.get("isError")), "transportFailed": False, "text": text, "parsed": parsed}


def probe(tool, args, expect="positive", note=None, timeout=420):
    """Run one tool probe. expect: positive=must succeed, negative=must fail, any=record only."""
    r = rpc(tool, args, timeout=timeout)
    if r["transportFailed"]:
        # a transport, envelope, or missing-result failure is never a valid probe outcome:
        # it must not satisfy a negative expectation nor pass a positive one
        status = "error"
    elif expect == "positive":
        status = "ok" if not r["isError"] else "error"
    elif expect == "negative":
        status = "ok" if r["isError"] else "error"
    else:
        status = "ok"
    key = tool
    suffix = 2
    while key in results:
        # a tool probed more than once must never overwrite an earlier probe's outcome
        key = "%s#%d" % (tool, suffix)
        suffix += 1
    results[key] = {"status": status, "isError": r["isError"], "text": r["text"][:400],
                    "expect": expect, **({"note": note} if note else {})}
    LOG.append({"tool": tool, "status": status, "expect": expect, "text": r["text"][:200]})
    print(("OK  " if status == "ok" else "FAIL"), tool, "-", r["text"][:110].replace("\n", " "), flush=True)
    return r


def skip(tool, reason):
    results[tool] = {"status": "skip", "expect": "skip", "note": reason}
    print("SKIP", tool, "-", reason, flush=True)


def png_b64(size, rgb):
    return png_b64_pair(size, size, rgb)


def png_b64_pair(w, h, rgb):
    from PIL import Image
    im = Image.new("RGBA", (w, h), rgb + (255,))
    b = io.BytesIO()
    im.save(b, "PNG")
    return base64.b64encode(b.getvalue()).decode()


def tiny_wav(path):
    rate = 8000
    samples = int(rate * 0.25)
    frames = b"".join(struct.pack("<h", int(12000 * ((i % 40) / 40.0 - 0.5))) for i in range(samples))
    with open(path, "wb") as f:
        f.write(b"RIFF" + struct.pack("<I", 36 + len(frames)) + b"WAVEfmt " +
                struct.pack("<IHHIIHH", 16, 1, 1, rate, rate * 2, 2, 16) +
                b"data" + struct.pack("<I", len(frames)) + frames)


def setup_workspace():
    import shutil
    raw = os.environ.get("MCPEXT_MATRIX_WS", "/tmp/mcpext_matrix_ws")
    resolved = os.path.realpath(raw) if raw.strip() else ""
    # compare against the resolved system temp root rather than the literal /tmp/ prefix:
    # on macOS /tmp resolves to /private/tmp, which a literal prefix check would reject
    tmp_root = os.path.realpath("/tmp")
    def same_path(a, b):
        # inode comparison first: string equality misses case aliases on case-insensitive
        # filesystems (macOS) and symlink aliases everywhere; fall back to resolved strings
        # only when either side does not exist yet
        try:
            return os.path.samefile(a, b)
        except OSError:
            return os.path.realpath(a) == os.path.realpath(b)

    dangerous = ("/", os.path.expanduser("~"), os.getcwd(), tmp_root, "/home", str(Path.home() / "repos"))
    if not raw.strip() or any(same_path(raw, d) for d in dangerous) \
            or not resolved.startswith(tmp_root.rstrip("/") + "/"):
        raise SystemExit("hard stop: refusing MCPEXT_MATRIX_WS %r - the probe workspace path must be a "
                         "non-empty dedicated directory beneath the system temp root because setup "
                         "recursively deletes it" % raw)
    if WS_DIR.exists():
        shutil.rmtree(WS_DIR)
    WS_DIR.mkdir(parents=True)
    for stale in ("/tmp/mcpext_matrix_mod.mrpack", "/tmp/mcpext_matrix_rp.zip", "/tmp/mcpext_matrix_bp.zip",
                  "/tmp/mcpext_matrix_addon.mcaddon", "/tmp/mcpext_matrix_ws.zip", "/tmp/mcpext_matrix_elem_export.json"):
        if os.path.exists(stale):
            os.remove(stale)
    r = rpc("createWorkspace", {"workspacePath": str(WS_DIR), "modid": "mpmatrix", "modName": "MP Matrix",
                                "openWorkspace": "true"}, port=5175, timeout=600)
    print("createWorkspace:", r["text"][:150], flush=True)
    if r["isError"]:
        raise SystemExit("hard stop: probe workspace creation failed (%s); restart MCreator fresh (no "
                         "workspace windows open) before running the matrix - an open IDE window "
                         "repopulates a deleted workspace from memory" % r["text"][:150])
    deadline = time.time() + 420
    while time.time() < deadline:
        if (WS_DIR / ".mcreator" / "setupInfo").exists():
            break
        time.sleep(5)
    print("setupInfo present:", (WS_DIR / ".mcreator" / "setupInfo").exists(), flush=True)
    rb = rpc("mcpext_open_workspace", {"workspacePath": str(WS_FILE)})
    selected = bool(rb["parsed"] and rb["parsed"].get("workspaceSelectedForMcp"))
    print("rebind selected:", selected, flush=True)
    if not selected:
        raise SystemExit("hard stop: matrix probe workspace is not the MCP-selected workspace; "
                         "restart MCreator and open only the probe workspace before running the matrix")


def fixtures():
    WS_DIR.joinpath("probe_assets").mkdir(exist_ok=True)
    wav = str(WS_DIR / "probe_assets" / "probe.wav")
    tiny_wav(wav)
    ogg = str(WS_DIR / "probe_assets" / "probe.ogg")
    import subprocess as _sp
    conv = _sp.run(["ffmpeg", "-y", "-i", wav, "-c:a", "libvorbis", ogg], capture_output=True)
    if conv.returncode != 0:
        print("warning: ffmpeg wav-to-ogg conversion failed; sound probes will error", flush=True)
    batch = {"textures": [
        {"name": "mpblock", "type": "block", "pngBase64": png_b64(16, (90, 90, 200))},
        {"name": "mpitem", "type": "item", "pngBase64": png_b64(16, (200, 120, 40))},
        {"name": "mpentity", "type": "entity", "pngBase64": png_b64(64, (40, 160, 80))},
        {"name": "mpscreen", "type": "screen", "pngBase64": png_b64(16, (160, 40, 160))},
        {"name": "mpparticle", "type": "particle", "pngBase64": png_b64(16, (240, 240, 80))},
        {"name": "mpeffect", "type": "effect", "pngBase64": png_b64(16, (80, 200, 200))},
        {"name": "mpother", "type": "other", "pngBase64": png_b64(16, (120, 120, 120))},
        {"name": "mpbanner", "type": "other", "pngBase64": png_b64(64, (200, 200, 40))},
        {"name": "mpentitybig", "type": "entity", "pngBase64": png_b64_pair(128, 64, (60, 60, 160))},
        {"name": "mpanim", "type": "block", "pngBase64": png_b64_pair(16, 32, (30, 200, 30))},

    ]}
    probe("mcpext_create_texture_set", batch)
    return wav, ogg


def main():
    t0 = time.time()
    setup_workspace()
    wav, ogg = fixtures()

    # ---- read-only / informational tools ----
    probe("mcpext_extension_info", {})
    probe("mcpext_list_generators", {})
    probe("mcpext_generator_switch_status", {})
    probe("mcpext_list_installed_plugins", {})
    probe("mcpext_list_recent_workspaces", {})
    probe("mcpext_list_procedure_templates", {})
    probe("mcpext_list_mod_apis", {})
    probe("mcpext_list_creative_tabs", {})
    probe("mcpext_list_element_folders", {})
    probe("mcpext_list_backups", {})
    probe("mcpext_list_animations", {})
    probe("mcpext_get_localizations", {})
    probe("mcpext_get_asset_metadata", {"assetType": "texture", "textureType": "block", "assetName": "mpblock"})
    probe("mcpext_diagnose_build_errors", {}, expect="negative", note="probe workspace never boots a client/server, so the missing-run-log path is the deterministic outcome")
    probe("mcpext_validate_workspace", {})

    # ---- basic element creation ----
    probe("mcpext_create_block", {"elementName": "MpBlock", "texture": "mpblock", "displayName": "MP Block"})
    probe("mcpext_create_item", {"elementName": "MpItem", "texture": "mpitem", "displayName": "MP Item"})
    probe("mcpext_create_block", {"elementName": "MpEconBlock", "texture": "mpblock", "displayName": "MP Econ Block"}, expect="positive", note="dedicated point-of-interest block for the villager economy probe; recorded as mcpext_create_block#2")
    probe("mcpext_create_tool", {"elementName": "MpPickaxe", "texture": "mpitem", "toolType": "Pickaxe"})
    probe("mcpext_get_event_procedures", {"elementName": "MpBlock"}, expect="any")
    probe("mcpext_create_plant", {"elementName": "MpPlant", "texture": "mpblock"})
    probe("mcpext_create_fluid", {"elementName": "MpFluid"})
    probe("mcpext_create_particle_effect", {"elementName": "MpParticle", "texture": "mpparticle"})
    probe("mcpext_create_painting", {"elementName": "MpPainting", "texture": "mpother", "width": 16, "height": 16})
    probe("mcpext_create_potion_effect", {"elementName": "MpEffect", "iconTexture": "mpeffect", "color": "#00FFAA"})
    probe("mcpext_create_potion", {"elementName": "MpPotion", "effects": [{"effect": "CUSTOM:MpEffect", "duration": 200, "amplifier": 0}]}, expect="any")
    probe("mcpext_create_enchantment", {"elementName": "MpEnchant", "supportedItems": ["minecraft:iron_sword"]})
    probe("mcpext_create_attribute", {"elementName": "MpAttribute", "defaultValue": 1.0, "addToPlayers": True})
    probe("mcpext_create_damage_type", {"elementName": "MpDamage"})
    probe("mcpext_create_banner_pattern", {"elementName": "MpBanner", "texture": "mpbanner"})
    probe("mcpext_create_armor_trim", {"elementName": "MpTrim"})
    probe("mcpext_create_game_rule", {"elementName": "MpGameRule", "displayName": "MP Rule", "type": "logic",
                                      "defaultValueLogic": True, "category": "misc", "description": "probe"})
    probe("mcpext_create_keybind", {"elementName": "MpKeybind", "keyBindingName": "MP Key", "triggerKey": "M",
                                    "category": "misc", "pressCommand": "say mp"})
    probe("mcpext_create_command", {"elementName": "MpCommand", "commandName": "mpprobe", "type": "STANDARD",
                                    "permissionLevel": "No requirement", "actionCommand": "say mp"})
    probe("mcpext_create_sound_event", {"soundName": "mpprobesound", "audioFiles": [ogg], "category": "master"})
    probe("mcpext_create_music_disc", {"elementName": "MpDisc", "texture": "mpitem", "soundEvent": "mpmatrix:mpprobesound"}, expect="any")
    probe("mcpext_create_biome", {"elementName": "MpBiome"})
    probe("mcpext_create_dimension", {"elementName": "MpDimension", "biomes": ["mpmatrix:mp_biome"]})
    probe("mcpext_create_advancement", {"elementName": "MpAdvancement", "icon": "CUSTOM:MpItem"}, expect="any")
    probe("mcpext_create_loot_table", {"elementName": "MpLoot", "type": "Block",
                                       "pools": [{"rolls": 1, "entries": [{"item": "CUSTOM:MpItem", "weight": 1}]}]})
    probe("mcpext_create_structure", {"elementName": "MpStructure", "biomes": ["mpmatrix:mp_biome"]}, expect="negative", note="no structure NBT fixture exists in the probe workspace; the missing-resource rejection is deterministic")
    probe("mcpext_create_creative_tab", {"elementName": "MpTab", "displayName": "MP Tab", "icon": "CUSTOM:MpItem",
                                         "initialElements": ["CUSTOM:MpItem"]})
    probe("mcpext_create_item_extension", {"elementName": "MpItemExt", "item": "minecraft:stick", "enableFuel": True, "fuelBurnTime": 100})
    probe("mcpext_create_hud_overlay", {"elementName": "MpOverlay", "displayText": "MP"})
    probe("mcpext_create_projectile", {"elementName": "MpProjectile", "projectileItem": "minecraft:fire_charge"})

    # ---- asset/model/animation tools ----
    probe("mcpext_create_json_model", {"name": "mpjsonmodel", "textures": {"all": "mpblock"}}, expect="any")
    probe("mcpext_validate_model", {"sourcePath": "missing.java"}, expect="negative", note="missing source validates rejection path deterministically")
    probe("mcpext_bind_custom_model", {"elementName": "MpBlock", "modelName": "mpjsonmodel"}, expect="any")
    probe("mcpext_convert_obj_model", {"name": "mpobj", "sourcePath": wav.replace("probe.wav", "missing.obj"),
                                       "textures": {"all": "mpblock"}}, expect="negative",
          note="schema-valid arguments naming a missing obj file; validates the missing-source rejection")
    probe("mcpext_convert_blockbench_model", {"name": "mpbb", "sourcePath": "missing.bbmodel",
                                               "textures": {"all": "mpblock"}}, expect="negative",
          note="schema-valid arguments naming a missing bbmodel file; validates the missing-source rejection")
    probe("mcpext_import_animation", {"animationPath": "missing.animation.json"}, expect="negative")
    probe("mcpext_bind_animation", {"elementName": "MpBlock", "animation": "missing"}, expect="negative")
    probe("mcpext_process_texture", {"textureName": "mpblock", "textureType": "block", "operations": {"recolor": {"color": "#FF0000"}}}, expect="any")
    probe("mcpext_generate_mcmeta", {"textureName": "mpanim", "textureType": "block", "frameTime": 2, "width": 16, "height": 16}, expect="any")

    # ---- mutation workflow tools ----
    probe("mcpext_create_element_folder", {"folderName": "mpfolder", "parentPath": "~"})
    probe("mcpext_move_elements_to_folder", {"elementNames": ["MpBlock", "MpItem"], "folderPath": "~/mpfolder"})
    probe("mcpext_clone_element", {"sourceElementName": "MpItem", "newElementName": "MpItemCopy"})
    probe("mcpext_clone_elements", {"mappings": [{"sourceElementName": "MpBlock", "newElementName": "MpBlockCopy"}]})
    probe("mcpext_rename_element", {"elementName": "MpItemCopy", "newName": "MpItemRenamed"})
    probe("mcpext_rename_elements", {"mappings": [{"elementName": "MpBlockCopy", "newName": "MpBlockRenamed"}]})
    probe("mcpext_compare_element_versions", {"elementName": "MpItemRenamed", "version1": "1", "version2": "2"}, expect="negative", note="probe elements have no local-history versions 1/2; exercises the deterministic validation path")
    probe("mcpext_validate_element", {"elementName": "MpItemRenamed"})
    probe("mcpext_update_creative_tab_order", {"tabName": "MpTab", "elementNames": ["MpItem", "MpItemRenamed"]}, expect="any")
    probe("mcpext_set_localization", {"key": "item.mpmatrix.mp_item", "value": "MP Item", "language": "en_us"})
    probe("mcpext_add_language", {"languageCode": "de_de"})
    probe("mcpext_update_variable", {"variableName": "mpvar", "variableType": "logic", "variableScope": "GLOBAL_WORLD", "initialValue": "true"}, expect="negative", note="the probe workspace defines no variables; the not-found path is deterministic")
    probe("mcpext_update_workspace_settings", {"modName": "MP Matrix"})
    probe("mcpext_search_and_replace", {"search": "MP Item", "replacement": "MP Item", "dryRun": True}, expect="any")
    probe("mcpext_edit_server_properties", {"properties": {"view-distance": "10"}}, expect="any")
    probe("mcpext_edit_access_transformer", {"entries": ["public net.minecraft.world.item.Item"]}, expect="any")
    probe("mcpext_add_mixin_stub", {"targetClass": "net.minecraft.world.item.Item", "className": "MpItemMixin"}, expect="any")
    probe("mcpext_enable_mod_api", {"apiId": "mcreator_link"}, expect="any")
    probe("mcpext_disable_mod_api", {"apiId": "mcreator_link"}, expect="any")
    probe("mcpext_add_gradle_dependency", {"configuration": "implementation", "dependency": "org.apache.commons:commons-lang3:3.14.0"}, expect="any")

    # ---- procedure tools ----
    probe("mcpext_create_procedure_and_attach", {"procedureName": "MpProc", "elementName": "MpBlock",
                                                 "eventType": "onBlockAdded", "xml": '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field><next><block type="execute_command"><value name="command"><block type="text"><field name="TEXT">say mp</field></block></value><value name="x"><block type="coord_x"></block></value><value name="y"><block type="coord_y"></block></value><value name="z"><block type="coord_z"></block></value></block></next></block></xml>'}, expect="any")
    probe("mcpext_apply_procedure_template", {"procedureName": "MpProcTpl", "elementName": "MpBlock", "eventType": "onBlockAdded",
                                              "templateName": "execute_command", "values": {"command": "say mp"}}, expect="any")
    probe("mcpext_update_event_procedure", {"elementName": "MpBlock", "eventType": "onBlockAdded",
                                            "procedureName": "MpProc", "createIfMissing": True}, expect="any")

    # ---- deletion tools (operate on copies) ----
    probe("mcpext_delete_texture", {"textureName": "mpother", "textureType": "other", "force": True}, expect="any")
    probe("mcpext_delete_animation", {"animationName": "missing"}, expect="negative")
    probe("mcpext_delete_model", {"modelName": "missing"}, expect="negative")
    probe("mcpext_delete_sound_event", {"soundName": "missing"}, expect="negative")
    probe("mcpext_delete_tag", {"tagResourcePath": "missing", "tagType": "blocks"}, expect="negative")
    probe("mcpext_delete_elements", {"elementNames": ["MpBlockRenamed"]})
    probe("mcpext_export_element", {"elementName": "MpItemRenamed", "outputPath": "/tmp/mcpext_matrix_elem_export.json", "overwrite": True}, expect="any")
    probe("mcpext_import_element", {"inputPath": "/tmp/mcpext_matrix_elem_export.json", "newName": "MpItemImported"}, expect="any")

    # ---- composition/orchestration tools ----
    probe("mcpext_create_ore_material", {"materialName": "Mpore", "oreTexture": "mpblock", "rawItemTexture": "mpitem",
                                         "processedItemTexture": "mpitem"}, expect="any")
    probe("mcpext_create_material_progression", {"materialName": "Mpmat", "oreTexture": "mpblock",
                                                 "rawItemTexture": "mpitem", "processedItemTexture": "mpitem",
                                                 "armorTextureTemplate": "Standard"}, expect="any")
    probe("mcpext_create_tool_set", {"setName": "Mptoolset", "material": "CUSTOM:MpItem", "texture": "mpitem"}, expect="any")
    probe("mcpext_create_armor_set", {"setName": "Mparmor", "material": "CUSTOM:MpItem", "texture": "mpitem"}, expect="any")
    probe("mcpext_create_armor_set_bonus", {"armorElementName": "MparmorArmor", "anchorPiece": "chestplate",
                                            "applyPotionEffect": "minecraft:fire_resistance", "effectDurationTicks": 100}, expect="any")
    probe("mcpext_create_elemental_weapon", {"elementName": "Mpfirebrand", "texture": "mpitem", "element": "fire"}, expect="any")
    probe("mcpext_create_projectile_wand", {"wandName": "Mpwand", "wandTexture": "mpitem"}, expect="any")
    probe("mcpext_create_ai_behavior", {"elementName": "MpMob", "texture": "mpentity", "mobName": "MP Mob"}, expect="any")
    probe("mcpext_update_ai_behavior", {"elementName": "MpMob", "health": 30}, expect="any")
    probe("mcpext_create_animated_creature", {"creatureName": "MpAniMob", "texture": "mpentity"}, expect="any")
    probe("mcpext_create_special_entity", {"elementName": "MpSpecial", "entityTexture": "mpentitybig"}, expect="any")
    probe("mcpext_create_boss_encounter", {"encounterName": "MpBoss", "texture": "mpentity"}, expect="any")
    probe("mcpext_create_boss_arena", {"arenaName": "MpArena", "texture": "mpentity"}, expect="any")
    probe("mcpext_create_natural_spawn", {"elementName": "MpSpawnMob", "texture": "mpentity", "biomes": ["minecraft:plains"],
                                          "weight": 5, "minGroupSize": 1, "maxGroupSize": 2}, expect="any")
    probe("mcpext_create_raid_invasion", {"name": "MpRaid", "waves": 2, "mobs": ["minecraft:zombie"], "baseCount": 1}, expect="any")
    probe("mcpext_create_villager_profession", {"elementName": "Mpprof", "pointOfInterest": "CUSTOM:MpBlock"}, expect="any")
    probe("mcpext_create_villager_trade", {"elementName": "Mptrades", "profession": "minecraft:armorer",
                                           "trades": [{"price1": "minecraft:emerald", "countPrice1": 1,
                                                       "offer": "minecraft:iron_ingot", "countOffer": 1}]}, expect="any")
    probe("mcpext_create_villager_economy", {"economyName": "Mpeconomy", "currencyTexture": "mpitem",
                                             "pointOfInterest": "CUSTOM:MpEconBlock",
                                             "trades": [{"price1": "currency", "countPrice1": 1,
                                                         "offer": "minecraft:iron_ingot", "countOffer": 1}]}, expect="any")
    probe("mcpext_create_dimension_realm", {"realmName": "Mprealm", "igniterTexture": "mpitem", "portalTexture": "mpblock"}, expect="any")
    probe("mcpext_create_custom_fishing_mechanic", {"mechanicName": "MpFishing", "targetFluid": "minecraft:lava",
                                                    "catches": [{"item": "minecraft:cod", "weight": 1}]}, expect="any")
    probe("mcpext_create_interactive_gui", {"elementName": "MpGui"}, expect="any")
    probe("mcpext_create_recipe_chain", {"recipeName": "mpchain", "recipes": [
        {"recipeType": "crafting", "craftingGrid": ["CUSTOM:MpItem", "", "", "", "", "", "", "", ""],
         "output": "minecraft:stick", "outputCount": 1}]}, expect="any")
    probe("mcpext_create_treasure_structure", {"treasureName": "Mptreasure", "biomes": ["minecraft:plains"],
                                               "lootPools": [{"rolls": 1, "entries": [{"item": "minecraft:emerald", "weight": 1}]}]}, expect="any")
    probe("mcpext_create_bedrock_behavior_json", {"elementType": "entity", "identifier": "mpmatrix:mpbehavior"}, expect="negative", note="schema-valid arguments, so the recorded rejection is the neoforge generator guard itself, not argument validation")
    probe("mcpext_create_mcfunction", {"elementName": "Mpfunc", "commands": ["say mp"]}, expect="any")

    # ---- canonical worldgen feature tools ----
    for tool, extra in [
        ("mcpext_create_ore_feature", {}), ("mcpext_create_tree_feature", {}),
        ("mcpext_create_azalea_tree_feature", {}), ("mcpext_create_cherry_tree_feature", {}),
        ("mcpext_create_mangrove_tree_feature", {}), ("mcpext_create_pine_tree_feature", {}),
        ("mcpext_create_spruce_tree_feature", {}), ("mcpext_create_bamboo_feature", {}),
        ("mcpext_create_block_feature", {}), ("mcpext_create_block_column_feature", {}),
        ("mcpext_create_block_pile_feature", {}), ("mcpext_create_delta_feature", {}),
        ("mcpext_create_disk_feature", {}), ("mcpext_create_forest_rock_feature", {}),
        ("mcpext_create_geode_feature", {}), ("mcpext_create_huge_fungus_feature", {}),
        ("mcpext_create_huge_mushroom_feature", {}), ("mcpext_create_lake_feature", {}),
        ("mcpext_create_no_op_feature", {}), ("mcpext_create_random_patch_feature", {}),
        ("mcpext_create_replace_sphere_feature", {}), ("mcpext_create_root_system_feature", {}),
        ("mcpext_create_seagrass_feature", {}), ("mcpext_create_spring_feature", {}),
        ("mcpext_create_underwater_magma_feature", {}), ("mcpext_create_vegetation_patch_feature", {}),
        ("mcpext_create_waterlogged_vegetation_patch_feature", {}), ("mcpext_create_carver", {}),
        ("mcpext_create_raw_worldgen_feature", {}),
    ]:
        fname = tool.replace("mcpext_create_", "").replace("_feature", "").replace("_", "")
        if tool == "mcpext_create_carver":
            args = {"name": "Mp" + fname, "biomes": ["minecraft:plains"], "carverType": "cave"}
        elif tool == "mcpext_create_raw_worldgen_feature":
            args = {"name": "Mp" + fname, "biomes": ["minecraft:plains"], "featureType": "monster_room"}
        else:
            args = {"elementName": "Mp" + fname + "feat", "restrictionBiomes": ["minecraft:plains"]}
        args.update(extra)
        probe(tool, args, expect="any")

    # ---- workspace management / export tools ----
    rb = rpc("buildWorkspace", {}, port=5175, timeout=600)
    started = not rb["isError"] and not rb["transportFailed"]
    btext = rb["text"][:400]
    built = False
    if started:
        deadline = time.time() + 600
        while time.time() < deadline:
            time.sleep(10)
            pr = rpc("getBuildProgress", {}, port=5175)
            pt = pr["text"].lower()
            if "build successful" in pt or "build failed" in pt or (
                    "running" not in pt and "in progress" not in pt and "queued" not in pt
                    and "executing" not in pt):
                break
        # ground truth is the produced artifact, never status text heuristics:
        # require both an explicit success marker somewhere and a freshly built jar
        gl = rpc("getGradleLog", {}, port=5175)
        jars = sorted((WS_DIR / "build" / "libs").glob("*.jar"), key=lambda p: p.stat().st_mtime) \
            if (WS_DIR / "build" / "libs").is_dir() else []
        success_marker = "build successful" in (pt + " " + gl["text"].lower())
        fresh_jar = bool(jars) and (time.time() - jars[-1].stat().st_mtime) < 900
        built = success_marker and fresh_jar
        btext = ("successMarker=%s freshJar=%s jar=%s | " % (success_marker, fresh_jar, jars[-1].name if jars else "none")
                 + pr["text"][:150] + " | " + gl["text"][-150:])[:400]
    results["matrix_workspace_build"] = {"status": "ok" if built else "error",
                                         "expect": "positive", "text": btext,
                                         "note": "legacy gradle build over all matrix-generated elements, polled to completion"}
    print(("OK  " if built else "FAIL"), "matrix_workspace_build", flush=True)
    probe("mcpext_create_backup", {"backupName": "mpbackup"}, expect="any")
    probe("mcpext_export_modrinth", {"overwrite": True, "outputPath": "/tmp/mcpext_matrix_mod.mrpack"}, expect="any")
    probe("mcpext_export_resource_pack", {"overwrite": True, "outputPath": "/tmp/mcpext_matrix_rp.zip"}, expect="any")
    probe("mcpext_export_behavior_pack", {"overwrite": True, "outputPath": "/tmp/mcpext_matrix_bp.zip"}, expect="any")
    probe("mcpext_export_bedrock_addon", {"outputPath": "/tmp/mcpext_matrix_addon.mcaddon"}, expect="negative", note="neoforge generator must reject bedrock addon export")
    probe("mcpext_export_workspace", {"overwrite": True, "outputPath": "/tmp/mcpext_matrix_ws.zip"}, expect="any")
    probe("mcpext_regenerate_code", {}, timeout=600)

    # ---- dangerous/unsafe in probe context: documented skips ----
    skip("mcpext_switch_generator", "mutates the probe workspace generator irreversibly mid-sweep")
    skip("mcpext_restore_backup", "restores workspace state wholesale; would invalidate all later probes")
    skip("mcpext_import_workspace", "replaces the open workspace; incompatible with in-place sweep")
    skip("mcpext_create_workspace", "creates and re-targets a new workspace; incompatible with in-place sweep")

    # ---- open_workspace already exercised in setup; record explicitly ----
    results["mcpext_open_workspace"] = {"status": "ok", "expect": "positive",
                                        "note": "exercised during probe workspace setup rebind"}

    Path(OUT).write_text(json.dumps(results, indent=1, sort_keys=True) + "\n")
    fails = [t for t, r in results.items() if r["status"] == "error"]
    print(f"\nsweep done in {time.time()-t0:.0f}s: {len(results)} tools, {len(fails)} failing", flush=True)
    for t in fails:
        print("  FAILING:", t, "-", results[t]["text"][:100].replace("\n", " "), flush=True)
    return 1 if fails else 0


def compare():
    cur = json.load(open(OUT))
    base = json.load(open(BASELINE))
    diffs = []
    for t in sorted(set(base) | set(cur)):
        b = base.get(t, {}).get("status", "absent")
        c = cur.get(t, {}).get("status", "absent")
        if b != c:
            diffs.append({"tool": t, "baseline": b, "current": c})
    print(f"baseline {len(base)} tools, current {len(cur)} tools, diffs {len(diffs)}")
    for d in diffs:
        print(" ", d["tool"], d["baseline"], "->", d["current"])
    return 1 if diffs else 0


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "compare":
        sys.exit(compare())
    sys.exit(main())
