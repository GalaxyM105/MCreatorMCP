#!/usr/bin/env python3
"""Generate the machine-readable MCreatorMCP/upstream MCP tool disposition matrix.

The classification is intentionally explicit data, not inference. It is the migration
baseline approved for the built-in-MCP extension transition and should be updated
whenever upstream adds overlapping tools or an extension tool changes scope.
"""

from __future__ import annotations

import json
import re
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "MCP_FUNCTIONS.md"
JSON_OUT = ROOT / "docs" / "mcp-tool-disposition.json"
MD_OUT = ROOT / "docs" / "MCP_TOOL_DISPOSITION.md"

UPSTREAM_TOOLS = [
    "blockly_blocks", "blockly_templates", "blockly_triggers", "build", "create_armor_texture",
    "create_texture", "get_current_tab", "datalist_entries", "find_broken_references",
    "find_references", "help_tips", "import_model", "get_mod_element_schema",
    "mod_element_definition", "open_tab", "pack_maker", "project_file_edit", "project_files",
    "query_workspace", "read_class_source", "read_console", "run_client", "run_dir_files",
    "tag", "variable",
]

REMOVE_DUPLICATE = set("""
buildWorkspace getWorkspaceInfo getWorkspaceSettings listModElements listModElementTypes
getElementProperties searchElements deleteElement createElement
createAchievement createArmor createArmortrim createAttribute createBannerpattern createBiome
createBlock createCommand createDamagetype createDimension createCode createEnchantment createFeature
createFluid createFunction createGamerule createGui createItem createItemextension createKeybind
createLivingentity createLoottable createOverlay createPainting createParticle createPlant createPotion
createPotioneffect createProjectile createRecipe createSpecialentity createStructure createTab createTool
createVillagerprofession createVillagertrade registerLootTable registerAdvancement registerFunction
createVariable createTag createCreativeTab
createBeblock createBebiome createBeentity createBeitem createBescript
createBedrockItem createBedrockBlock createBedrockEntity
updateElementProperties updateProcedure deleteProcedure createProcedure listProcedures
editRecipe editAdvancement editLootTable
listTexturesByType importTexture listModels importModel
listWorkspaceVariables deleteVariable updateTag listTags
buildForJavaEdition runClient getBuildProgress getGradleLog getLatestLog
createCustomJava editCustomJava
""".split())

COMPANION_AUTOMATION = set("""
createModWithTemplate generateTextureFromPrompt deployToGameFolder runGradleTask runCIBuild
runServer generateTestReport verifyServerLoads verifyClientLoads executeServerCommand runTestScenario
verifyInWorld verifyClientInGame publishToModrinth publishToCurseForge
""".split())

WORKSPACE_QUERY_REPLACEMENTS = {
    "buildWorkspace": "build",
    "getWorkspaceInfo": "query_workspace",
    "getWorkspaceSettings": "query_workspace WORKSPACE_SETTINGS",
    "listModElements": "query_workspace MOD_ELEMENTS",
    "listModElementTypes": "query_workspace SUPPORTED_MOD_ELEMENT_TYPES",
    "getElementProperties": "mod_element_definition READ",
    "searchElements": "query_workspace filter",
    "buildForJavaEdition": "build",
    "getBuildProgress": "build IS_GRADLE_RUNNING",
    "getGradleLog": "read_console or run_dir_files",
    "getLatestLog": "run_dir_files",
    "runClient": "run_client",
}

GENERIC_CRUD_REPLACEMENTS = {
    "createElement": "get_mod_element_schema + mod_element_definition ADD",
    "deleteElement": "mod_element_definition REMOVE",
    "updateElementProperties": "mod_element_definition PATCH",
}

PROCEDURE_REPLACEMENTS = {
    "createProcedure": "mod_element_definition ADD plus Blockly tools",
    "updateProcedure": "mod_element_definition PATCH or REPLACE",
    "deleteProcedure": "mod_element_definition REMOVE",
    "listProcedures": "query_workspace filtered to procedures",
    "editRecipe": "mod_element_definition PATCH or REPLACE",
    "editAdvancement": "mod_element_definition PATCH or REPLACE",
    "editLootTable": "mod_element_definition PATCH or REPLACE",
}

VARIABLE_TAG_REPLACEMENTS = {
    "createVariable": "variable ADD",
    "deleteVariable": "variable REMOVE",
    "listWorkspaceVariables": "query_workspace MOD_VARIABLES",
    "createTag": "tag",
    "updateTag": "tag",
    "listTags": "query_workspace MOD_TAGS",
}

ASSET_REPLACEMENTS = {
    "listTexturesByType": "query_workspace texture list types",
    "importTexture": "create_texture IMPORT",
    "listModels": "query_workspace model list types",
    "importModel": "import_model",
}

