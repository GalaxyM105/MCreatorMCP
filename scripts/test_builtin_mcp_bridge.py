#!/usr/bin/env python3
"""Verify that MCreatorMCP extension tools are exposed through MCreator's built-in MCP."""

import argparse
import json
import sys
import time
import urllib.request
from pathlib import Path


def rpc(port, method, params=None, timeout=10):
    payload = {"jsonrpc": "2.0", "id": 1, "method": method, "params": params or {}}
    request = urllib.request.Request(
        f"http://localhost:{port}/mcp",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        data = json.load(response)
    if "error" in data:
        raise RuntimeError(data["error"])
    return data.get("result", {})


def resolve_schema(schema, root):
    while isinstance(schema, dict) and "$ref" in schema:
        ref = schema["$ref"]
        if not ref.startswith("#/$defs/"):
            return schema
        schema = root.get("$defs", {}).get(ref.removeprefix("#/$defs/"), {})
    return schema


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=3025)
    parser.add_argument("--require-workspace", action="store_true")
    parser.add_argument("--timeout", type=int, default=30)
    args = parser.parse_args()

    deadline = time.time() + args.timeout
    tools = None
    last_error = None
    while time.time() < deadline:
        try:
            tools = rpc(args.port, "tools/list", timeout=5).get("tools", [])
            break
        except Exception as e:
            last_error = e
            time.sleep(1)
    if tools is None:
        print(f"FAIL built-in MCP did not respond on port {args.port}: {last_error}")
        return 1

    names = [tool.get("name", "") for tool in tools]
    extension_names = [name for name in names if name.startswith("mcpext_")]
    disposition_path = Path(__file__).resolve().parents[1] / "docs" / "mcp-tool-disposition.json"
    try:
        disposition = json.loads(disposition_path.read_text())
        legacy_names = {tool["name"] for tool in disposition.get("tools", [])}
        legacy_duplicates = sorted(set(names) & legacy_names)
    except Exception as e:
        legacy_duplicates = []
        print(f"WARN could not load legacy tool disposition matrix: {e}")

    print(f"built-in MCP tool count: {len(names)}")
    print(f"extension tools: {extension_names}")
    print(f"legacy duplicates in built-in MCP: {legacy_duplicates}")

    failures = []
    required_extension_tools = {
        "mcpext_extension_info",
        "mcpext_validate_workspace",
        "mcpext_validate_element",
        "mcpext_regenerate_code",
        "mcpext_diagnose_build_errors",
        "mcpext_list_element_folders",
        "mcpext_create_element_folder",
        "mcpext_move_elements_to_folder",
        "mcpext_create_backup",
        "mcpext_list_backups",
        "mcpext_restore_backup",
        "mcpext_compare_element_versions",
        "mcpext_get_localizations",
        "mcpext_add_language",
        "mcpext_set_localization",
        "mcpext_update_workspace_settings",
        "mcpext_list_mod_apis",
        "mcpext_enable_mod_api",
        "mcpext_disable_mod_api",
        "mcpext_update_variable",
        "mcpext_delete_tag",
        "mcpext_list_creative_tabs",
        "mcpext_update_creative_tab_order",
        "mcpext_list_installed_plugins",
        "mcpext_list_recent_workspaces",
        "mcpext_list_generators",
        "mcpext_switch_generator",
        "mcpext_generator_switch_status",
        "mcpext_create_workspace",
        "mcpext_open_workspace",
        "mcpext_export_workspace",
        "mcpext_import_workspace",
        "mcpext_clone_element",
        "mcpext_rename_element",
        "mcpext_export_element",
        "mcpext_import_element",
        "mcpext_clone_elements",
        "mcpext_rename_elements",
        "mcpext_delete_elements",
        "mcpext_search_and_replace",
        "mcpext_create_hud_overlay",
        "mcpext_create_interactive_gui",
        "mcpext_create_particle_effect",
        "mcpext_create_sound_event",
        "mcpext_create_projectile",
        "mcpext_create_fluid",
        "mcpext_create_texture_set",
        "mcpext_process_texture",
        "mcpext_generate_mcmeta",
        "mcpext_create_json_model",
        "mcpext_convert_blockbench_model",
        "mcpext_convert_obj_model",
        "mcpext_bind_custom_model",
        "mcpext_import_animation",
        "mcpext_bind_animation",
        "mcpext_create_ai_behavior",
        "mcpext_update_ai_behavior",
        "mcpext_get_event_procedures",
        "mcpext_update_event_procedure",
        "mcpext_create_procedure_and_attach",
        "mcpext_list_procedure_templates",
        "mcpext_apply_procedure_template",
        "mcpext_create_recipe_chain",
        "mcpext_create_dimension",
        "mcpext_create_ore_feature",
        "mcpext_create_block_feature",
        "mcpext_create_mcfunction",
        "mcpext_add_gradle_dependency",
        "mcpext_edit_access_transformer",
        "mcpext_edit_server_properties",
        "mcpext_add_mixin_stub",
        "mcpext_export_resource_pack",
        "mcpext_export_behavior_pack",
        "mcpext_export_modrinth",
    }
    for required in sorted(required_extension_tools):
        if required not in extension_names:
            failures.append(f"{required} is missing")
    if legacy_duplicates:
        failures.append("legacy duplicate tool names are registered in built-in MCP")

    diagnose_schema = next((tool for tool in tools if tool.get("name") == "mcpext_diagnose_build_errors"), {})
    log_name_schema = diagnose_schema.get("inputSchema", {}).get("properties", {}).get("logName", {})
    enum_values = next((option.get("enum") for option in log_name_schema.get("anyOf", []) if "enum" in option), [])
    if sorted(enum_values) != ["CLIENT", "DEBUG", "GRADLE", "LATEST"]:
        failures.append("mcpext_diagnose_build_errors does not expose the expected typed logName enum")

    dimension_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_dimension"), {})
    dimension_properties = dimension_schema.get("inputSchema", {}).get("properties", {})
    for portal_property in ("enablePortal", "enableIgniter", "portalFrame", "portalLuminance", "portalTexture", "igniterTexture"):
        if portal_property not in dimension_properties:
            failures.append(f"mcpext_create_dimension does not expose typed {portal_property}")

    ore_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_ore_feature"), {})
    ore_input = ore_schema.get("inputSchema", {})
    ore_properties = ore_input.get("properties", {})
    for ore_property in ("elementName", "oreBlock", "targetTag", "veinSize", "discardChanceOnAirExposure",
                         "countPerChunk", "minY", "maxY", "heightDistribution", "generationStep", "restrictionBiomes"):
        if ore_property not in ore_properties:
            failures.append(f"mcpext_create_ore_feature does not expose typed {ore_property}")
    if "elementName" not in ore_input.get("required", []):
        failures.append("mcpext_create_ore_feature does not expose required elementName")
    biome_array_type = ore_properties.get("restrictionBiomes", {}).get("type")
    if biome_array_type != "array" and "array" not in (biome_array_type if isinstance(biome_array_type, list) else []):
        failures.append("mcpext_create_ore_feature does not expose typed restrictionBiomes array")

    block_feature_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_block_feature"), {})
    block_feature_input = block_feature_schema.get("inputSchema", {})
    block_feature_properties = block_feature_input.get("properties", {})
    for block_feature_property in ("elementName", "featureType", "block", "countPerChunk", "minY", "maxY",
                                   "heightDistribution", "generationStep", "restrictionBiomes", "scheduleTick",
                                   "columnHeight", "direction", "prioritizeTip"):
        if block_feature_property not in block_feature_properties:
            failures.append(f"mcpext_create_block_feature does not expose typed {block_feature_property}")
    if "elementName" not in block_feature_input.get("required", []):
        failures.append("mcpext_create_block_feature does not expose required elementName")
    block_biome_array_type = block_feature_properties.get("restrictionBiomes", {}).get("type")
    if block_biome_array_type != "array" and "array" not in (block_biome_array_type if isinstance(block_biome_array_type, list) else []):
        failures.append("mcpext_create_block_feature does not expose typed restrictionBiomes array")

    mcfunction_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_mcfunction"), {})
    mcfunction_input = mcfunction_schema.get("inputSchema", {})
    mcfunction_properties = mcfunction_input.get("properties", {})
    for mcfunction_property in ("elementName", "functionName", "commands"):
        if mcfunction_property not in mcfunction_properties:
            failures.append(f"mcpext_create_mcfunction does not expose typed {mcfunction_property}")
    for required_property in ("elementName", "commands"):
        if required_property not in mcfunction_input.get("required", []):
            failures.append(f"mcpext_create_mcfunction does not expose required {required_property}")
    commands_type = mcfunction_properties.get("commands", {}).get("type")
    if commands_type != "array" and "array" not in (commands_type if isinstance(commands_type, list) else []):
        failures.append("mcpext_create_mcfunction does not expose typed commands array")

    blockbench_schema = next((tool for tool in tools if tool.get("name") == "mcpext_convert_blockbench_model"), {})
    blockbench_input = blockbench_schema.get("inputSchema", {})
    blockbench_properties = blockbench_input.get("properties", {})
    for blockbench_property in ("sourcePath", "name", "textures", "textureIdVariables", "bindElementName"):
        if blockbench_property not in blockbench_properties:
            failures.append(f"mcpext_convert_blockbench_model does not expose typed {blockbench_property}")
    for required_property in ("sourcePath", "name", "textures"):
        if required_property not in blockbench_input.get("required", []):
            failures.append(f"mcpext_convert_blockbench_model does not expose required {required_property}")
    textures_type = resolve_schema(blockbench_properties.get("textures", {}), blockbench_input).get("type")
    if textures_type != "object" and "object" not in (textures_type if isinstance(textures_type, list) else []):
        failures.append("mcpext_convert_blockbench_model does not expose typed textures object")
    texture_id_schema = blockbench_properties.get("textureIdVariables", {})
    texture_id_options = texture_id_schema.get("anyOf", [texture_id_schema])
    if not any(resolve_schema(option, blockbench_input).get("type") == "object" for option in texture_id_options):
        failures.append("mcpext_convert_blockbench_model does not expose typed textureIdVariables object")

    obj_schema = next((tool for tool in tools if tool.get("name") == "mcpext_convert_obj_model"), {})
    obj_input = obj_schema.get("inputSchema", {})
    obj_properties = obj_input.get("properties", {})
    for obj_property in ("sourcePath", "name", "textures", "textureVariable", "parent", "bindElementName"):
        if obj_property not in obj_properties:
            failures.append(f"mcpext_convert_obj_model does not expose typed {obj_property}")
    for required_property in ("sourcePath", "name", "textures"):
        if required_property not in obj_input.get("required", []):
            failures.append(f"mcpext_convert_obj_model does not expose required {required_property}")
    obj_textures_type = resolve_schema(obj_properties.get("textures", {}), obj_input).get("type")
    if obj_textures_type != "object" and "object" not in (obj_textures_type if isinstance(obj_textures_type, list) else []):
        failures.append("mcpext_convert_obj_model does not expose typed textures object")

    move_schema = next((tool for tool in tools if tool.get("name") == "mcpext_move_elements_to_folder"), {})
    input_schema = move_schema.get("inputSchema", {})
    element_names_schema = input_schema.get("properties", {}).get("elementNames", {})
    if element_names_schema.get("type") != "array" or "elementNames" not in input_schema.get("required", []):
        failures.append("mcpext_move_elements_to_folder does not expose required typed elementNames array")

    validate_element_schema = next((tool for tool in tools if tool.get("name") == "mcpext_validate_element"), {})
    if "elementName" not in validate_element_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_validate_element does not expose required elementName")

    regenerate_schema = next((tool for tool in tools if tool.get("name") == "mcpext_regenerate_code"), {})
    if regenerate_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_regenerate_code is not marked destructive")

    compare_schema = next((tool for tool in tools if tool.get("name") == "mcpext_compare_element_versions"), {})
    compare_input = compare_schema.get("inputSchema", {})
    if "elementName" not in compare_input.get("required", []):
        failures.append("mcpext_compare_element_versions does not expose required elementName")

    localization_schema = next((tool for tool in tools if tool.get("name") == "mcpext_set_localization"), {})
    localization_input = localization_schema.get("inputSchema", {})
    if "key" not in localization_input.get("required", []) or "value" not in localization_input.get("required", []):
        failures.append("mcpext_set_localization does not expose required typed key/value fields")

    language_schema = next((tool for tool in tools if tool.get("name") == "mcpext_add_language"), {})
    if "languageCode" not in language_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_add_language does not expose required languageCode")

    update_schema = next((tool for tool in tools if tool.get("name") == "mcpext_update_workspace_settings"), {})
    update_input = update_schema.get("inputSchema", {})
    properties = update_input.get("properties", {})
    if "modName" not in properties or "serverSideOnly" not in properties or "mcreatorDependencies" not in properties:
        failures.append("mcpext_update_workspace_settings does not expose typed workspace settings fields")
    if "modid" in properties or "currentGenerator" in properties:
        failures.append("mcpext_update_workspace_settings must not expose unsupported modid/currentGenerator mutation")

    enable_schema = next((tool for tool in tools if tool.get("name") == "mcpext_enable_mod_api"), {})
    if "apiId" not in enable_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_enable_mod_api does not expose required apiId")

    variable_schema = next((tool for tool in tools if tool.get("name") == "mcpext_update_variable"), {})
    variable_input = variable_schema.get("inputSchema", {})
    if "variableName" not in variable_input.get("required", []):
        failures.append("mcpext_update_variable does not expose required variableName")
    if "variableScope" not in variable_input.get("properties", {}) or "initialValue" not in variable_input.get("properties", {}):
        failures.append("mcpext_update_variable does not expose typed variableScope/initialValue fields")

    delete_tag_schema = next((tool for tool in tools if tool.get("name") == "mcpext_delete_tag"), {})
    delete_tag_required = delete_tag_schema.get("inputSchema", {}).get("required", [])
    if "tagType" not in delete_tag_required or "tagResourcePath" not in delete_tag_required:
        failures.append("mcpext_delete_tag does not expose required tagType/tagResourcePath")
    if delete_tag_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_delete_tag is not marked destructive")

    list_tabs_schema = next((tool for tool in tools if tool.get("name") == "mcpext_list_creative_tabs"), {})
    if list_tabs_schema.get("annotations", {}).get("readOnlyHint") is not True:
        failures.append("mcpext_list_creative_tabs is not marked read-only")

    tab_order_schema = next((tool for tool in tools if tool.get("name") == "mcpext_update_creative_tab_order"), {})
    tab_order_input = tab_order_schema.get("inputSchema", {})
    tab_order_required = tab_order_input.get("required", [])
    if "tabName" not in tab_order_required or "elementNames" not in tab_order_required:
        failures.append("mcpext_update_creative_tab_order does not expose required tabName/elementNames")
    if tab_order_input.get("properties", {}).get("elementNames", {}).get("type") != "array":
        failures.append("mcpext_update_creative_tab_order does not expose typed elementNames array")

    plugins_schema = next((tool for tool in tools if tool.get("name") == "mcpext_list_installed_plugins"), {})
    if plugins_schema.get("annotations", {}).get("readOnlyHint") is not True:
        failures.append("mcpext_list_installed_plugins is not marked read-only")

    generators_schema = next((tool for tool in tools if tool.get("name") == "mcpext_list_generators"), {})
    if generators_schema.get("annotations", {}).get("readOnlyHint") is not True:
        failures.append("mcpext_list_generators is not marked read-only")

    switch_schema = next((tool for tool in tools if tool.get("name") == "mcpext_switch_generator"), {})
    if "generatorName" not in switch_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_switch_generator does not expose required generatorName")
    if switch_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_switch_generator is not marked destructive")
    if "waitForCompletion" not in switch_schema.get("inputSchema", {}).get("properties", {}):
        failures.append("mcpext_switch_generator does not expose waitForCompletion")

    switch_status_schema = next((tool for tool in tools if tool.get("name") == "mcpext_generator_switch_status"), {})
    if switch_status_schema.get("annotations", {}).get("readOnlyHint") is not True:
        failures.append("mcpext_generator_switch_status is not marked read-only")

    create_workspace_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_workspace"), {})
    create_workspace_required = create_workspace_schema.get("inputSchema", {}).get("required", [])
    if "workspaceFolder" not in create_workspace_required or "modid" not in create_workspace_required:
        failures.append("mcpext_create_workspace does not expose required workspaceFolder/modid")

    open_workspace_schema = next((tool for tool in tools if tool.get("name") == "mcpext_open_workspace"), {})
    open_workspace_input = open_workspace_schema.get("inputSchema", {})
    if "workspacePath" not in open_workspace_input.get("required", []):
        failures.append("mcpext_open_workspace does not expose required workspacePath")
    if "focus" in open_workspace_input.get("properties", {}):
        failures.append("mcpext_open_workspace exposes unsupported focus option")

    export_workspace_schema = next((tool for tool in tools if tool.get("name") == "mcpext_export_workspace"), {})
    if "outputPath" not in export_workspace_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_export_workspace does not expose required outputPath")

    import_workspace_schema = next((tool for tool in tools if tool.get("name") == "mcpext_import_workspace"), {})
    import_workspace_required = import_workspace_schema.get("inputSchema", {}).get("required", [])
    if "zipPath" not in import_workspace_required or "targetFolder" not in import_workspace_required:
        failures.append("mcpext_import_workspace does not expose required zipPath/targetFolder")

    clone_element_schema = next((tool for tool in tools if tool.get("name") == "mcpext_clone_element"), {})
    clone_element_required = clone_element_schema.get("inputSchema", {}).get("required", [])
    if "sourceElementName" not in clone_element_required or "newElementName" not in clone_element_required:
        failures.append("mcpext_clone_element does not expose required sourceElementName/newElementName")

    rename_element_schema = next((tool for tool in tools if tool.get("name") == "mcpext_rename_element"), {})
    rename_element_input = rename_element_schema.get("inputSchema", {})
    if "elementName" not in rename_element_input.get("required", []) or "newName" not in rename_element_input.get("required", []):
        failures.append("mcpext_rename_element does not expose required elementName/newName")
    if rename_element_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_rename_element is not marked destructive")

    export_element_schema = next((tool for tool in tools if tool.get("name") == "mcpext_export_element"), {})
    export_element_required = export_element_schema.get("inputSchema", {}).get("required", [])
    if "elementName" not in export_element_required or "outputPath" not in export_element_required:
        failures.append("mcpext_export_element does not expose required elementName/outputPath")

    import_element_schema = next((tool for tool in tools if tool.get("name") == "mcpext_import_element"), {})
    if "inputPath" not in import_element_schema.get("inputSchema", {}).get("required", []):
        failures.append("mcpext_import_element does not expose required inputPath")

    clone_elements_schema = next((tool for tool in tools if tool.get("name") == "mcpext_clone_elements"), {})
    clone_items = clone_elements_schema.get("inputSchema", {}).get("properties", {}).get("mappings", {}).get("items", {})
    if "sourceElementName" not in clone_items.get("required", []) or "newElementName" not in clone_items.get("required", []):
        failures.append("mcpext_clone_elements does not expose required typed mapping fields")

    rename_elements_schema = next((tool for tool in tools if tool.get("name") == "mcpext_rename_elements"), {})
    rename_items = rename_elements_schema.get("inputSchema", {}).get("properties", {}).get("mappings", {}).get("items", {})
    if "elementName" not in rename_items.get("required", []) or "newName" not in rename_items.get("required", []):
        failures.append("mcpext_rename_elements does not expose required typed mapping fields")
    if rename_elements_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_rename_elements is not marked destructive")

    delete_elements_schema = next((tool for tool in tools if tool.get("name") == "mcpext_delete_elements"), {})
    delete_input = delete_elements_schema.get("inputSchema", {})
    if "elementNames" not in delete_input.get("required", []):
        failures.append("mcpext_delete_elements does not expose required elementNames")
    if delete_elements_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_delete_elements is not marked destructive")

    search_schema = next((tool for tool in tools if tool.get("name") == "mcpext_search_and_replace"), {})
    search_input = search_schema.get("inputSchema", {})
    search_required = search_input.get("required", [])
    if "search" not in search_required or "replacement" not in search_required:
        failures.append("mcpext_search_and_replace does not expose required search/replacement fields")
    if "dryRun" not in search_input.get("properties", {}) or "localizations" not in search_input.get("properties", {}):
        failures.append("mcpext_search_and_replace does not expose dryRun/localizations fields")
    if search_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_search_and_replace is not marked destructive")

    gradle_schema = next((tool for tool in tools if tool.get("name") == "mcpext_add_gradle_dependency"), {})
    gradle_input = gradle_schema.get("inputSchema", {})
    if "configuration" not in gradle_input.get("required", []) or "dependency" not in gradle_input.get("required", []):
        failures.append("mcpext_add_gradle_dependency does not expose required configuration/dependency")
    if gradle_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_add_gradle_dependency is not marked destructive-capable")

    access_schema = next((tool for tool in tools if tool.get("name") == "mcpext_edit_access_transformer"), {})
    access_input = access_schema.get("inputSchema", {})
    if "entries" not in access_input.get("required", []) or access_input.get("properties", {}).get("entries", {}).get("type") != "array":
        failures.append("mcpext_edit_access_transformer does not expose required typed entries array")
    if access_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_edit_access_transformer is not marked destructive-capable")

    server_schema = next((tool for tool in tools if tool.get("name") == "mcpext_edit_server_properties"), {})
    server_input = server_schema.get("inputSchema", {})
    if "properties" not in server_input.get("properties", {}) or "replace" not in server_input.get("properties", {}):
        failures.append("mcpext_edit_server_properties does not expose typed properties/replace fields")
    if server_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_edit_server_properties is not marked destructive-capable")

    mixin_schema = next((tool for tool in tools if tool.get("name") == "mcpext_add_mixin_stub"), {})
    mixin_input = mixin_schema.get("inputSchema", {})
    if "className" not in mixin_input.get("required", []) or "targetClass" not in mixin_input.get("required", []):
        failures.append("mcpext_add_mixin_stub does not expose required className/targetClass")
    if mixin_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_add_mixin_stub is not marked destructive-capable")

    for export_name in ("mcpext_export_resource_pack", "mcpext_export_behavior_pack", "mcpext_export_modrinth"):
        export_schema = next((tool for tool in tools if tool.get("name") == export_name), {})
        export_input = export_schema.get("inputSchema", {})
        if "outputPath" not in export_input.get("required", []):
            failures.append(f"{export_name} does not expose required outputPath")
        if "overwrite" not in export_input.get("properties", {}):
            failures.append(f"{export_name} does not expose typed overwrite field")
        if export_schema.get("annotations", {}).get("destructiveHint") is not True:
            failures.append(f"{export_name} is not marked destructive-capable")
    modrinth_schema = next((tool for tool in tools if tool.get("name") == "mcpext_export_modrinth"), {})
    if "summary" not in modrinth_schema.get("inputSchema", {}).get("properties", {}):
        failures.append("mcpext_export_modrinth does not expose typed summary field")

    hud_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_hud_overlay"), {})
    hud_input = hud_schema.get("inputSchema", {})
    hud_properties = hud_input.get("properties", {})
    if "elementName" not in hud_input.get("required", []):
        failures.append("mcpext_create_hud_overlay does not expose required elementName")
    if "labels" not in hud_properties or "images" not in hud_properties or "overlayTarget" not in hud_properties:
        failures.append("mcpext_create_hud_overlay does not expose typed labels/images/overlayTarget fields")

    gui_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_interactive_gui"), {})
    gui_input = gui_schema.get("inputSchema", {})
    gui_properties = gui_input.get("properties", {})
    if "elementName" not in gui_input.get("required", []):
        failures.append("mcpext_create_interactive_gui does not expose required elementName")
    for property_name in ("buttons", "imageButtons", "inputSlots", "outputSlots", "textFields", "checkboxes", "width", "height"):
        if property_name not in gui_properties:
            failures.append(f"mcpext_create_interactive_gui does not expose typed {property_name} field")
    input_slots_type = gui_properties.get("inputSlots", {}).get("type")
    if input_slots_type != "array" and not (isinstance(input_slots_type, list) and "array" in input_slots_type):
        failures.append("mcpext_create_interactive_gui does not expose typed inputSlots array")

    particle_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_particle_effect"), {})
    particle_input = particle_schema.get("inputSchema", {})
    particle_required = particle_input.get("required", [])
    particle_properties = particle_input.get("properties", {})
    if "elementName" not in particle_required or "texture" not in particle_required:
        failures.append("mcpext_create_particle_effect does not expose required elementName/texture")
    for property_name in ("scaleProcedure", "rotationProvider", "renderType", "additionalExpiryCondition"):
        if property_name not in particle_properties:
            failures.append(f"mcpext_create_particle_effect does not expose typed {property_name} field")
    if particle_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_particle_effect is not marked non-destructive")

    sound_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_sound_event"), {})
    sound_input = sound_schema.get("inputSchema", {})
    sound_properties = sound_input.get("properties", {})
    if "soundName" not in sound_input.get("required", []) or "audioFiles" not in sound_input.get("required", []):
        failures.append("mcpext_create_sound_event does not expose required soundName/audioFiles")
    if sound_properties.get("audioFiles", {}).get("type") != "array":
        failures.append("mcpext_create_sound_event does not expose typed audioFiles array")
    if sound_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_sound_event is not marked non-destructive")

    projectile_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_projectile"), {})
    projectile_input = projectile_schema.get("inputSchema", {})
    projectile_properties = projectile_input.get("properties", {})
    for required_property in ("elementName", "projectileItem"):
        if required_property not in projectile_input.get("required", []):
            failures.append(f"mcpext_create_projectile does not expose required {required_property}")
    for property_name in ("showParticles", "actionSound", "igniteFire", "disableGravity", "disableDiscarding",
                          "power", "damage", "knockback", "entityModel", "customModelTexture", "modelWidth",
                          "modelHeight", "onHitsBlock", "onHitsPlayer", "onHitsEntity", "onFlyingTick"):
        if property_name not in projectile_properties:
            failures.append(f"mcpext_create_projectile does not expose typed {property_name}")
    if projectile_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_projectile is not marked non-destructive")

    texture_set_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_texture_set"), {})
    texture_set_input = texture_set_schema.get("inputSchema", {})
    if texture_set_input.get("required", []) != ["textures"]:
        failures.append("mcpext_create_texture_set does not expose required textures array")
    texture_items = texture_set_input.get("properties", {}).get("textures", {}).get("items", {})
    texture_properties = texture_items.get("properties", {})
    for property_name in ("name", "type", "sourcePath", "pngBase64", "width", "height", "animated", "frameTime", "frames", "interpolate"):
        if property_name not in texture_properties:
            failures.append(f"mcpext_create_texture_set does not expose typed {property_name} texture field")
    if sorted(texture_items.get("required", [])) != ["name", "type"]:
        failures.append("mcpext_create_texture_set entries do not require name/type")
    if texture_set_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_texture_set is not marked non-destructive")

    process_texture_schema = next((tool for tool in tools if tool.get("name") == "mcpext_process_texture"), {})
    process_texture_input = process_texture_schema.get("inputSchema", {})
    process_texture_properties = process_texture_input.get("properties", {})
    for property_name in ("textureName", "textureType", "operations"):
        if property_name not in process_texture_properties:
            failures.append(f"mcpext_process_texture does not expose typed {property_name}")
    for required_property in ("textureName", "textureType", "operations"):
        if required_property not in process_texture_input.get("required", []):
            failures.append(f"mcpext_process_texture does not expose required {required_property}")
    operations_schema = resolve_schema(process_texture_properties.get("operations", {}), process_texture_input)
    operations_properties = operations_schema.get("properties", {})
    for operation_name in ("resize", "pad", "recolor", "rotate"):
        if operation_name not in operations_properties:
            failures.append(f"mcpext_process_texture does not expose typed operations.{operation_name}")
    if process_texture_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_process_texture is not marked destructive")

    mcmeta_schema = next((tool for tool in tools if tool.get("name") == "mcpext_generate_mcmeta"), {})
    mcmeta_input = mcmeta_schema.get("inputSchema", {})
    mcmeta_properties = mcmeta_input.get("properties", {})
    for property_name in ("textureName", "textureType", "frameTime", "interpolate", "width", "height", "frames"):
        if property_name not in mcmeta_properties:
            failures.append(f"mcpext_generate_mcmeta does not expose typed {property_name}")
    for required_property in ("textureName", "textureType"):
        if required_property not in mcmeta_input.get("required", []):
            failures.append(f"mcpext_generate_mcmeta does not expose required {required_property}")
    frames_type = resolve_schema(mcmeta_properties.get("frames", {}), mcmeta_input).get("type")
    if frames_type != "array" and "array" not in (frames_type if isinstance(frames_type, list) else []):
        failures.append("mcpext_generate_mcmeta does not expose typed frames array")
    if mcmeta_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_generate_mcmeta is not marked destructive")

    create_ai_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_ai_behavior"), {})
    create_ai_input = create_ai_schema.get("inputSchema", {})
    create_ai_properties = create_ai_input.get("properties", {})
    if "elementName" not in create_ai_input.get("required", []) or "texture" not in create_ai_input.get("required", []):
        failures.append("mcpext_create_ai_behavior does not expose required elementName/texture")
    for property_name in ("aiBase", "mobBehaviourType", "mobCreatureType", "hasAI", "ranged", "rangedAttackItem", "rangedItemType", "aiTasksXml"):
        if property_name not in create_ai_properties:
            failures.append(f"mcpext_create_ai_behavior does not expose typed {property_name} field")
    if create_ai_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_ai_behavior is not marked non-destructive")

    update_ai_schema = next((tool for tool in tools if tool.get("name") == "mcpext_update_ai_behavior"), {})
    update_ai_input = update_ai_schema.get("inputSchema", {})
    update_ai_properties = update_ai_input.get("properties", {})
    if "elementName" not in update_ai_input.get("required", []):
        failures.append("mcpext_update_ai_behavior does not expose required elementName")
    for property_name in ("texture", "model", "aiBase", "hasAI", "ranged", "rangedAttackItem", "aiTasksXml"):
        if property_name not in update_ai_properties:
            failures.append(f"mcpext_update_ai_behavior does not expose typed {property_name} field")
    if update_ai_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_update_ai_behavior is not marked non-destructive")

    event_get_schema = next((tool for tool in tools if tool.get("name") == "mcpext_get_event_procedures"), {})
    event_get_required = event_get_schema.get("inputSchema", {}).get("required", [])
    if "elementName" not in event_get_required:
        failures.append("mcpext_get_event_procedures does not expose required elementName")

    update_event_schema = next((tool for tool in tools if tool.get("name") == "mcpext_update_event_procedure"), {})
    update_event_required = update_event_schema.get("inputSchema", {}).get("required", [])
    if sorted(update_event_required) != ["elementName", "eventType"]:
        failures.append("mcpext_update_event_procedure does not expose required elementName/eventType")
    update_event_props = update_event_schema.get("inputSchema", {}).get("properties", {})
    if "createIfMissing" not in update_event_props or "clear" not in update_event_props:
        failures.append("mcpext_update_event_procedure does not expose createIfMissing/clear")

    create_attach_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_procedure_and_attach"), {})
    create_attach_required = create_attach_schema.get("inputSchema", {}).get("required", [])
    if sorted(create_attach_required) != ["elementName", "eventType", "procedureName"]:
        failures.append("mcpext_create_procedure_and_attach does not expose required procedure/element/event fields")

    template_list_schema = next((tool for tool in tools if tool.get("name") == "mcpext_list_procedure_templates"), {})
    if template_list_schema.get("annotations", {}).get("readOnlyHint") is not True:
        failures.append("mcpext_list_procedure_templates is not marked read-only")

    apply_template_schema = next((tool for tool in tools if tool.get("name") == "mcpext_apply_procedure_template"), {})
    apply_template_required = apply_template_schema.get("inputSchema", {}).get("required", [])
    if sorted(apply_template_required) != ["elementName", "eventType", "templateName"]:
        failures.append("mcpext_apply_procedure_template does not expose required element/event/template fields")
    apply_template_props = apply_template_schema.get("inputSchema", {}).get("properties", {})
    if "values" not in apply_template_props or "overwriteExisting" not in apply_template_props:
        failures.append("mcpext_apply_procedure_template does not expose values/overwriteExisting")

    fluid_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_fluid"), {})
    fluid_input = fluid_schema.get("inputSchema", {})
    fluid_properties = fluid_input.get("properties", {})
    if fluid_input.get("required", []) != ["elementName"]:
        failures.append("mcpext_create_fluid does not expose required elementName")
    for property_name in ("elementName", "displayName", "bucketDisplayName", "fluidType", "color", "stillTexture",
            "flowingTexture", "bucketTexture", "renderOverlayTexture", "generateBucket", "creativeTab", "emptySound",
            "rarity", "specialInformation", "tintType", "hasFog", "fogColor", "fogStartDistance", "fogEndDistance",
            "fogStartProcedure", "fogEndProcedure", "canMultiply", "flowRate", "levelDecrease", "slopeFindDistance",
            "flowStrength", "spawnParticles", "dripParticle", "luminosity", "density", "viscosity", "temperature",
            "resistance", "luminance", "lightOpacity", "emissiveRendering", "tickRate", "ignitedByLava",
            "flammability", "fireSpreadSpeed", "mapColor", "onBlockAdded", "onNeighbourChanges", "onTickUpdate",
            "onEntityCollides", "onRandomUpdateEvent", "onDestroyedByExplosion", "flowCondition", "beforeReplacingBlock"):
        if property_name not in fluid_properties:
            failures.append(f"mcpext_create_fluid does not expose typed {property_name} field")
    if fluid_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_fluid is not marked non-destructive")

    recipe_chain_schema = next((tool for tool in tools if tool.get("name") == "mcpext_create_recipe_chain"), {})
    recipe_chain_input = recipe_chain_schema.get("inputSchema", {})
    if sorted(recipe_chain_input.get("required", [])) != ["recipeName", "recipes"]:
        failures.append("mcpext_create_recipe_chain does not expose required recipeName/recipes")
    recipe_steps = recipe_chain_input.get("properties", {}).get("recipes", {}).get("items", {})
    recipe_step_props = recipe_steps.get("properties", {})
    for property_name in ("recipeType", "inputs", "craftingGrid", "output", "outputCount", "shapeless",
            "smithingTemplate", "craftingBookCategory", "cookingBookCategory", "xpReward", "cookingTime"):
        if property_name not in recipe_step_props:
            failures.append(f"mcpext_create_recipe_chain does not expose typed {property_name} step field")
    if sorted(recipe_steps.get("required", [])) != ["output", "recipeType"]:
        failures.append("mcpext_create_recipe_chain steps do not require recipeType/output")
    if recipe_chain_schema.get("annotations", {}).get("destructiveHint") is not False:
        failures.append("mcpext_create_recipe_chain is not marked non-destructive")

    restore_schema = next((tool for tool in tools if tool.get("name") == "mcpext_restore_backup"), {})
    if restore_schema.get("annotations", {}).get("destructiveHint") is not True:
        failures.append("mcpext_restore_backup is not marked destructive")

    info_text = None
    if not failures:
        try:
            result = rpc(args.port, "tools/call", {
                "name": "mcpext_extension_info",
                "arguments": {},
            }, timeout=10)
            if result.get("isError"):
                failures.append("mcpext_extension_info returned an MCP error")
            else:
                info_text = result["content"][0]["text"]
                info = json.loads(info_text)
                print(f"extension info: {info_text}")
                if info.get("extension") != "MCreatorMCP Extension":
                    failures.append("unexpected extension metadata")
                if args.require_workspace and not info.get("workspaceSelected"):
                    failures.append("workspaceSelected=false")
        except Exception as e:
            failures.append(f"mcpext_extension_info invocation failed: {e}")

    if failures:
        for failure in failures:
            print(f"FAIL {failure}")
        return 1

    print("PASS built-in MCP extension bridge verified")
    return 0


if __name__ == "__main__":
    sys.exit(main())