PROJECT_FILE_REPLACEMENTS = {
    "createCustomJava": "project_file_edit plus canonical custom-code element flow",
    "editCustomJava": "project_file_edit",
}

LIFECYCLE_PHASE4 = set("""
createWorkspace updateWorkspaceSettings regenerateCode compareElementVersions createBackup listBackups
restoreBackup listElementFolders createElementFolder moveElementsToFolder exportWorkspace importWorkspace
listRecentWorkspaces openWorkspace listInstalledPlugins listModAPIs enableModAPI disableModAPI
validateElement validateWorkspace diagnoseBuildErrors
""".split())

HELPER_PHASE5 = set("""
createHudOverlay createInteractiveGui createProcedureAndAttach createTextureSet createRecipeChain
createModelFromDefinition createSoundEvent createParticleEffect getEventProcedures updateEventProcedure
registerEventListener listProcedureTemplates applyProcedureTemplate createAIBehavior addAIGoal
""".split())

ASSET_WORKFLOW_PHASE5 = set("""
deleteTexture listAnimations importAnimation deleteAnimation deleteModel getAssetMetadata validateModel
convertModel processTexture generateMcmeta convertBlockbenchModel bindCustomModel
""".split())

BEDROCK_DATAPACK_PHASE5 = set("""
createBedrockTexturePack createBedrockResourcePack createBedrockBehaviorPack buildBedrockProject
exportBedrockAddon createBedrockBehaviorJson createDatapackFeature createDatapackStructure
createDatapackOre createDatapackBiome createDatapackDimension createDatapackDimensionType
createDatapackCarver createMcfunction
""".split())

WORKSPACE_METADATA_PHASE4 = set("""
cloneElement renameElement moveElement exportElement importElement cloneElements renameElements
deleteElements searchAndReplace updateVariable getLocalizations setLocalization addLanguage deleteTag
listCreativeTabs updateCreativeTabs switchGenerator listGenerators exportResourcePack exportBehaviorPack
exportModrinth addMixinStub addGradleDependency editAccessTransformer editServerProperties
""".split())


def parse_catalog() -> list[dict[str, str]]:
    text = CATALOG.read_text()
    section = None
    sections: dict[str, list[str]] = {}
    descriptions: dict[str, str] = {}
    for line in text.splitlines():
        section_match = re.match(r"## (.+)", line)
        if section_match:
            candidate = section_match.group(1)
            # The disposition matrix is the migration baseline for legacy-endpoint tools.
            # Built-in extension tools are already bridged and must not enter that baseline.
            if candidate == "Table of Contents" or candidate.startswith("Built-in MCreator MCP"):
                section = None
                continue
            section = candidate
            sections.setdefault(section, [])
        tool_match = re.match(r"### `([^`]+)`", line)
        if tool_match and section:
            name = tool_match.group(1)
            if name not in descriptions:
                sections[section].append(name)
                descriptions[name] = ""
        desc_match = re.match(r"\*\*Description:\*\* (.+)", line)
        if desc_match and section and sections[section]:
            name = sections[section][-1]
            if not descriptions.get(name):
                descriptions[name] = desc_match.group(1).strip()

    rows = []
    for sec, names in sections.items():
        for name in names:
            rows.append({"name": name, "category": sec, "description": descriptions.get(name, "")})
    return rows


def replacement_for(name: str) -> str | None:
    if name not in REMOVE_DUPLICATE:
        return None
    if name in WORKSPACE_QUERY_REPLACEMENTS:
        return WORKSPACE_QUERY_REPLACEMENTS[name]
    if name in GENERIC_CRUD_REPLACEMENTS:
        return GENERIC_CRUD_REPLACEMENTS[name]
    if name in PROCEDURE_REPLACEMENTS:
        return PROCEDURE_REPLACEMENTS[name]
    if name in VARIABLE_TAG_REPLACEMENTS:
        return VARIABLE_TAG_REPLACEMENTS[name]
    if name in ASSET_REPLACEMENTS:
        return ASSET_REPLACEMENTS[name]
    if name in PROJECT_FILE_REPLACEMENTS:
        return PROJECT_FILE_REPLACEMENTS[name]
    if name.startswith("createBe") or name in {
        "createBedrockItem", "createBedrockBlock", "createBedrockEntity",
        "registerLootTable", "registerAdvancement", "registerFunction", "createCreativeTab",
    }:
        return "get_mod_element_schema + mod_element_definition ADD for the active generator"
    if name.startswith("create") and name in REMOVE_DUPLICATE:
        return "get_mod_element_schema + mod_element_definition ADD"
    return None


def classify(name: str) -> tuple[str, str, str, bool]:
    """Return disposition, target, migration phase, canonical rewrite required."""
    if name in REMOVE_DUPLICATE:
        return (
            "remove_duplicate",
            "none",
            "phase-6-deprecate-then-remove",
            False,
        )
    if name in COMPANION_AUTOMATION:
        return (
            "companion_automation",
            "companion-endpoint",
            "phase-7-companion-redesign",
            False,
        )
    if name in LIFECYCLE_PHASE4 or name in WORKSPACE_METADATA_PHASE4:
        return (
            "bridge_builtin_extension",
            "builtin-mcp",
            "phase-4-lifecycle-diagnostics",
            True,
        )
    if name in HELPER_PHASE5 or name in ASSET_WORKFLOW_PHASE5 or name in BEDROCK_DATAPACK_PHASE5:
        return (
            "bridge_builtin_extension",
            "builtin-mcp",
            "phase-5-canonical-helper-rewrite",
            True,
        )
    raise ValueError(f"Uncategorized tool: {name}")


def rationale_for(name: str, disposition: str, replacement: str | None) -> str:
    if disposition == "remove_duplicate":
        return f"Thin duplicate or alias of upstream capability; use {replacement} instead."
    if disposition == "companion_automation":
        return (
            "Long-running, external-process, credential-sensitive, GPU/video, or CI/publishing automation; "
            "keep outside upstream's interactive workspace endpoint unless redesigned as safe async jobs."
        )
    return (
        "Unique or meaningfully higher-level extension capability; retain only after typed-schema review "
        "and canonical MCreator schema/workspace rewrite where applicable."
    )


def main() -> None:
    rows = parse_catalog()
    unique = []
    seen = set()
    for row in rows:
        if row["name"] not in seen:
            seen.add(row["name"])
            unique.append(row)

    tools = []
    for row in unique:
        name = row["name"]
        disposition, target, phase, rewrite = classify(name)
        replacement = replacement_for(name)
        tools.append({
            "name": name,
            "category": row["category"],
            "description": row["description"],
            "disposition": disposition,
            "targetEndpoint": target,
            "migrationPhase": phase,
            "upstreamReplacement": replacement,
            "canonicalRewriteRequired": rewrite,
            "rationale": rationale_for(name, disposition, replacement),
        })

    counts = {}
    for tool in tools:
        counts[tool["disposition"]] = counts.get(tool["disposition"], 0) + 1

    payload = {
        "metadata": {
            "generated": str(date.today()),
            "sourceCatalog": "MCP_FUNCTIONS.md",
            "ourUniqueToolCount": len(tools),
            "upstreamBuiltInToolCount": len(UPSTREAM_TOOLS),
            "status": "migration baseline for user-approved extension-plugin plan",
            "classificationRule": (
                "remove thin CRUD/alias duplicates; retain higher-level orchestration, diagnostics, "
                "verification, safety, and beginner-friendly abstractions that upstream does not expose"
            ),
            "counts": counts,
        },
        "upstreamBuiltInTools": UPSTREAM_TOOLS,
        "tools": tools,
    }

    JSON_OUT.write_text(json.dumps(payload, indent=2) + "\n")

    lines = [
        "# MCP Tool Disposition Matrix",
        "",
        f"Generated: `{date.today()}` from `scripts/generate_tool_disposition.py`.",
        "",
        "This matrix is the machine-readable migration baseline for making MCreatorMCP a true extension of MCreator's built-in MCP. It classifies thin duplicate tools for removal while retaining unique or meaningfully higher-level extension and companion capabilities.",
        "",
        "## Summary",
        "",
        f"- Existing unique MCreatorMCP tools: **{len(tools)}**",
        f"- Upstream built-in MCP tools: **{len(UPSTREAM_TOOLS)}**",
        f"- Remove/deprecate duplicates: **{counts.get('remove_duplicate', 0)}**",
        f"- Built-in extension candidates: **{counts.get('bridge_builtin_extension', 0)}**",
        f"- Companion/automation tools: **{counts.get('companion_automation', 0)}**",
        "",
        "Detailed machine-readable rows are in [`mcp-tool-disposition.json`](mcp-tool-disposition.json).",
        "",
        "## Tool rows",
        "",
        "| Tool | Disposition | Target | Phase | Upstream replacement |",
        "|---|---|---|---|---|",
    ]
    for tool in tools:
        replacement = tool["upstreamReplacement"] or "—"
        lines.append(
            f"| `{tool['name']}` | `{tool['disposition']}` | `{tool['targetEndpoint']}` | "
            f"`{tool['migrationPhase']}` | {replacement} |"
        )
    MD_OUT.write_text("\n".join(lines) + "\n")

    print(f"Wrote {JSON_OUT} and {MD_OUT}")
    print(json.dumps({"uniqueTools": len(tools), "counts": counts}, indent=2))


if __name__ == "__main__":
    main()
