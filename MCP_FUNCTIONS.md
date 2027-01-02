# MCreatorMCP Tool Catalog

This document lists every MCP tool exposed by the MCreatorMCP plugin, grouped by functional category. Each entry includes the tool description, JSON input parameters, and historical or current verification notes. Early entries were verified in the `MCPTtest7` workspace (Neoforge 1.21.1, MCreator 2026.2 build 29418); newer entries identify their own workspaces. Current compatibility verification uses the pinned validated install selected through the controlled side-by-side migration workflow; authenticated GitHub latest-release detection is authoritative and does not mutate the baseline by default. For the full narrative of each test phase, see [`TEST_RESULTS.md`](TEST_RESULTS.md).

- **Legacy endpoint tools:** 184
- **Built-in MCP extension tools:** 122 (`mcpext_extension_info`, workspace/single-element validation, code regeneration, diagnostics, element-folder organization, backup/history, localization, workspace settings/mod-API, variable/tag/creative-tab metadata, application metadata, generator/workspace lifecycle and generator switching, workspace archive, element lifecycle, batch element lifecycle/search-and-replace, safe asset deletion, HUD/GUI creation, particle/sound asset creation, atomic texture-set creation, texture processing/model conversion/binding/animation helpers, worldgen/dimension helpers, AI/procedure helpers, projectile creation, recipe-chain orchestration, project/runtime configuration, high-level fishing/boss/projectile-wand/elemental-weapon/armor-set/armor-set-bonus/item-extension/treasure-structure/villager-economy/ore-material/material-progression orchestration, and export packaging tools)
- **Test workspace:** `MCPTtest7` (`/home/ubuntu/MCreatorWorkspaces/MCPTtest7`)
- **MCP endpoint:** `http://localhost:5175/mcp`
- **Health endpoint:** `http://localhost:5175/health`

---

## Table of Contents

- [Workspace Management](#workspace-management)
- [Element Discovery & Search](#element-discovery--search)
- [Generic Element Creation](#generic-element-creation)
- [Typed Element Creation — Java Edition](#typed-element-creation--java-edition)
- [Bedrock Edition Element Aliases](#bedrock-edition-element-aliases)
- [Bedrock Pack Tools](#bedrock-pack-tools)
- [Compound Element Workflows](#compound-element-workflows)
- [Element Lifecycle & Editing](#element-lifecycle--editing)
- [Procedure & Event Tools](#procedure--event-tools)
- [Advanced Mob AI & Code](#advanced-mob-ai--code)
- [Build-System Hooks](#build-system-hooks)
- [Texture, Model & Asset Tools](#texture-model--asset-tools)
- [Workspace Variables & Localization](#workspace-variables--localization)
- [Tags, Creative Tabs & Generators](#tags-creative-tabs--generators)
- [Build, Export, Deploy & CI](#build-export-deploy--ci)
- [Testing & In-Game Verification](#testing--in-game-verification)
- [Publishing](#publishing)
- [Datapack-Only Worldgen](#datapack-only-worldgen)
- [Log Streaming & Build Diagnostics](#log-streaming--build-diagnostics)

---

## Built-in MCreator MCP Extension Tools

These tools are registered into MCreator's built-in MCP server (default `http://localhost:3025/mcp`) through upstream `MCreatorMcpLoadedEvent`. They are intentionally prefixed with `mcpext_` and are not legacy-endpoint duplicates.

### `mcpext_extension_info`

**Description:** Report MCreatorMCP Extension bridge status, extension metadata, and whether a workspace is currently selected for built-in MCP use

**Parameters:**
No parameters.

**Verification:** **Test:** `scripts/test_builtin_mcp_bridge.py --require-workspace` with a workspace selected in MCreator's built-in MCP UI — **Result:** built-in MCP exposed 84 total tools, fifty-nine extension tools, no legacy duplicates, and the tool returned `workspaceSelected=true` with live workspace metadata

### `mcpext_validate_workspace`

**Description:** Validate the workspace selected for built-in MCP use, apply MCreator's safe automatic validation corrections where available, and return structured warnings for missing textures, invalid references, and generatable-element validation problems

**Parameters:**
No parameters.

**Result fields:**
- `valid` — true when no warnings remain
- `warningCount` / `warnings` — structured validation warnings
- `automaticCorrectionCount` / `automaticCorrections` — corrections applied by MCreator's validator; because these corrections can modify in-memory workspace data, this tool is intentionally not marked read-only

**Verification:** **Test:** invoke through `http://localhost:3025/mcp` on the clean MCreator 2026.3 compatibility workspace — **Result:** returned `valid=true`, `warningCount=0`, and `automaticCorrectionCount=0`; when a corrupted custom-drop probe was validated, it returned `valid=false` with `ValidationWorkspaceProbe: invalid reference CUSTOM:MissingThing in customDrop` and cleanup restored the clean workspace (`/tmp/pr35-reviewfix2-customdrop-validation.log`); malformed Blockly XML is also reported as invalid (`/tmp/pr35-reviewfix2-malformed-probe.log`). Custom sound references are validated against workspace sound events rather than mod elements: valid audio-fixture sounds pass, while `CUSTOM:definitely_missing_sound` is still reported (`/home/ubuntu/devin-evidence/sound-validation/sound-validation-probes.json`)

### `mcpext_validate_element`

**Description:** Validate one mod element in the workspace selected for built-in MCP use, apply MCreator safe automatic corrections where available, and return structured warnings.

**Parameters:**
- `elementName` (`string`, required) — exact mod element name

**Result fields:** `valid`, `warningCount`, `warnings`, `automaticCorrectionCount`, `automaticCorrections`, `elementName`, `elementType`

**Verification:** **Test:** validate clean `CompatStone`, a missing element, and a probe clone whose `customDrop` was deliberately corrupted through the legacy endpoint — **Result:** clean validation returned `valid=true` and missing element failed closed (`/tmp/pr35-reviewfix2-runtime.log`); corrupted clone returned `valid=false` with `invalid reference CUSTOM:MissingThing in customDrop`; cleanup restored one clean `CompatStone` (`/tmp/pr35-reviewfix2-customdrop-validation.log`); malformed Blockly XML is reported as invalid (`/tmp/pr35-reviewfix2-malformed-probe.log`). Custom sound references resolve against workspace sound events; `AudioRegEffect00003` validates clean with `CUSTOM:ar_effect_00003` (`/home/ubuntu/devin-evidence/sound-validation/final-validation-diagnostics.json`)

### `mcpext_regenerate_code`

**Description:** Regenerate generated code and resources for the workspace selected for built-in MCP use without starting a Gradle build, using MCreator's canonical regeneration sequence adapted for headless MCP operation.

**Parameters:** none

**Result fields:** `success`, `regeneratedCount`, `elementCount`, `lockedElementCount`, `staleDefinitionSavesSkipped`, `regenerationErrors`, `baseGenerationError`, `managedTagEntriesRemoved`, `filesReformattedCount`, `buildStarted`. `regeneratedCount` counts unlocked elements processed without a generation error; code-locked elements are counted separately because MCreator intentionally skips their generated code. If any element definition cannot be loaded, regeneration fails closed before generated files are removed. `staleDefinitionSavesSkipped` lists elements whose cached definitions changed during regeneration, so their newer editor-saved definitions were not overwritten.

**Verification:** **Test:** invoke on the one-element compatibility workspace after validation probes — **Result:** returned `success=true`, `regeneratedCount=1`, `elementCount=1`, empty `regenerationErrors`, no `baseGenerationError`, and `buildStarted=false`; generated initializer/source files existed and a final clean regeneration after probe cleanup also passed (`/tmp/pr35-reviewfix2-runtime.log`, `/tmp/pr35-reviewfix2-diagnostics.txt`)

### `mcpext_diagnose_build_errors`

**Description:** Scan a recent workspace run/build log selected for built-in MCP use and return categorized errors with suggested fixes

**Parameters:**
- `logName` (`string`, optional) — typed enum `LATEST`, `DEBUG`, `GRADLE`, or `CLIENT`; default `LATEST`
- `lines` (`integer`, optional) — number of log lines to scan, clamped to 1–1000; default 200

**Result fields:**
- `logFile` — absolute log path scanned
- `scannedLines` — number of tail lines read
- `errorCount` / `errors` — categorized findings with suggestions

**Verification:** **Test:** invoke with default arguments, `{"logName":"DEBUG","lines":50}`, and an over-limit line count through `http://localhost:3025/mcp` on the clean MCreator 2026.3 compatibility workspace — **Result:** all calls returned `errorCount=0`; the over-limit request was clamped and scanned the available 79 lines; the tool is marked read-only


### `mcpext_list_element_folders`

**Description:** List the workspace mod-element folder tree for the workspace selected for built-in MCP use

**Parameters:**
No parameters.

**Verification:** **Test:** invoke through `http://localhost:3025/mcp` after creating nested probe folders — **Result:** returned root `~` with `MCPFolderProbe` and nested `NestedProbe`; marked read-only

### `mcpext_create_element_folder`

**Description:** Create a mod-element organization folder in the workspace selected for built-in MCP use

**Parameters:**
- `folderName` (`string`, required) — one folder name; must not be a path or contain `/`
- `parentPath` (`string`, optional) — parent folder path; omit, empty, or `~` for root

**Result fields:** `created`, `alreadyExisted`, `folderPath`, `parentPath`

**Verification:** **Test:** create `MCPFolderProbe`, nested `NestedProbe`, then create `MCPFolderProbe` again — **Result:** first two calls created the expected paths; duplicate call returned `created=false` and `alreadyExisted=true`

### `mcpext_move_elements_to_folder`

**Description:** Move one or more existing mod elements into an organization folder in the workspace selected for built-in MCP use

**Parameters:**
- `elementNames` (`array[string]`, required) — exact element names; all must exist or no elements are moved
- `folderPath` (`string`, optional) — destination folder path; omit, empty, or `~` for root

**Result fields:** `movedCount`, `moved`, `folderPath`

**Verification:** **Test:** move `FolderProbeItem` into `~/MCPFolderProbe/NestedProbe`, attempt a missing element, then move it back to root — **Result:** valid moves returned `movedCount=1`; missing-element input failed before mutation with `Elements not found`


### `mcpext_create_backup`

**Description:** Create a synchronous local-history checkpoint for the workspace selected for built-in MCP use

**Parameters:**
- `backupName` (`string`, optional) — human-readable label; omit for a timestamped MCP label

**Result fields:** `created`, `noChanges`, `backupName`, and when a new checkpoint exists `checkpointName` and `hash`

**Verification:** **Test:** create a probe item, invoke this tool with `BackupBeforeRestore`, then invoke it again without further file changes — **Result:** first call returned `created=true` with a checkpoint hash; second call honestly returned `created=false` and `noChanges=true`. Because upstream `HistoryManager` expects localization keys, custom labels currently appear in MCreator local history with a `local_history.checkpoint.` prefix.

### `mcpext_list_backups`

**Description:** List local-history checkpoints for the workspace selected for built-in MCP use

**Parameters:** No parameters.

**Result fields:** `backupCount` and `backups` entries with `name`, `hash`, `timestamp`, and `timestampText`

**Verification:** **Test:** invoke before and after checkpoint creation — **Result:** the created checkpoint was listed first with its hash and timestamp; marked read-only

### `mcpext_restore_backup`

**Description:** Restore the selected workspace to a local-history checkpoint using MCreator's upstream safety flow: create a pre-revert checkpoint when needed, rewrite workspace files to the checkpoint state, reload the workspace window, and record the revert event. This tool is marked destructive.

**Parameters:**
- `backupName` (`string`, optional) — exact checkpoint name, exact hash, partial checkpoint name, or `latest`; default `latest`

**Result fields:** `restored`, `backupName`, `hash`

**Verification:** **Test:** create `BackupRestoreProbeItem` after the checkpoint, restore `BackupBeforeRestore`, then list mod elements — **Result:** restore returned `restored=true`; the post-checkpoint probe item disappeared while the checkpointed baseline item remained, and local history listed `Before revert` plus `Reverted to:` safety checkpoints

### `mcpext_compare_element_versions`

**Description:** Compare one mod element, including both workspace metadata and its stored `elements/*.mod.json` definition, between current state and local-history checkpoints

**Parameters:**
- `elementName` (`string`, required) — exact mod element name
- `version1` (`string`, optional) — `current`, `latest`, exact checkpoint hash, exact checkpoint name, or partial checkpoint name; default `current`
- `version2` (`string`, optional) — same values; default `latest` local-history checkpoint

**Result fields:** `elementName`, resolved `version1`/`version2`, checkpoint hashes when applicable, `differenceCount`, `differences`; difference paths are prefixed with `/workspaceMetadata` or `/definition`

**Verification:** **Test:** checkpoint a probe block, edit only its `hardness` definition property, then compare the checkpoint with `current` — **Result:** the tool returned `differenceCount=1` with `/definition/hardness changed: 1.0 -> 9.0`; a missing element returned a validation error. This verifies definition-only edits, not merely workspace metadata.


### `mcpext_get_localizations`

**Description:** Read workspace localization strings for one locale or all locales in the workspace selected for built-in MCP use; normalized locale input can target legacy stored keys such as `pt_BR` without creating parallel canonical keys

**Parameters:**
- `language` (`string`, optional) — locale such as `en_us` or `fr_fr`; omit for all languages

**Result fields:** `languageCount`/`keyCount`/`localizations` for all languages, or `language`/`entryCount`/`localizations` for one language

**Verification:** **Test:** read all languages and `en_us`/`fr_fr` probes — **Result:** the all-language response returned a snapshot with `languageCount=1` before probes; single-language reads returned exact localization maps; a missing language returned validation error. Marked read-only.

### `mcpext_add_language`

**Description:** Add a supported localization locale to the workspace selected for built-in MCP use, copying initial keys from an existing locale

**Parameters:**
- `languageCode` (`string`, required) — locale such as `en_us`, `pt_br`, or `zh_cn`; hyphenated forms such as `fr-FR` are normalized
- `copyFrom` (`string`, optional) — existing locale to copy initial entries from; default `en_us`

**Result fields:** `language`, `created`, `alreadyExisted`, optional `copiedFrom`, `entryCount`

**Verification:** **Test:** add `fr-FR`, repeat `fr_fr`, then try unsupported `xx_zz` — **Result:** the first call copied `en_us` and returned `created=true`; the repeat returned `created=false`/`alreadyExisted=true` without adding a misleading checkpoint; the unsupported locale returned validation error. A legacy uppercase `pt_BR` key was likewise treated as existing rather than duplicated, and could be used as a copy source.

### `mcpext_set_localization`

**Description:** Set a localization string in the workspace selected for built-in MCP use, using MCreator canonical default-locale propagation unless a specific existing locale is supplied

**Parameters:**
- `key` (`string`, required) — localization key
- `value` (`string`, required) — localized text; empty string is allowed
- `language` (`string`, optional) — existing locale to update; omit or use `en_us` for canonical default behavior

**Result fields:** `key`, `value`, `language`, `canonicalDefault`, `languageCount`

**Verification:** **Test:** set `mcpext.test.localized_key` to `Hello MCP` by default and `Bonjour MCP` in `fr_fr` — **Result:** `en_us` read back `Hello MCP`, `fr_fr` read back `Bonjour MCP`, and workspace cleanup restored the original one-language state. A normalized `pt-br` write also updated a legacy stored `pt_BR` map in place.


### `mcpext_update_workspace_settings`

**Description:** Update typed workspace metadata/settings in the workspace selected for built-in MCP use using MCreator's canonical settings-change/refactoring flow. Mod ID and generator changes are intentionally not exposed. Package moves that enter or leave one of their own nested packages are rejected because upstream directory copy/delete refactoring cannot perform them safely; Java package names are validated with `SourceVersion` plus control-character rejection.

**Parameters:** optional typed fields include `modName`, `version`, `description`, `author`, `websiteURL`, `license`, `credits`, `modPicture`, `modIcon`, `updateURL`, `modElementsPackage`, `serverSideOnly`, `requiredMods`, `dependencies`, `dependants`, and `mcreatorDependencies`. Empty strings clear optional text fields; arrays replace their corresponding sets.

**Result fields:** `updatedFields`, `changed`, `refactorNeeded`, `packageChanged`, `mcreatorDependenciesChanged`, `gradleCachesRebuildNeeded`, `settings`

**Verification:** **Test:** update description/version/author, repeat the same patch, and submit invalid values — **Result:** first patch changed the settings and upstream `query_workspace` read back the values; the repeat returned `changed=false`; empty version, a nested package move, and Java keyword package segment `class` returned validation errors without mutation.

### `mcpext_list_mod_apis`

**Description:** List MCreator API plugins/addons available for the selected workspace generator, including enabled state

**Parameters:** none

**Verification:** **Test:** query the NeoForge 2026.3 compatibility workspace — **Result:** returned `mcreator_link` with typed metadata and `enabled=false` before the positive enable/disable probe. Marked read-only.

### `mcpext_enable_mod_api` / `mcpext_disable_mod_api`

**Description:** Enable or disable an available MCreator API dependency in the selected workspace using canonical settings refactoring. Raw saved dependency IDs for APIs unavailable to the current generator are preserved unless the requested disable ID matches them; unrelated existing ID casing is also preserved so no-op operations cannot accidentally activate case-sensitive dependencies. Because canonical refactoring regenerates code and may require human acknowledgement for locked code, workspaces containing code-locked elements fail closed before mutation.

**Parameters:**
- `apiId` (`string`, required) — API ID available for the current generator; lookup is case-insensitive and canonicalized

**Verification:** **Test:** enable uppercase `MCREATOR_LINK`, list APIs, disable `mcreator_link`, then list again — **Result:** enable canonicalized to `mcreator_link`, reported dependency refactoring/cache rebuild, and changed enabled state to true; disable removed it and restored `enabled=false`. Unknown `not_an_api` returned validation error. A review regression probe injected unavailable raw ID `unavailable_review_api` through the legacy endpoint; enabling and disabling `mcreator_link` preserved it, and disabling `unavailable_review_api` removed only that ID. In a code-locked workspace, enable failed before mutation in 0.09 seconds and the built-in bridge remained responsive.

### `mcpext_update_variable`

**Description:** Update an existing workspace variable in the workspace selected for built-in MCP use with upstream-compatible type, scope, and initial-value validation. It does not duplicate the upstream variable add/remove tool. Unlike upstream's blank-as-omitted add behavior, an explicitly empty string is meaningful for string variables.

**Parameters:**
- `variableName` (`string`, required) — exact existing variable name
- `variableType` (`string`, optional) — replacement global variable type supported by the current generator; changing type resets the initial value to the type default unless `initialValue` is supplied
- `variableScope` (`string`, optional) — replacement non-local scope supported by the variable type
- `initialValue` (`string`, optional) — replacement initial value; logic accepts `true`/`false`/`1`/`0`, numbers must be finite numeric text, directions are validated against MCreator's direction data list, and strings are preserved as raw text. Types that do not support custom initial values ignore this input and report `initialValueIgnored=true`

**Result fields:** `variableName`, `variableType`, `variableScope`, `initialValue`, `updatedFields`, `changed`, `initialValueIgnored`

**Verification:** **Test:** create a number variable through the canonical upstream `variable` tool, update scope/value, submit invalid values, convert it to a string, then set an empty string — **Result:** positive mutation returned `GLOBAL_MAP`/`2.5` and exact updated fields; invalid number, blank type, and unsupported `LOCAL` scope failed before mutation; string conversion preserved `hello`; explicit empty string updated `initialValue` to `""`; cleanup removed the fixture (`/tmp/pr36-reviewfix-runtime.log`)

### `mcpext_delete_tag`

**Description:** Delete an existing workspace tag through MCreator's canonical workspace removal path, including its generated tag file when present. It does not duplicate the upstream tag create/update tool. Tags containing generator-managed entries are protected before mutation, matching MCreator's workspace editor; generators without tag coverage fail closed; and an explicit workspace mod-ID key is preferred over the canonical `mod:` alias when legacy exact keys exist.

**Parameters:**
- `tagType` (`string`, required) — writable upstream tag type such as `BLOCKS`, `ITEMS`, `ENTITIES`, `BIOMES`, or `FUNCTIONS`
- `tagResourcePath` (`string`, required) — exact tag resource path; a missing namespace defaults to `minecraft`, matching upstream tag behavior. Workspace-mod tags can use the mod ID or `mod` namespace

**Result fields:** `deleted`, `tagType`, `tagResourcePath`, `entriesRemoved`

**Verification:** **Test:** create a two-entry block tag through upstream `tag`, regenerate the workspace, then delete it through built-in MCP — **Result:** regeneration materialized `data/minecraft/tags/block/metadata_probe.json`; deletion returned `entriesRemoved=2`, removed the model entry, and deleted the generated file; missing tags, read-only types, and generator-managed tags failed closed without mutation; exact `compat20263:alias_probe` and canonical `mod:alias_probe` keys coexisted and were deleted independently (`/tmp/pr36-reviewfix-runtime.log`)

### `mcpext_list_creative_tabs`

**Description:** List custom creative tab elements and overridden element ordering in the workspace selected for built-in MCP use.

**Parameters:** none

**Result fields:** `tabElements`, `tabOrder`, `tabElementCount`, `orderOverrideCount`

**Verification:** **Test:** create a probe creative tab, assign two cloned blocks canonically, and reverse their explicit order — **Result:** the tool returned `CUSTOM:MetadataProbeTab` ordered as `[TabOrderProbeB, TabOrderProbeA]`; marked read-only (`/tmp/pr36-reviewfix-runtime.log`)

### `mcpext_update_creative_tab_order`

**Description:** Set or clear the explicit element ordering override for a custom creative tab using MCreator's canonical `CreativeTabsOrder` semantics. Element tab membership must be changed with the canonical mod element definition editor first; this tool intentionally does not mutate membership. Because an override defines the visible ordered contents, nonempty overrides must include every assigned element that produces creative-tab items; use an empty array to clear the override instead.

**Parameters:**
- `tabName` (`string`, required) — custom creative tab element name; `CUSTOM:` prefix optional
- `elementNames` (`array[string]`, required) — replacement ordered element names. Every element must exist, implement tab-contained behavior, and already include the tab in its `creativeTabs` definition; nonempty orders must include every assigned element that produces creative-tab items. An empty array clears the ordering override.

**Result fields:** `tabName`, `tabKey`, `elementNames`, `orderedCount`, `orderOverride`, `changed`

**Verification:** **Test:** reorder two assigned probe blocks, repeat the same order, submit duplicate/unassigned/incomplete/unknown inputs, then clear the override — **Result:** reorder returned `changed=true`; no-op returned `changed=false`; invalid inputs failed before mutation with specific errors; clearing returned `orderOverride=false`; cleanup restored only `CompatStone` (`/tmp/pr36-reviewfix-runtime.log`)

### `mcpext_create_hud_overlay`

**Description:** Create a canonical MCreator overlay element in the workspace selected for built-in MCP use using typed beginner-friendly label/image inputs. The helper constructs MCreator's real overlay/component objects, serializes them through MCreator's canonical generatable-element JSON path, runs normal validation/generation, and rolls the element back if canonical validation or generation fails. It is an extension convenience layer, not a bypass of upstream schema-driven element editing.

**Parameters:**
- `elementName` (`string`, required) — overlay mod-element registry name
- Quick label shorthand: `text`, `x`, `y`, `anchor`, `color`, `shadow`, and `center`; centered `TOP_CENTER` positioning is calculated automatically when coordinates are omitted
- `labels` (`array`, optional) — objects with `text`, optional `x`/`y`/`anchor`/`color`/`shadow`/`center`/`name`, and optional logic-returning `displayCondition` procedure reference
- `images` (`array`, optional) — objects with required screen-texture `texture`, optional `x`/`y`/`anchor`/`use1Xscale`/`center`, and optional logic-returning `displayCondition`
- `baseTexture` (`string`, optional) — existing screen texture used as the overlay background
- `priority` (`string`, optional) — one of `NORMAL`, `HIGH`, `HIGHEST`, `LOW`, `LOWEST`
- `overlayTarget` (`string`, optional) — MCreator screen target such as `Ingame`
- `displayCondition` (`string`, optional) — existing logic-returning procedure element controlling whether the overlay displays

**Result fields:** `created`, `elementName`, `elementType`, `overlayTarget`, `priority`, `componentCount`, `validationResults`

**Verification:** **Test:** create quick and rich overlays with a real logic-returning procedure, existing screen texture, explicit priority, and canonical read-back — **Result:** both creations succeeded with valid generated output; logic display conditions, texture references, anchor/centering, colors, and components were preserved; duplicate names, missing textures/procedures, invalid colors, non-procedure references, and non-logic procedures were rejected before mutation (`/tmp/pr37-aliasfix-runtime.log`)

### `mcpext_create_interactive_gui`

**Description:** Create a canonical interactive MCreator GUI element in the workspace selected for built-in MCP use with typed labels, images, buttons, image buttons, input/output slots, text fields, and checkboxes. The helper uses real MCreator GUI component objects and the canonical validation/generation path; it does not bypass upstream schema-driven element editing.

**Parameters:**
- `elementName` (`string`, required) — GUI mod-element registry name
- `width` / `height` (`integer`, optional) — GUI dimensions from 0 to 512; inventory GUIs normally use 176x166
- `type` (`integer`, optional) — `0` without slots or `1` with slots; inferred automatically from supplied slots when omitted
- Quick label shorthand: `text`, `x`, `y`, `anchor`, `color`, `shadow`, and `center`; component `x`/`y` values use MCreator WYSIWYG editor coordinates, while label/image `anchor` values align omitted axes in the fixed generated GUI. WYSIWYG coordinates are canvas positions on a fixed 427x240 editor canvas with the GUI panel centered in it, not panel-relative positions: a 176x90 panel starts at canvas (126,75), so a component intended at panel-relative (48,40) must be passed as canvas (174,115) — the generated screen then renders it at `leftPos+48`/`topPos+40` (verified against generated `GuiProbeGuiScreen` in `examples/gui-fluid-depth/`)
- `labels` / `images` (`array`, optional) — visual components with optional logic-returning `displayCondition` references
- `buttons` (`array`, optional) — objects with `text`, bounds, optional `name`, optional event-procedure `onClick`, and optional logic-returning `displayCondition`
- `imageButtons` (`array`, optional) — existing screen-texture buttons with optional hover texture, event-procedure `onClick`, and logic-returning `displayCondition`
- `inputSlots` / `outputSlots` (`array`, optional) — optional explicit nonnegative unique `id`, position, item/block `inputLimit`, and `disablePickup` as `true`, `false`, or a logic-procedure reference; `inputLimit` accepts `CUSTOM:`/`TAG:` references, datalist keys, workspace item/block-provider element names including snake-case aliases, and vanilla `minecraft:` IDs. Vanilla IDs are resolved through generator registry mappings so ambiguous legacy constants such as melon block versus melon slice select the correct entry. Blocks without item forms, such as nether portals, are rejected because they cannot match a placeable stack. Multi-item custom elements use exact suffixes such as `CUSTOM:MyArmor.helmet`; bare multi-item references and missing suffixes are rejected. Arbitrary external item IDs are rejected because MCreator's GUI slot templates cannot compile them as item expressions. `inputLimit` cannot be combined with a non-false `disablePlacement` procedure because the upstream generator's procedure branch replaces the item-filter branch. Automatic IDs avoid collisions and generated `input_slot_N`/`output_slot_N` names are reserved
- `textFields` / `checkboxes` (`array`, optional) — named interactive components; checkbox `isCheckedProcedure` must reference a logic-returning procedure
- `inventoryOffsetX` / `inventoryOffsetY` (`integer`, optional) — player inventory offset
- `renderBgLayer` (`boolean`, optional) — render the generated GUI background layer; creation is rejected before mutation if a same-name screen texture already exists, unless this is `false`
- `doesPauseGame` (`boolean`, optional) — pause the game while the GUI is open
- `onOpen`, `onTick`, `onClosed` (`string`, optional) — existing procedure element references

**Result fields:** `created`, `elementName`, `elementType`, `guiType`, `width`, `height`, `componentCount`, `validationResults`

**Verification:** **Test:** create a rich GUI with nine components, slots, item filtering, procedure-backed events, and logic conditions; create a component-name collision case — **Result:** canonical read-back preserved dimensions, slot IDs, snake-case custom item normalization, input/output behavior, component names, procedures, and logic references; generated slot names were reserved so a user label named `input_slot_0` was renamed safely; duplicate IDs, invalid names/types/dimensions/textures, malformed tags/external item IDs, incompatible procedure dependencies, preexisting GUI-background texture collisions, input-filter/placement-procedure conflicts, and non-logic checkbox procedures were rejected before mutation; melon/melon-slice registry disambiguation, custom-tool item providers, plus itemless-block, exact custom-suffix, and bare-alias validation passed; edge probes are in `/tmp/pr37-aliasfix-final-edge.log` (`/tmp/pr37-aliasfix-runtime.log`)

### `mcpext_create_particle_effect`

**Description:** Create a particle effect through MCreator's canonical schema-driven element pipeline. The helper validates the imported workspace particle texture, numeric ranges, render type, procedure return/dependency context, and preexisting generated-texture output collisions before storing, validating, and generating the element. A preexisting output is allowed only when it is byte-identical to the copied source or pixel-identical to the animated tile generation would write using MCreator's own `ImageIcon`/`ImageUtils`/`TiledImageUtils` conversion pipeline, which permits recreation after MCreator leaves equivalent generated textures behind.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new particle element
- `texture` (`string`, required) — imported workspace particle texture name, with or without the `.png` suffix
- `animate` / `frameDuration` (optional) — animated vertical-strip behavior and frame timing
- `width` / `height` (`number`, optional) — particle bounding-box dimensions
- `scale` (`number`, optional) — fixed visual scale from 0.1 to 4096; use either `scale` or `scaleProcedure`
- `scaleProcedure` (`string`, optional) — existing number-returning procedure using the particle scale dependency context
- `fixedScale`, `speedFactor`, `gravity`, `maxAge`, `maxAgeDiff`, `angularVelocity`, `angularAcceleration`, `canCollide`, `alwaysShow`, `emissiveRendering` (optional) — canonical particle physics/rendering settings with MCreator UI defaults and ranges
- `rotationProvider` (`string`, optional) — existing vector-returning procedure using the particle rotation dependency context
- `renderType` (`string`, optional) — `OPAQUE` or `TRANSLUCENT`; input is case-insensitive
- `additionalExpiryCondition` (`string`, optional) — existing logic-returning procedure using the particle expiry dependency context

**Result fields:** `created`, `elementName`, `elementType`, `texture`, `renderType`, `animated`, `scaleProcedure`, `fixedScale`, `validationResults`

**Verification:** **Test:** create an animated translucent particle using `bridge_sparkle.png`, inspect canonical element JSON, validate it, create particles backed by number/vector/logic procedures, submit duplicate/missing-texture/out-of-range/conflicting-scale/wrong-procedure-return-type inputs, attempt generation over a sentinel `texture_collision_particle.png`, regenerate the workspace, and build it directly — **Result:** creation returned canonical `texture=bridge_sparkle`/`renderType=TRANSLUCENT`, JSON preserved fixed scale/animation/physics values and procedure references, validation passed with zero warnings, all invalid inputs failed before mutation, overwrite of the sentinel texture was rejected without changing its bytes, equivalent stale non-animated and animated generated outputs allowed recreation after deletion while different outputs remained protected, regeneration succeeded, and direct workspace Gradle build passed (`/tmp/pr41-runtime-probe.log`, `/tmp/pr41-procedure-positive.log`, `/tmp/pr41-procedure-probe.log`, `/tmp/pr41-reviewfix2-probe.log`, `/tmp/pr41-workspace-build.log`)

### `mcpext_create_sound_event`

**Description:** Register a workspace sound event using MCreator's canonical `SoundElement` behavior. The helper validates a unique lowercase resource name and rejects different resource names whose generated Java registration identifiers collide when the active generator uses Java as its base language, copies one or more lowercase `.ogg` files into the workspace sounds folder without overwriting existing files, validates the sound category, and writes the canonical `subtitles.<soundName>` localization key. When `subtitle` is omitted, an existing translation for a recreated sound is preserved; an explicit empty subtitle intentionally clears it.

**Parameters:**
- `soundName` (`string`, required) — sound resource name using lowercase letters, digits, `_`, `/`, `.`, or `-`; it must start with a lowercase letter and be at most 64 characters
- `audioFiles` (`array[string]`, required) — one or more existing local lowercase `.ogg` files. Normalized target names must be unique and must not already exist in the workspace
- `category` (`string`, optional) — vanilla sound category such as `neutral`, `master`, `music`, `hostile`, or `ui`; lookup is case-insensitive and defaults to MCreator's first sound category
- `subtitle` (`string`, optional) — subtitle text stored at `subtitles.<soundName>` and in the sound element; omitting it preserves an existing translation, while an explicit empty string clears it

**Result fields:** `created`, `soundName`, `files`, `category`, `subtitle`, `localizationKey`, `copiedFiles`

**Verification:** **Test:** register generated Vorbis `.ogg` files as `bridge_tone` and `ambient/door`, inspect copied files/result metadata, submit duplicate/uppercase-sound-name/invalid-category/missing-audio inputs, attempt colliding `ambient.door` registration, recreate `preserved_tone` without a subtitle after seeding `Keep me`, create `cleared_tone` with an explicit empty subtitle after seeding `Clear me`, and regenerate the workspace — **Result:** valid sounds copied to the canonical sounds folder, category canonicalized to `master`, localization keys were canonical, invalid inputs failed before mutation or file copying where applicable, `collision_two.ogg` was not copied, `subtitles.preserved_tone` remained `Keep me`, `subtitles.cleared_tone` became empty, and regeneration succeeded (`/tmp/pr41-runtime-probe.log`). In a Bedrock addon workspace, both `ambient.door` and `ambient_door` were accepted and regenerated as distinct JSON sound keys because no Java sound registry is emitted (`/tmp/pr41-bedrock-sound-verification.log`)

### `mcpext_delete_sound_event`

**Description:** Delete a workspace sound event through canonical `SoundElement` removal. This typed lifecycle helper validates the lowercase sound resource name, generator sound support, canonical sound-file locations, writability, canonical `ReferencesFinder` sound usages, serialized element references, conservative generated or locked-source references including split namespace/path Java lookups scoped to the workspace mod namespace or its own simple or fully qualified `MODID` constant through valid Java whitespace/comments/parentheses and conditional expressions containing those references, and user-authored `sounds.json` event aliases before mutation. Generated `sounds.json`, generated sound-registry output, and subtitle localization output are not mistaken for independent references because canonical removal leaves subtitle localization intact; when the existing `sounds.json` entry is verifiably unmodified canonical output, deletion removes that entry and rolls it back if the sound deletion fails. Referenced sound events are rejected before mutation unless `force=true`. Files shared with another sound event are preserved instead of breaking the remaining event; exclusive existing `.ogg` files are byte-snapshotted and restored if deletion fails. Missing physical files do not prevent cleanup of sound metadata.

**Parameters:**
- `soundName` (`string`, required) — exact lowercase sound event resource name; it may include `_`, `/`, `.`, or `-` subject to the same canonical naming rules as `mcpext_create_sound_event`
- `force` (`boolean`, optional) — delete even when canonical or conservative references are found; omitted/false rejects referenced sound events before mutation

**Result fields:** common asset-deletion fields plus `soundName`, `category`, `missingFiles`, `preservedSharedFiles`, `sharedFileUsers`, `generatedSoundsJsonEntryRemoved`, and `localizationPreserved`

**Verification:** **Test:** create/delete/recreate the same sound event without a suffix change, reject missing/invalid names, reject deletion while a potion effect references the sound, force-delete a referenced sound and confirm validation then reports the broken reference, and delete metadata when the physical `.ogg` is missing — **Result:** 15/15 lifecycle probes passed, unreferenced deletion removed metadata plus the exclusive file, referenced deletion made no mutation, forced deletion was explicit and detectable, missing-file metadata cleanup succeeded, recreation reused the same sound name, a separate 6/6 shared-file probe proved the `.ogg` survives deletion of one co-owner but is removed with the last owner, and 28/28 review-edge probes proved canonical stale `sounds.json` entry removal, unrelated music-disc creation, vanilla/custom same-path disambiguation, split namespace/path Java reference blocking across valid Java formatting and conditional expressions while scoped away from dependency-mod constants, `sounds.json` event-alias blocking, foreign fishing-file preservation, continued exact-custom-reference blocking, and regeneration-clean fixture cleanup (`/home/ubuntu/devin-evidence/sound-lifecycle/lifecycle-probes.json`, `/home/ubuntu/devin-evidence/sound-lifecycle/shared-file-probe.json`, `/home/ubuntu/devin-evidence/sound-lifecycle/review-edge-probes.json`)

### `mcpext_create_projectile`

**Description:** Create a projectile element through MCreator's canonical schema-driven element pipeline. This is the typed built-in replacement for loose projectile automation, not a legacy duplicate registered into built-in MCP. It validates generator projectile support, concrete vanilla/custom projectile item or item-form-block references, sound references, numeric ranges, custom JAVA model/render-registration contracts, generator-specific projectile-renderer animation signatures, and entity textures, exact procedure return/dependency context, entity registry-name/generated-registration-field collisions including living-entity default projectiles, and duplicate element names before mutation. Creation uses the shared canonical generated-JSON validation/generation/history pipeline, dry-runs canonical generation before mutation, rejects generated-output overwrites, verifies written entity/renderer outputs against the canonical preview, and rolls back the element plus generated outputs if validation, generation, or output verification fails.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new projectile element
- `projectileItem` (`string`, required) — concrete projectile item or item-form block reference: MCreator datalist key, vanilla `minecraft:` ID, or custom item/block element; air, tags, external IDs, and generator-unmapped references are rejected
- `showParticles`, `igniteFire`, `disableGravity`, `disableDiscarding` (`boolean`, optional) — canonical projectile behavior flags; defaults are false
- `actionSound` (`string`, optional) — sound datalist key or `minecraft:` sound ID; omitted uses `entity.arrow.shoot`, while an explicit empty string selects no sound
- `power` / `damage` (`number`, optional) — finite values within MCreator's canonical projectile editor ranges; defaults 1 and 5
- `knockback` (`integer`, optional) — canonical editor range value; default 5
- `entityModel` (`string`, optional) — `Default` for the vanilla thrown-item renderer or an imported generator-compatible JAVA entity model class name. MCreator `.mcm` editor models fail closed because projectile generation requires the model Java class/render registration contract
- `customModelTexture` (`string`, optional) — existing workspace entity texture required for a custom JAVA `entityModel`, with or without `.png`; rejected for the default renderer
- `modelWidth` / `modelHeight` (`number`, optional) — finite canonical editor hitbox dimensions; default 0.5
- `onHitsBlock` / `onHitsPlayer` / `onHitsEntity` / `onFlyingTick` (`string`, optional) — existing non-returning procedure elements. Procedures must have generated dependency metadata and may only use dependencies available in the exact projectile event context

**Result fields:** `created`, `elementName`, `elementType`, normalized projectile behavior/model/sound/procedure metadata, `generatedOutputs`, `validationResults`

**Verification:** **Test:** create default, rich custom-model/procedure-backed, generator-convertible generic-model, and sound/item-alias projectiles through built-in MCP including `.png` entity-texture normalization; inspect canonical JSON, generated entity/renderer/model code, procedure calls, and built JAR entries; submit missing/blank/air/datalist-air/tag/external/custom-missing projectile items, numeric bound violations, custom-model/texture contradictions, missing Java models or unconvertible non-`T` generic entity models, missing/external/whitespace-only sounds, missing/wrong-type/returning/dependency-incompatible/uncompiled procedures, duplicate names, entity-name collisions, and living-entity default-projectile registry/registration-field collisions — **Result:** all 65/65 probes passed, positive canonical JSON preserved exact projectile fields and procedure references, generated NeoForge entity/model/texture classes were packaged in the JAR, invalid inputs failed before mutation, generated-output overwrite collisions failed before mutation and forced generated-output write failure rolled back atomically, and 22/22 cross-generator probes covered NeoForge 1.21.1 positive generation, direct `Projectile`-parameter model acceptance, and LivingEntity-model rejection plus datapack/addon unsupported-generator rejection before mutation (`/home/ubuntu/devin-evidence/projectile-helper/projectile-probes.json`, `/home/ubuntu/devin-evidence/projectile-helper/projectile-probes-final.log`, `/home/ubuntu/devin-evidence/projectile-helper/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/projectile-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/projectile-helper/crossgen-final.log`)

### `mcpext_create_texture_set`

**Description:** Create a batch of workspace textures atomically using MCreator's canonical texture folders and image handling. This is the typed built-in replacement for the loose legacy texture-set helper rather than a duplicate of upstream's single-texture primitive. Every entry is validated, decoded, resized, collision-checked, and encoded before any file is written. If any write fails, all files created by the batch are removed in reverse order and newly created empty parent directories are cleaned up. Existing `.png` or `.png.mcmeta` outputs are never overwritten.

**Parameters:**
- `textures` (`array`, required) — 1 to 64 texture definitions. Each entry requires:
  - `name` (`string`) — lowercase texture resource name without `/`, using letters, digits, `_`, `.`, or `-`; nested paths are rejected because MCreator's canonical texture lists scan only direct children of each texture-type folder. A single trailing `.png` suffix is accepted and removed
  - `type` (`string`) — `block`, `item`, `entity`, `effect`, `particle`, `screen`, or `other`, case-insensitive. `armor` is rejected because canonical armor textures use separate layer files; generator-unsupported types are rejected
  - exactly one of `sourcePath` (`string`) or `pngBase64` (`string`) — existing PNG file, base64 PNG bytes, or PNG data URI; input must have the PNG signature, decode successfully, and be at most 16 MiB
  - `width` / `height` (`integer`, optional) — output dimensions from 1 to 4096 pixels and at most 16,777,216 pixels per texture; the whole batch is also capped at 16,777,216 output pixels. Missing dimensions preserve the source dimensions; resizing uses MCreator's canonical `ImageUtils.resize` path
  - `animated` (`boolean`, optional) — write a canonical `.png.mcmeta` beside the PNG. Animated outputs must be vertical strips whose height is an exact multiple of their width and contain at least two frames
  - `frameTime` (`integer`, optional) — 1 to 10000 game ticks, default 1; valid only with `animated=true`
  - `frames` (`array[integer]`, optional) — explicit zero-based frame order with 1 to 256 entries, each within the strip frame count; valid only with `animated=true`
  - `interpolate` (`boolean`, optional) — vanilla animation interpolation flag; valid only with `animated=true`

**Result fields:** `created`, `createdCount`, `atomicRollback`, and `textures[]` entries containing canonical `name`, `type`, absolute `textureFile`, output `width`/`height`, `animated`, PNG `sha256`, and for animated entries `mcmetaFile`, `frameCount`, `frameTime`, optional `frames`, and optional `interpolate`

**Verification:** **Test:** create static item, animated block, and flat screen textures through built-in MCP; inspect generated PNG dimensions, canonical `.mcmeta` JSON, SHA-256 metadata, canonical type IDs, and generated JAR packaging; submit invalid names/types/source combinations/dimensions/animation metadata/collision inputs including nested names; force a second-file write failure after an earlier file was written — **Result:** positive batch creation succeeded, response type IDs were canonical (`item`, `block`, `screen`), the built JAR packaged both PNG and `.mcmeta`, all 27 final validation probes failed before mutation, normalized `.png`-suffix output collisions were rejected, and the forced write failure removed the earlier texture without filesystem drift (`/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.json`, `/home/ubuntu/devin-evidence/texture-set/canonical-generated-inspection-reviewfix.json`, `/home/ubuntu/devin-evidence/texture-set/workspace-build-reviewfix2.log`)

### `mcpext_process_texture`

**Description:** Process an existing workspace texture in place through MCreator's canonical texture folders and image handling. This is the typed built-in replacement for loose `processTexture` automation, not a legacy duplicate registered into built-in MCP. It validates the existing PNG, strict flat resource name, generator-supported texture type, output dimensions and input limits before mutation, applies operations in legacy-compatible canonical order (`resize`, then `pad`, then `recolor`, then `rotate`), validates compatibility of any existing Java-style animation metadata when the output dimensions change, writes through verified temporary-file replacement, and restores the original texture on failure.

**Parameters:**
- `textureName` (`string`, required) — existing lowercase flat texture resource name without `/`, using letters, digits, `_`, `.`, or `-`; a single trailing `.png` suffix is accepted and removed
- `textureType` (`string`, required) — `block`, `item`, `entity`, `effect`, `particle`, `screen`, or `other`, case-insensitive. `armor` and generator-unsupported types are rejected
- `operations` (`object`, required) — at least one of:
  - `resize` (`object`) — `width` and/or `height` from 1 to 4096 pixels; omitted dimensions preserve the current dimension, and output remains capped at 16,777,216 pixels
  - `pad` (`object`) — nonnegative `top`/`bottom`/`left`/`right` transparent padding, with at least one positive side and output within the same dimension/pixel limits
  - `recolor` (`object`) — `color` as `#RRGGBB` or `#AARRGGBB` plus `opacity` from 0 to 1; defaults match the legacy helper (`#FFFFFF`, `0.5`)
  - `rotate` (`number`) — finite degrees from -360 to 360 around the image center while preserving dimensions

**Result fields:** `processed`, `changed`, `atomicRollback`, canonical `textureName`/`textureType`, absolute `textureFile`, original/output dimensions, applied `operations`, `mcmetaPreserved`, and output PNG `sha256`

### `mcpext_generate_mcmeta`

**Description:** Generate or update canonical `.png.mcmeta` animation metadata for an existing workspace texture. This is the typed built-in replacement for loose `generateMcmeta` automation. It validates the existing PNG, strict flat resource name, generator-supported texture type, vanilla vertical-strip frame geometry, frame dimensions/count/order, and frame time before mutation, writes through verified temporary-file replacement, and restores the prior metadata state on failure. Bedrock addon generators reject this Java-specific metadata format even though generic image processing remains available.

**Parameters:**
- `textureName` (`string`, required) — existing lowercase flat texture resource name without `/`; a single trailing `.png` suffix is accepted and removed
- `textureType` (`string`, required) — `block`, `item`, `entity`, `effect`, `particle`, `screen`, or `other`, case-insensitive
- `frameTime` (`integer`, optional) — 1 to 10000 game ticks, default 1
- `interpolate` (`boolean`, optional) — vanilla animation interpolation flag
- `width` / `height` (`integer`, optional) — frame dimensions; each defaults to the texture width. Texture width must be an exact multiple of frame width, and texture height must be an exact multiple of frame height producing at least two frames. When width is explicit but height is omitted, the validated square-frame height is emitted so Minecraft does not default height to the full image height
- `frames` (`array[integer]`, optional) — explicit zero-based frame order with 1 to 256 entries, each within the strip frame count

**Result fields:** `generated`, `created`, `updated`, `changed`, `atomicRollback`, canonical texture metadata paths/names, texture and frame dimensions, `frameCount`, `frameTime`, optional `frames`/`interpolate`, and output metadata `sha256`

**Verification:** **Test:** resize/pad/recolor/rotate workspace textures in positive and combined-order cases; generate explicit/default/overwritten item and block `.png.mcmeta` files; process a strip with compatible existing metadata; submit missing/malformed PNGs, invalid names/types/armor, missing/empty/invalid operations, invalid resize/pad/recolor/rotate ranges, invalid frame times/indexes/geometry, incompatible or malformed existing metadata, schema omissions, and read-only files — **Result:** all 41 core probes plus 6/6 review-edge probes passed, positive outputs had canonical dimensions/pixels/metadata, invalid inputs failed before mutation, incompatible-metadata cases left PNG and `.mcmeta` bytes unchanged, oversized PNG dimensions were rejected before decode allocation, non-divisible horizontal animation geometry was rejected, width-only metadata emitted its validated height, a forced post-replacement byte-corruption probe restored the original texture hash, and 21/21 cross-generator probes covered NeoForge positive processing/metadata, datapack texture-type rejection, addon image processing support, and addon `.mcmeta` rejection (`/home/ubuntu/devin-evidence/texture-processing/texture-processing-probes.json`, `/home/ubuntu/devin-evidence/texture-processing/probes-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-processing/rollback-corruption-probe.json`, `/home/ubuntu/devin-evidence/texture-processing/reviewedge-probes.json`, `/home/ubuntu/devin-evidence/texture-processing/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/texture-processing/crossgen-final.log`)

### `mcpext_delete_texture`

**Description:** Delete a workspace texture through canonical texture-resource resolution. This is the typed built-in replacement for loose `deleteTexture` automation, not a legacy duplicate registered into built-in MCP. It validates generator-supported texture types, existing readable/writable regular files inside canonical texture folders, companion `.png.mcmeta` animation metadata and image-editor metadata, canonical `ReferencesFinder` element usages, serialized mod-element references, model texture mappings, workspace artwork settings, and conservative generated/locked-source references before mutation. Armor base names delete both canonical layer files together, while exact `*_layer_1`/`*_layer_2` names delete one layer. Referenced textures are rejected before mutation unless `force=true`; byte snapshots of the complete delete set are restored if deletion fails.

**Parameters:**
- `textureName` (`string`, required) — existing lowercase flat texture resource name without `/`; a trailing `.png` is accepted. For armor, use the base name for both layer files or an exact layer name for one layer
- `textureType` (`string`, required) — `block`, `item`, `entity`, `effect`, `particle`, `screen`, `armor`, or `other`, case-insensitive; generator-unsupported types are rejected
- `force` (`boolean`, optional) — delete even when canonical or conservative references are found; omitted/false rejects referenced assets before mutation

**Result fields:** `deleted`, `assetKind`, `assetName`, `forced`, `atomicRollback`, `referencesChecked`, canonical/conservative reference counts, optional reference examples, `deletedFiles`, `deletedFileCount`, `textureType`, and armor layer scope when applicable

### `mcpext_delete_model`

**Description:** Delete a workspace model through canonical model-resource resolution. This is the typed built-in replacement for loose `deleteModel` automation. It validates exact file-name and JSON/OBJ/Java/Bedrock/MCreator model type disambiguation, the complete canonical resource file set including OBJ `.mtl` and texture-mapping companions, writability and canonical locations, canonical `ReferencesFinder` element usages, serialized references, canonical model-parent references, and conservative generated/locked-source references before mutation. Generator-declared generated model outputs are deleted with the workspace resource after exact-mode validation: JSON output is compared against the appropriate raw or no-inline transformation, OBJ/MTL output against plain/reference/inline texture transformation behavior, Java output against the generator template plus upstream cleanup/formatting sequence, and Bedrock output byte-for-byte. User-modified generated copies are protected unless `force=true`. Generated copies of the asset itself are not mistaken for independent references, while renderer/element usages and persistent user-code blocks in generator-tracked regenerated sources still block deletion. Referenced models are rejected before mutation unless `force=true`; byte snapshots of the complete resource set are restored if deletion fails.

**Parameters:**
- `modelName` (`string`, required) — exact canonical model resource or Java class name; matching `.json`, `.obj`, `.java`, `.geo.json`, or `.mcm` suffixes are accepted
- `modelType` (`string`, optional) — `json`, `obj`, `java`, `bedrock`, or `mcreator`, used to disambiguate duplicate resource names
- `force` (`boolean`, optional) — delete even when references or user-modified generated model copies are found; omitted/false rejects them before mutation

**Result fields:** common asset-deletion fields plus `modelType` and `generatedJsonOutputRemoved`

### `mcpext_delete_animation`

**Description:** Delete a workspace Java animation through canonical animation-resource resolution. This is the typed built-in replacement for loose `deleteAnimation` automation. It validates the Java class identifier, existing writable animation resource inside the canonical animation folder, canonical `ReferencesFinder` element usages, serialized references, and conservative generated/locked-source references before mutation. Generated copies of the animation class itself are not mistaken for independent references, while entity/block/item bindings still block deletion. Referenced animations are rejected before mutation unless `force=true`; a byte snapshot is restored if deletion fails.

**Parameters:**
- `animationName` (`string`, required) — exact Java animation class name; a trailing `.java` is accepted
- `force` (`boolean`, optional) — delete even when canonical or conservative references are found; omitted/false rejects referenced assets before mutation

**Result fields:** common asset-deletion fields: `deleted`, `assetKind`, `assetName`, `forced`, `atomicRollback`, `referencesChecked`, reference counts/examples, `deletedFiles`, and `deletedFileCount`

**Verification:** **Test:** delete unreferenced block/armor textures with `.mcmeta` companions, unreferenced JSON/OBJ/Java/Bedrock models with companion files and generated copies, forced referenced models, and unreferenced animations; attempt deletion of referenced textures/models/animations, armor layer aliases in generated source, persistent user-code references in generator-tracked regenerated source, missing assets, invalid names/types, unsupported datapack texture types, user-modified generated JSON/OBJ/MTL/Java/Bedrock output, and unwritable generated-output parents; include malformed legacy-encoded JSON/Java sources in positive exact-copy deletion coverage, then regenerate and inspect the clean workspace — **Result:** all 32/32 core probes, 27/27 review-edge probes, 7/7 rollback/safety probes, and 8/8 raw-copy probes passed, referenced assets remained byte-identical before mutation, exact generated JSON/OBJ/Java/Bedrock copies, including leniently decoded malformed legacy-encoded JSON/Java copies, were removed with canonical models, modified generated copies required `force=true`, the unwritable-output case was preflighted without filesystem drift, a reflection unit test restored a partially deleted snapshot set, canonical regeneration removed orphaned generated animation copies, and 39/39 cross-generator probes passed across NeoForge 1.21.1, Java datapack, and Bedrock addon workspaces, including inline-transformed OBJ/MTL copies, addon pack-icon settings, removal of exact generated Bedrock copies, and protection of modified Bedrock copies (`/home/ubuntu/devin-evidence/asset-lifecycle/asset-probes-final.log`, `/home/ubuntu/devin-evidence/asset-lifecycle/asset-review-probes.json`, `/home/ubuntu/devin-evidence/asset-lifecycle/asset-rollback-probes.json`, `/home/ubuntu/devin-evidence/asset-lifecycle/raw-json-copy-probe.json`, `/home/ubuntu/devin-evidence/asset-lifecycle/cross-generator-probes.json`)

### `mcpext_get_asset_metadata`

**Description:** Inspect an existing workspace texture or model without modifying it. This is the typed built-in replacement for loose `getAssetMetadata` automation, not a legacy duplicate registered into built-in MCP. Texture metadata resolves generator-supported texture types, rejects ambiguous duplicate names unless `textureType` is explicit, applies canonical exact-armor-file-before-layer-pair resolution, and reports image dimensions, byte sizes, `.png.mcmeta` animation metadata, image-editor metadata, canonical armor layer pairs, and workspace-relative paths. Model metadata resolves exact canonical JSON/OBJ/Java/Bedrock/MCreator resources with optional type disambiguation, reports the complete companion resource set, refreshes MCreator's texture-mapping cache before reading disk state, and reports canonical texture mappings while preserving core metadata even when a mapping file is malformed.

**Parameters:**
- `assetName` (`string`, required) — existing texture or model resource name; matching `.png`, `.json`, `.obj`, `.java`, `.geo.json`, or `.mcm` suffixes are accepted
- `assetType` (`string`, required) — `texture` or `model`, case-insensitive
- `textureType` (`string`, optional) — `block`, `item`, `entity`, `effect`, `particle`, `screen`, `armor`, or `other`; valid only for textures and used to disambiguate duplicates or select generator-supported types
- `modelType` (`string`, optional) — `json`, `obj`, `java`, `bedrock`, or `mcreator`; valid only for models and used to disambiguate duplicate resource names

**Result fields:** `assetType`, canonical asset/model/texture type and names, absolute and workspace-relative paths, byte sizes, resource-file entries/counts, texture dimensions and companion metadata counts, armor layer scope/paths when applicable, model texture-mapping counts and mappings, and nonfatal `textureMappingError` when mapping parsing throws

### `mcpext_validate_model`

**Description:** Validate a standalone JSON or Wavefront OBJ model source without modifying the workspace. This is the typed built-in replacement for loose `validateModel` automation. JSON validation checks document structure, parent/resource-location syntax, texture object values and aliases, cuboid bounds/axis ordering and dimensions including vanilla zero-thickness flat geometry, rotations, face directions, texture references, UV shape and nonzero dimensions while allowing reversed endpoints for mirrored textures, cullface, and tint indexes. Texture variables that may be supplied or overridden through Minecraft's model-inheritance chain are reported as warnings rather than false structural errors. OBJ validation uses the canonical strict Wavefront parser, reports vertex/texture-coordinate/normal/face counts, and separately reports simple-cuboid conversion compatibility as a warning rather than marking otherwise valid OBJ geometry invalid.

**Parameters:**
- `sourcePath` (`string`, required) — path to a nonempty readable `.json` or `.obj` model file; relative paths resolve inside the selected workspace

**Result fields:** `valid`, `format`, absolute/workspace-relative path, byte size, structural counts, `issues`, and `warnings`; OBJ results also include strict-parser counts, `cuboidConversionCompatible`, and conversion face counts

**Verification:** **Test:** inspect existing textures with explicit and omitted types, duplicate block/item names, `.png.mcmeta` and editor metadata, exact armor textures alongside layer pairs, canonical armor pairs, malformed texture mappings, and canonical JSON model resources; validate positive JSON/OBJ models, direct and aliased texture references, inherited texture-variable warnings, malformed/trailing-content JSON, vanilla zero-thickness flat geometry, mirrored UV rectangles, missing parent/elements, invalid direction/axis/angle/degenerate-UV/resource-location input, untextured OBJ faces converted with default UVs, OBJ parser failures, conversion-incompatible geometry, missing/empty/unsupported paths, and cross-generator workspace variants — **Result:** all 59/59 core probes and 30/30 cross-generator probes passed, exact armor files correctly preceded layer pairs, malformed texture mappings still returned core metadata with zero stale cached mappings, unsupported datapack texture types were rejected before mutation, read-only validation left source bytes unchanged, and no legacy duplicates were registered (`/home/ubuntu/devin-evidence/asset-inspection/asset-inspection-probes.json`, `/home/ubuntu/devin-evidence/asset-inspection/asset-inspection-probes-final.log`, `/home/ubuntu/devin-evidence/asset-inspection/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/asset-inspection/cross-generator-probes-final.log`)

### `mcpext_create_json_model`

**Description:** Create a validated custom JSON cuboid model in MCreator's canonical model storage and optionally bind it atomically to an existing block or item. This is the typed built-in replacement for high-level custom-model creation/binding automation rather than a duplicate of upstream's primitive `import_model`: it generates schema-validated cuboid JSON, validates texture mappings and render targets before mutation, imports through MCreator's canonical JSON model path, writes the generator's canonical no-inline-textures resource output, verifies exact source/generated bytes, and rolls back created model files if import, resource generation, or binding fails.

**Parameters:**
- `name` (`string`, required) — lowercase flat JSON model resource name without `/`, using letters, digits, `_`, `.`, or `-`; nested paths are rejected because MCreator's canonical model lists scan direct model-folder children. A single trailing `.json` suffix is accepted and removed
- `parent` (`string`, optional) — lowercase model resource location, default `block/cube_all`; use `item/generated` for simple item-layer models. When explicit elements are omitted, common parent texture contracts are validated (`all` for cube_all, face keys for cube, `layer0` for item/generated)
- `textures` (`object`, required) — 1 to 64 texture-variable mappings. Keys use lowercase letters, digits, or `_`; values name existing workspace block textures and may omit or include one trailing `.png`
- `elements` (`array`, optional) — up to 128 cuboids. Each cuboid requires finite `from`/`to` vectors in the vanilla -16..32 range with positive dimensions, optional one-axis rotation using vanilla angles (-45, -22.5, 0, 22.5, 45), and 1 to 6 nonduplicated faces. Faces validate directions, defined texture keys, optional positive UV rectangles, UV rotations (0/90/180/270), cullface directions, and non-negative tint indexes
- `bindElementName` (`string`, optional) — existing unlocked Block or Item element. Binding uses canonical generated-JSON validation/generation with checkpoint rollback; blocks use JSON render type 2 and items use JSON render type 1 with `modelName:default`

**Result fields:** `created`, `modelName`, `modelResourceName`, `modelType`, `parent`, canonical source `modelPath`/`textureMappingPath`, generated `generatedModelPath`, `textureKeys`, `elementCount`, and when bound `bound`, `elementName`, `elementType`, `renderType`, and `validationResults`

**Verification:** **Test:** create a rotated two-cuboid model bound to `CompatStone` and an `item/generated` model bound to an item; inspect canonical source `.json`/`.json.textures`, generated no-inline-textures output, wrapper models, blockstate, and built JAR entries; submit invalid names, missing textures, undefined face keys, invalid geometry/rotation/UV input, duplicate directions, missing bind targets, collisions, incompatible parent texture contracts, `.geo` Bedrock-suffixed names, slab bindings whose generator-owned models ignore custom render types, item `#particle` mappings reserved by item wrappers, and forced unwritable-model-folder input — **Result:** positive block/item binding succeeded, generated output matched MCreator's canonical resource-copy transformation, all 16 final validation probes passed, the first model succeeded when the canonical models folder was absent, review-edge probes rejected `.geo`/slab/item-particle cases before mutation, the forced write failure was preflighted without filesystem drift, and a sentinel regular file at the canonical models path remained byte-identical while creation was rejected before generation (`/home/ubuntu/devin-evidence/json-model/json-model-probes-review2.log`, `/home/ubuntu/devin-evidence/json-model/item-binding-probe-review2.log`, `/home/ubuntu/devin-evidence/json-model/reviewfindings-probes-review2.log`, `/home/ubuntu/devin-evidence/json-model/canonical-generated-inspection-review2.json`, `/home/ubuntu/devin-evidence/json-model/workspace-build-review2.log`, `/home/ubuntu/devin-evidence/json-model/non-directory-path-probe.log`)

### `mcpext_convert_blockbench_model`

**Description:** Convert a validated Blockbench Java block/item cuboid model (`.bbmodel` or exported `.json`) into MCreator's canonical JSON model storage and optionally bind it atomically to an existing block or item. This is the typed built-in replacement for loose Blockbench conversion automation rather than a duplicate of upstream's primitive `import_model`: it validates bounded readable source JSON, cube-only geometry, supported rotations/UVs/faces, canonical texture variables, Blockbench texture-id/index/name/basename mappings, output collisions, and render targets before mutation. Native semantics are selected by the `.bbmodel` extension; exported `.json` input keeps exported object rotations and already-normalized UVs even if it carries project metadata. Native `.bbmodel` input is converted with Blockbench project semantics: single-axis array rotations use the element pivot/rescale flag (multi-axis rotations fail closed), UVs scale from the project resolution into Minecraft's 0-16 coordinate space, element types and face directions are validated before faces disabled with `texture: null` are skipped (as are cubes whose faces are all disabled), `enabled: false` faces omit explicit UVs, and explicit texture-id aliases take precedence over same-named canonical texture keys. Conversion delegates canonical model generation/import, `.json.textures` creation, generated no-inline-textures resource copying, byte verification, optional binding, and rollback to `mcpext_create_json_model`'s canonical pipeline.

**Parameters:**
- `sourcePath` (`string`, required) — absolute or workspace-relative readable `.bbmodel`/`.json` source, at most 1 MiB. The source must contain a nonempty top-level `elements` or `model.elements` array with no more than 128 total entries and at least one exportable cube
- `name` (`string`, required) — lowercase flat JSON model resource name without `/`, using letters, digits, `_`, `.`, or `-`; nested paths are rejected because MCreator's canonical model lists scan direct model-folder children
- `textures` (`object`, required) — 1 to 64 canonical texture-variable mappings. Keys use lowercase letters, digits, or `_`; values name existing workspace block textures and may omit or include one trailing `.png`
- `textureIdVariables` (`object`, optional) — up to 64 mappings from Blockbench texture ids/uuids, array indexes, names, or texture-file basenames to canonical texture-variable keys. Required for multi-texture sources whose faces use numeric Blockbench references; normalized duplicate aliases are rejected, and explicit aliases take precedence over same-named canonical keys
- `bindElementName` (`string`, optional) — existing unlocked Block or Item element to bind through the canonical generated-JSON validation/update pipeline

**Result fields:** all `mcpext_create_json_model` result fields plus `converted`, absolute `sourcePath`, `sourceElementCount`, `skippedElementCount`, `faceCount`, and `textureIdVariableCount`

**Verification:** **Test:** convert a rotated two-cuboid single-texture native Blockbench model bound to `CompatStone`, a two-texture model using numeric/index and name texture-id aliases, an exported JSON model carrying project metadata while preserving direct `#panel` references, object rotations, and unscaled UVs, a 32×32-resolution native model with disabled faces/cubes (including a fully disabled multi-axis cube), and a model whose explicit alias collides with a canonical texture key; inspect canonical source `.json`/`.json.textures`, generated no-inline-textures output, and generated JAR entries; submit missing/malformed/unsupported-extension/empty sources, non-cube elements, mirrored UVs, nonzero inflate, automatic box UVs, invalid rotations/UVs/faces/texture references, multi-axis native rotations, invalid UV resolutions, unmapped multi-texture references, invalid or duplicate normalized texture-id aliases, missing bind targets, existing/stale generated outputs, and forced unwritable-model-folder input — **Result:** all 83 final probes passed, canonical source/mapping/generated bytes matched the expected vanilla model conversion including native rotation/UV scaling, exported metadata preservation, disabled-face/multi-axis-cube skipping, and explicit-alias precedence, invalid inputs left model artifacts and bindings unchanged, the forced write failure rolled back without filesystem drift, and cross-generator probes passed 20/20 with NeoForge 1.21.1 positive conversion plus fail-closed datapack/addon rejection (`/home/ubuntu/devin-evidence/blockbench-model/blockbench-probes-reviewfix3.log`, `/home/ubuntu/devin-evidence/blockbench-model/blockbench-probes.json`, `/home/ubuntu/devin-evidence/blockbench-model/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/blockbench-model/canonical-reviewfix3-recheck.txt`, `/home/ubuntu/devin-evidence/blockbench-model/workspace-build-reviewfix3.log`)

### `mcpext_convert_obj_model`

**Description:** Convert a validated Wavefront OBJ source into a simple Minecraft cuboid JSON model in MCreator's canonical model storage and optionally bind it atomically to an existing block or item. This is the typed built-in replacement for the loose legacy `convertModel` helper rather than a duplicate of upstream's primitive `import_model`. Conversion is intentionally a bounding-cuboid approximation, not arbitrary mesh preservation: OBJ vertex coordinates are scaled by 16 into vanilla model units, the source surface directions determine which cuboid faces are emitted, texture coordinates are converted into non-tiled vanilla UV rectangles, and missing texture coordinates use full-face UVs. Before mutation it validates a bounded readable `.obj` source, finite vertex/texture/normal coordinates, positive and negative index references, 3-8 vertex faces, optional homogeneous vertex/texture weights, non-flat bounds inside the vanilla -16..32 cuboid range, degenerate faces/UVs, canonical texture variables, output collisions, generator support/copy targets, and render targets. Conversion delegates canonical model generation/import, `.json.textures` creation, generated no-inline-textures resource copying, byte verification, optional binding, and rollback to `mcpext_create_json_model`'s canonical pipeline.

**Parameters:**
- `sourcePath` (`string`, required) — absolute or workspace-relative readable `.obj` source, at most 1 MiB and 65,536 lines. Sources may contain at most 4,096 vertices, texture coordinates, normals, and faces; faces use positive absolute indexes (including valid forward references) or negative indexes relative to previously parsed entries. Homogeneous vertex weight `w=1` and finite texture-coordinate depth values are accepted; non-unit homogeneous vertex weights are rejected because they are outside the supported simple polygon conversion semantics
- `name` (`string`, required) — lowercase flat JSON model resource name without `/`, using letters, digits, `_`, `.`, or `-`; nested paths are rejected because MCreator's canonical model lists scan direct model-folder children
- `textures` (`object`, required) — 1 to 64 canonical texture-variable mappings. Keys use lowercase letters, digits, or `_`; values name existing workspace block textures and may omit or include one trailing `.png`
- `textureVariable` (`string`, optional) — texture-variable key used for emitted cuboid faces, default `all`; the key must exist in `textures`
- `parent` (`string`, optional) — lowercase parent model resource location, default `block/block` to match simple converted block cuboids
- `bindElementName` (`string`, optional) — existing unlocked Block or Item element to bind through the canonical generated-JSON validation/update pipeline

**Result fields:** all `mcpext_create_json_model` result fields plus `converted`, absolute `sourcePath`, `sourceVertexCount`, `sourceTextureCoordinateCount`, `sourceNormalCount`, `sourceFaceCount`, `texturedFaceCount`, `emittedFaceCount`, and `textureVariable`

**Verification:** **Test:** convert a full cube bound to `CompatStone`, a custom-bounds cube using positive/negative vertex/texture/normal indexes and optional coordinate weights, a weighted-edge UV rectangle, a source without texture coordinates, and a valid source whose absolute positive indexes forward-reference later vertex/texture/normal definitions across a non-comment backslash-continued face statement without a trailing-backslash comment consuming the next face, and a polygon whose first three vertices lie on a subdivided straight edge; inspect canonical source `.json`/`.json.textures`, generated no-inline-textures output, and generated JAR entries; submit missing/wrong-extension/empty/malformed sources, missing vertices/faces, invalid face arity or indexes, degenerate faces/UVs, flat or out-of-range bounds, tiled UVs, mixed textured/untextured face references, per-face collapsed UVs hidden by same-direction merging, non-unit homogeneous weights, malformed texture weights, invalid texture variables/names/parents/bind targets, existing/stale generated outputs, and forced unwritable-model-folder input — **Result:** all 45 final probes passed, canonical source/mapping/generated content matched the expected bounding-cuboid conversion including absolute forward-index and negative-index handling, weighted-coordinate validation, custom UV scaling, default full-face UVs, non-comment logically continued statements, and whole-polygon normal calculation; invalid inputs left model artifacts and bindings unchanged, the forced write failure rolled back without filesystem drift, and cross-generator probes passed 20/20 with NeoForge 1.21.1 positive conversion plus fail-closed datapack/addon rejection (`/home/ubuntu/devin-evidence/obj-model/obj-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/obj-model/obj-probes.json`, `/home/ubuntu/devin-evidence/obj-model/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/obj-model/canonical-generated-hashes.txt`, `/home/ubuntu/devin-evidence/obj-model/workspace-build-final.log`)

### `mcpext_bind_custom_model`

**Description:** Bind an existing canonical workspace JSON, OBJ, or Java model to an unlocked block or item through MCreator's generated-JSON validation/update pipeline. This is the typed built-in replacement for high-level `bindCustomModel` automation: it does not import, copy, or synthesize model assets (use canonical import/creation tools for asset creation); instead it validates the active generator's model-type support, canonical flat model names, model files, texture mappings and texture references, JSON geometry/texture-variable coverage including implicit/explicit vanilla parent contracts, OBJ geometry/material coverage, Java model generator compatibility and render-registration contract, render targets, generator-owned block bases, locked code, and reserved item `particle` mappings before mutation. Successful binds use canonical render types and `model:mapping` resource names for JSON/OBJ or the plain Java model class name for Java models, with checkpointed rollback if validation or generation fails.

**Parameters:**
- `elementName` (`string`, required) — existing unlocked Block or Item mod element. Non-block/item targets and generator-owned block bases whose templates ignore custom render types are rejected
- `modelName` (`string`, required) — existing canonical model name. JSON/OBJ names are lowercase flat resource names without `/`; a single matching file-extension suffix is accepted and removed, while an exact dotted canonical filename wins when both interpretations exist. Java names are canonical imported Java model class names beginning with `Model`, with optional `.java` suffix
- `modelType` (`string`, optional) — `json`, `obj`, or `java`; default `json`
- `textureMapping` (`string`, optional) — JSON/OBJ texture mapping name, default `default`. The mapping must exist exactly in the canonical `.textures` file; silent fallback to `default` is not accepted. Not valid for Java models

**Result fields:** `bound`, `elementName`, `elementType`, `modelName`, `modelType`, canonical `modelPath`, optional `textureMapping`, `modelResourceName`, canonical `renderType`, and `validationResults`

**Verification:** **Test:** bind canonical JSON/OBJ/Java models to block and item elements in all six type/target combinations; regenerate resources and inspect canonical workspace models, generated no-inline-textures JSON copies, OBJ/MTL resource copies, generated Java model source, and block/item wrapper models; submit missing/non-block-item/generator-owned targets, missing or malformed models, nested/uppercase/`.geo` names, invalid model types, Java texture mappings, unknown texture mappings, reserved item `particle` mappings, inherited vanilla-parent texture omissions, unassigned JSON variables or OBJ materials, missing/external texture references, empty OBJ geometry, Java class mismatch, incompatible Java source, and missing/private/wrong-signature Java render-registration contract — **Result:** all six positive binds used the expected canonical render types/resource names, leading-underscore and exact dotted canonical names resolved correctly, generated resources and wrappers matched generator templates, all 39 final probes passed, and invalid inputs left target render definitions unchanged (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`, `/home/ubuntu/devin-evidence/bind-model/bind-model-probes.json`, `/home/ubuntu/devin-evidence/bind-model/workspace-build-feature-review3.log`)

### `mcpext_import_animation`

**Description:** Import a Java model animation into the workspace's canonical `models/animations` folder through MCreator's canonical importer, without overwriting existing animations. This is the typed built-in replacement for loose `importAnimation` automation. Before mutation it validates generator Java-animation coverage, a readable non-empty `.java` source within the 1 MiB input limit, a parseable public animation class, a valid canonical Java class name, `AnimationDefinition`/`AnimationChannel` keyframe content, and at least one `AnimationDefinition` field; every such field must be public static and initialized to a non-null value so generated renderers in another package can access it safely. Source formatting is normalized before MCreator's class-name extraction, then the canonical importer strips imports/package declarations and applies MCreator's `Animations` prefix when the class name does not already contain `Animation`. Existing canonical animation names are rejected rather than overwritten, non-directory or unwritable canonical output paths are rejected before mutation, and partially created files/directories are removed on failure.

**Parameters:**
- `sourcePath` (`string`, required) — path to the `.java` animation source containing at least one public static initialized `AnimationDefinition` field and `AnimationChannel` keyframes

**Result fields:** `imported`, canonical `animationName`, original `sourceClassName`, `renamed`, `sourcePath`, canonical `path`, `subanimations`, and `subanimationCount`

**Verification:** **Test:** import fully qualified and import-based animation sources, a multi-subanimation source, and whitespace-formatted source; inspect canonical/default-package output and generated copies — **Result:** all positive imports exposed the expected subanimations, imports were restored by MCreator's generated-code import organizer, canonical renaming matched MCreator behavior, and malformed/private/package-private/uninitialized/collision inputs and a non-directory canonical output path failed without unintended mutation (`/home/ubuntu/devin-evidence/animation-import/animation-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/animation-import/canonical-generated-inspection.txt`)

### `mcpext_list_animations`

**Description:** List canonical workspace Java model animation resources through MCreator's canonical `Animation` resource parser. This is the typed built-in replacement for loose `listAnimations` automation. It is strictly read-only and returns structured inventory entries with the canonical animation name, file name, absolute path, workspace-relative path, file size, Java syntax status/error count, syntax-valid parsed `AnimationDefinition` subanimations/count, and raw recovered parser subanimations/count. Entries are sorted by canonical animation name for deterministic automation. Java sources with syntax errors report empty selectable subanimation lists even when the tolerant canonical parser recovered partial field names, so malformed or partially recoverable files cannot be mistaken for valid binding inputs; recovered parser output remains visible separately for diagnosis.

**Parameters:** none

**Result fields:** `animationCount` and `animations`; each entry contains `name`, `fileName`, `path`, `workspaceRelativePath`, `sizeBytes`, `syntaxValid`, `syntaxErrorCount`, `subanimations`, `subanimationCount`, `hasAnimationDefinitions`, `recoveredSubanimations`, and `recoveredSubanimationCount`. `subanimations` contains only syntax-valid definitions; `recoveredSubanimations` preserves the tolerant parser's raw partial recovery for diagnosis

**Verification:** **Test:** inspect an empty compatibility workspace, import two validly formatted fixture styles through `mcpext_import_animation`, compare repeated inventories, add a malformed Java animation resource directly as a fixture, verify byte-stable source files, delete resources through the canonical lifecycle tool, and repeat the inventory in NeoForge 1.21.1, Java datapack, and Bedrock addon workspaces — **Result:** 18/18 core probes and 12/12 cross-generator probes passed, output was structured and deterministic, valid fixtures exposed `PULSE`/`SHIFT` subanimations, unrecoverable malformed Java was isolated with zero selectable definitions, a recoverable trailing-syntax-error fixture exposed its partial `SHIFT` recovery only in diagnostic recovered metadata, a non-UTF-8 legacy comment fixture remained syntax-valid/selectable after lenient replacement decoding, source bytes did not change, a first-workspace-call history/workspace-file probe remained byte/state unchanged, no legacy `listAnimations` duplicate was registered into built-in MCP, and cleanup restored an empty inventory (`/home/ubuntu/devin-evidence/animation-list/animation-list-probes.json`, `/home/ubuntu/devin-evidence/animation-list/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/animation-list/read-only-first-call-probe.json`)

### `mcpext_bind_animation`

**Description:** Bind an existing canonical Java animation subanimation to an unlocked living entity, block, or item through MCreator's generated-JSON validation/update pipeline. The tool validates generator Java-animation coverage, the target element, the canonical animation resource, bare/`Class.FIELD`/`CUSTOM:Class.FIELD` subanimation references, duplicate bindings or explicit update mode (including fail-closed rejection of ambiguous pre-existing repeated rows), speed from 0 to 100, amplitude from 0 to 1000, walking semantics, procedure-controlled conditions, and living-entity synced-data conditions before mutation. A missing subanimation is inferred only when the animation class has exactly one subanimation. Living entities support walking/amplitude and either a logic-returning procedure condition or an existing boolean entity-data condition; block/item targets support logic-returning procedure conditions, must already use canonical JAVA custom-model render types (use `mcpext_bind_custom_model` first), and reject walking/amplitude input. Procedure conditions are compiled and must return logic using only the dependency context available to the target animation type. Successful bindings write canonical `CUSTOM:Class.FIELD` entries with checkpointed rollback. `updateExisting=true` migrates the matching existing binding in place instead of rejecting it as a duplicate; omitted condition inputs preserve the existing condition, while `clearCondition=true` explicitly removes it.

**Parameters:**
- `elementName` (`string`, required) — existing unlocked LivingEntity, Block, or Item mod element
- `animationName` (`string`, required) — canonical animation class name in `models/animations`, with optional `.java` suffix
- `subanimation` (`string`, optional) — bare field, `Class.FIELD`, or `CUSTOM:Class.FIELD`; required when multiple subanimations exist
- `speed` (`number`, optional) — playback speed 0-100, default `1`
- `walking` (`boolean`, optional) — walking animation flag for LivingEntity targets only, default `false`
- `amplitude` (`number`, optional) — walking amplitude 0-1000 for LivingEntity targets only, default `1`
- `conditionProcedure` (`string`, optional) — existing logic-returning procedure element controlling playback; mutually exclusive with `syncedDataCondition`
- `syncedDataCondition` (`string`, optional) — existing boolean entity-data property controlling a LivingEntity animation; mutually exclusive with `conditionProcedure`
- `clearCondition` (`boolean`, optional) — with `updateExisting=true`, remove both procedure and synced-data conditions
- `updateExisting` (`boolean`, optional) — update the existing binding for the same animation/subanimation instead of rejecting it as a duplicate, default `false`

**Result fields:** `bound`, `updatedExisting`, `elementName`, `elementType`, `animationName`, `subanimation`, canonical `animationReference`, `animationPath`, `speed`, LivingEntity-only `walking`/`amplitude`, effective-playback `conditionSource`, optional `conditionProcedure`/`syncedDataCondition`, optional condition-procedure return/dependency/warning metadata, `animationEntryCount`, and `validationResults`

**Verification:** **Test:** create an unconditional living-entity binding and update it in place to an entity-data-backed logic procedure; bind a walking animation with a boolean synced-data condition; bind block/item procedure conditions; inspect canonical JSON, generated procedures/renderers, and JAR classes; submit missing/non-procedure/wrong-return/wrong-dependency procedure inputs, invalid synced-data inputs, mutually exclusive or misplaced condition inputs, duplicate/update prerequisite failures, mutation-time rollback, ambiguous repeated binding rows, and externally mixed canonical procedure/synced state — **Result:** all 56 core probes and 22 review-edge probes passed, invalid inputs left element JSON unchanged, direct workspace builds passed, and a 306.566-second real-GPU video showed the entity-data-backed procedure gate enabling the scale keyframe animation after an RCON data toggle (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/animation-conditions/review-edge-probes.log`, `/home/ubuntu/devin-evidence/animation-conditions/canonical-generated-inspection-reviewfix.txt`, `/home/ubuntu/devin-evidence/animation-conditions/workspace-build-reviewfix2.log`, `/home/ubuntu/devin-evidence/animation-conditions/video-analysis.txt`)

### `mcpext_create_biome`

**Description:** Create a validated canonical biome element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is the typed built-in replacement for loose datapack-biome direct-file automation rather than a duplicate of upstream primitives: it validates generator biome support, ground/underground/underwater concrete blocks, colors, climate and numeric ranges, overworld/cave/Nether generation toggles, vanilla or custom tree settings, vanilla default features, ambient sound/particle references, structure-spawn enums, natural mob spawn entries, logical duplicates, and generated-output collisions before mutation. Creation uses a canonical no-write generator preview plus the shared generated-JSON validation/generation/history pipeline, verifies written biome/material-rule/tree outputs exist and semantically match the preview, checkpoints successful creation, and rolls back the new element and partial generated outputs if validation, generation, or output verification fails.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new biome element
- `displayName` (`string`, optional) — human-readable biome name; defaults to a readable form of `elementName`
- `groundBlock` / `undergroundBlock` / `underwaterBlock` (`string`, optional) — concrete block references using `Blocks.*` datalist keys, vanilla `minecraft:` IDs, or block-providing custom elements, including custom fluids for `fluidBlock`; tags, items, air, missing customs, and external namespaces are rejected. Defaults are grass/dirt, and omitted underwater blocks follow canonical behavior
- `skyColor`, `fogColor`, `grassColor`, `foliageColor`, `dryFoliageColor`, `waterColor`, `waterFogColor` (`string`, optional) — `#RRGGBB`, `#AARRGGBB` with ignored alpha, `0xRRGGBB`, or integer RGB values
- `rainingPossibility` (`number`, optional) — rain/downfall probability 0-1, default 0.5
- `temperature` (`number`, optional) — biome temperature -1 to 2, default 0.5
- `spawnBiome` / `spawnInCaves` / `spawnBiomeNether` (`boolean`, optional) — overworld surface, cave, and Nether generation toggles; defaults true/false/false on modded generators. Standalone datapack generators force these false because biome elements are not injected into vanilla dimensions, and explicit true values are rejected
- `genTemperature`, `genHumidity`, `genContinentalness`, `genErosion`, `genWeirdness` (`object`, optional) — overworld climate `{min,max}` ranges from -2 to 2; `genDepth` uses 0 to 1.5. Both bounds are required and must be ordered
- `treesPerChunk` (`integer`, optional) — 0-64, default 1; use 0 for no biome tree feature
- `treeType` (`string`, optional) — `vanilla` or `custom`, default `vanilla`
- `vanillaTreeType` (`string`, optional) — `Default`, `Big trees`, `Birch trees`, `Savanna trees`, `Mega pine trees`, or `Mega spruce trees`
- `minHeight` (`integer`, optional) — custom tree minimum height 0-32, default 7
- `treeStem` / `treeBranch` / `treeVines` / `treeFruits` (`string`, optional) — concrete custom-tree blocks; stem/branch are required for custom trees, vanilla trees reject these inputs, custom trees require a positive tree count, and vines/fruits also require a generator that emits and registers custom tree decorator types
- `defaultFeatures` (`array[string]`, optional) — generator-supported vanilla default feature names such as `Caves`, `Ores`, and `FrozenTopLayer`; omit for canonical defaults or pass an empty list for none. Duplicates and unsupported names are rejected
- `ambientSound`, `moodSound`, `additionsSound`, `music` (`string`, optional) — vanilla sound keys/IDs or existing custom sound elements; `moodSoundDelay` is 1-30000 ticks, default 6000
- `spawnParticles` (`boolean`, optional) — enable ambient particles, default false
- `particle` (`string`, optional) — vanilla particle datalist key/`minecraft:` ID or custom particle element; required when particles are enabled and invalid when they are disabled
- `particlesProbability` (`number`, optional) — 0-100 percent probability, default 0.5
- `structures` (`object`, optional) — canonical structure-spawn booleans plus `villageType` (`none`, `desert`, `plains`, `savanna`, `snowy`, `taiga`), `oceanRuinType` (`NONE`, `COLD`, `WARM`), and `spawnRuinedPortal` (`NONE`, `STANDARD`, `DESERT`, `JUNGLE`, `SWAMP`, `MOUNTAIN`, `OCEAN`, `NETHER`); omitted values keep canonical UI defaults
- `spawnEntries` (`array`, optional) — natural spawns. Each entry requires a spawnable vanilla/custom `entity` and `spawnType` (`monster`, `creature`, `ambient`, `axolotls`, `undergroundWaterCreature`, `waterCreature`, `waterAmbient`, or `misc`), with `weight` 1-1000, `minGroup`/`maxGroup` 1-128, ordered group bounds, and no duplicate entity/category pair

**Result fields:** canonical creation fields plus `displayName`, `spawnBiome`, `spawnInCaves`, `spawnBiomeNether`, `treesPerChunk`, `defaultFeatureCount`, `spawnEntryCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create an overworld biome with vivid colors, custom underground blocks, broad climate ranges, and a natural spawn entry; create a custom-tree biome with vines/fruits, particles, and a mood sound; inspect canonical JSON, generated biome/material-rule/tree JSON, decorator Java sources, and JAR entries; submit invalid block/color/climate/tree/feature/sound/particle/structure/spawn inputs, duplicate names, stale generated-output collisions, and a forced mutation-time write failure — **Result:** all 96 core probes plus 7 review-edge probes passed, invalid inputs left the workspace unchanged, forced mutation failure rolled back the element and generated outputs, Java datapack `26.3.x`/`1.21.1` cross-generator probes passed 31/31 including datapack spawn-flag and decorator rejection, Bedrock addon rejected biome creation before mutation, direct workspace Gradle build passed, generated outputs were packaged into the JAR, RCON `/locate biome` found the registered biome, and real-GPU visual capture showed the vivid custom surface and sky in-world (`/home/ubuntu/devin-evidence/biome-helper/biome-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/workspace-build-feature-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/jar-inspection-reviewfix2.txt`, `/home/ubuntu/devin-evidence/biome-helper/verify-locate-biome-far.jsonlog`, `/home/ubuntu/devin-evidence/biome-helper/verify-inworld-visual.jsonlog`)

### `mcpext_create_structure`

**Description:** Create a validated canonical worldgen structure element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is the typed built-in replacement for loose datapack-structure automation rather than a duplicate of upstream primitives: it validates generator structure support, flat canonical structure-resource names, optional `.nbt`/`.mcstructure` import files, biome or biome-tag restrictions, ignored-block processor references, generation step/terrain adaptation/projection choices, structure-set spacing and separation, start-height ranges, jigsaw size and center-distance limits, additional pool definitions, logical resource collisions, and generated-output collisions before mutation. Structure files are never overwritten unless `overwriteStructureFile=true`; creation uses MCreator's canonical generated outputs, verifies the outputs were actually written and semantically match the no-write generation preview, checkpoints successful creation, and rolls back the new element plus any copied or overwritten structure file if copy, validation, generation, or output verification fails.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new structure element
- `structure` (`string`, optional) — lowercase flat structure resource name without extension, using letters, digits, `_`, `.`, or `-`; defaults to the snake_case registry name. Nested paths are rejected because MCreator scans direct structure-folder children
- `structureFile` (`string`, optional) — existing local `.nbt` or `.mcstructure` file to import as the main structure resource; the extension must match the active generator platform. Without this, `structure` must already exist in the workspace
- `overwriteStructureFile` (`boolean`, optional) — allow replacing an existing structure resource file when `structureFile` is supplied; default false
- `biomes` (`array[string]`, required) — vanilla biome names/`minecraft:` IDs, custom biome references, or exactly one biome tag such as `#minecraft:is_overworld`; tags cannot be mixed with individual biomes
- `spacing` / `separation` (`integer`, optional) — structure-set spacing 1-4096 and separation 0-4095; separation must be smaller than spacing, defaults 5/2
- `generationStep` (`string`, optional) — generator-supported world generation step such as `SURFACE_STRUCTURES`
- `surfaceDetectionType` (`string`, optional) — heightmap used when `useStartHeight` is false: `WORLD_SURFACE_WG`, `WORLD_SURFACE`, `OCEAN_FLOOR_WG`, `OCEAN_FLOOR`, `MOTION_BLOCKING`, or `MOTION_BLOCKING_NO_LEAVES`
- `useStartHeight`, `startHeightProviderType`, `startHeightMin`, `startHeightMax` (optional) — explicit randomized start height using `UNIFORM`, `BIASED_TO_BOTTOM`, `VERY_BIASED_TO_BOTTOM`, or `TRAPEZOID`; heights are limited to -64..320 and must be ordered when enabled
- `terrainAdaptation` (`string`, optional) — `none`, `beard_thin`, `beard_box`, `bury`, or `encapsulate`
- `projection` (`string`, optional) — main template projection `rigid` or `terrain_matching`
- `ignoredBlocks` (`array[string]`, optional) — concrete vanilla/custom block references ignored by the main structure processor; defaults to `Blocks.STRUCTURE_BLOCK`, and an explicit empty list ignores no blocks
- `size` (`integer`, optional) — jigsaw size 0-20, default 1
- `maxDistanceFromCenter` (`integer`, optional) — 1-128, capped at 116 unless terrain adaptation is `none`; default 64
- `jigsawPools` (`array`, optional) — additional pools. Each pool requires a lowercase flat `poolName`, nonempty `parts`, optional `fallbackPool` (`empty` normalizes to `minecraft:empty`; non-empty values must reference the root or additional template pool generated by this structure or an existing workspace structure, such as `<element_registry>` or `<element_registry>_<pool_name>`), and each part requires an existing workspace `structure` plus optional `weight` 1-150, `projection`, and part-specific `ignoredBlocks`

**Result fields:** canonical creation fields plus `structure`, `structureFileImported`, `structureFileOverwritten`, `projection`, `generationStep`, `spacing`, `separation`, `jigsawPoolCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create simple/tag-restricted/jigsaw structures with imported structure resources, inspect canonical/generated JSON and byte-identical resource copies, overwrite and restore a structure resource explicitly, submit duplicate/naming/file/resource/biome/block/numeric/enum/jigsaw negative cases, reject stale generated-output collisions before copying, and force a mutation-time missing generated output — **Result:** all 80 probes plus 17 review-edge probes passed, invalid inputs left elements/resources unchanged, explicit overwrite behavior round-tripped bytes, forced mutation failure removed the element/copied NBT/partial generated outputs, modern generator-mapped vanilla biome IDs resolved correctly, explicit vanilla biome IDs were not shadowed by custom biome names, unresolved/external fallback pools were rejected before mutation, cross-generator probes passed on Java datapacks and rejected unsupported Bedrock addons before mutation, direct workspace Gradle build passed, generated structures were packaged into the JAR, `/locate structure` found the registered structures, and a real-GPU in-world capture showed the heightmap-projected generated structure (`/home/ubuntu/devin-evidence/structure-helper/structure-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/structure-helper/structure-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/structure-reviewedge-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/workspace-build-feature.log`, `/home/ubuntu/devin-evidence/structure-helper/jar-inspection.txt`, `/home/ubuntu/devin-evidence/structure-helper/locate-structures-rcon.log`, `/home/ubuntu/devin-evidence/structure-helper/verify-inworld-visual.jsonlog`)


### `mcpext_create_dimension`

**Description:** Create a validated canonical dimension element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is the typed built-in replacement for loose datapack-dimension direct-file automation rather than a duplicate of upstream primitives: it validates generator dimension support, world-generation type, concrete terrain/fluid blocks, individual vanilla or custom surface/cave biome references, noise/aquifer/ore-vein settings, dimension-effect support, colors, dimension-type behavior, coordinate scale, infiniburn tags, numeric ranges, spawn-light consistency, and generated-output collisions before mutation. Creation uses a canonical no-write generator preview plus the shared generated-JSON validation/generation/history pipeline, verifies written dimension/dimension-type/timeline outputs exist and semantically match the preview, checkpoints successful creation, and rolls back the new element and partial generated outputs if validation, generation, or output verification fails. Optional portal generation is validated for complete Java-generator portal block, teleporter, igniter, model, texture, particle, sound, and collision behavior before mutation; generators without complete portal output are rejected.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new dimension element
- `worldGenType` (`string`, optional) — `normal`, `nether`, `end`, or `void`, default `normal`; canonical labels such as `Normal world gen` are also accepted
- `mainFillerBlock` / `fluidBlock` (`string`, optional) — concrete block references using `Blocks.*` datalist keys, vanilla `minecraft:` IDs, or block-providing custom elements, including custom fluids for `fluidBlock`; tags, wildcard/tag-mapped entries, items, air, missing customs, external namespaces, and custom elements whose names contain dots are rejected because MCreator treats dots in `CUSTOM:` references as block-variant separators. Defaults are stone/water
- `biomes` (`array[string]`, required) — individual vanilla biome names/`minecraft:` IDs or custom biome element references; tags, duplicates, missing references, and external namespaces are rejected
- `caveBiomes` (`array[string]`, optional) — additional cave biome references using the same forms as `biomes`
- `seaLevel` (`integer`, optional) — -1024 to 1024, default 63
- `generateOreVeins` / `generateAquifers` (`boolean`, optional) — canonical noise-generation toggles, default true where supported. `generateAquifers=false` is rejected before mutation on legacy generators whose templates always emit `aquifers_enabled=true`
- `horizontalNoiseSize` / `verticalNoiseSize` (`integer`, optional) — one of 1, 2, or 4, matching the canonical dimension editor; defaults 1/2
- `useCustomEffects` (`boolean`, optional) — use custom visual effects. Modern data-driven generators emit dimension-type attributes/timelines directly; legacy formats that reference custom effect Java output require a generator that emits and registers that output, otherwise creation is rejected before mutation
- `defaultEffects` (`string`, optional) — `overworld`, `the_nether`, or `the_end` when custom effects are disabled, default `overworld`; `nether`/`end` aliases are accepted
- `hasClouds`, `cloudHeight`, `skyType`, `airColor`, `sunHeightAffectsFog`, `hasFog` (optional) — canonical custom visual-effect controls. `cloudHeight` is -2032 to 2031, `skyType` is `NORMAL`, `NONE`, or `END`, and `airColor` accepts `#RRGGBB`, `#AARRGGBB` with ignored alpha, `0xRRGGBB`, or integer RGB text
- `canRespawnHere`, `ambientLight`, `doesWaterVaporize`, `hasFixedTime`, `fixedTimeValue`, `coordinateScale`, `infiniburnTag` (optional) — dimension-type behavior. `ambientLight` is finite 0-1, `fixedTimeValue` 0-24000, `coordinateScale` finite 0.01-1000, and `infiniburnTag` is a valid namespaced tag without `#`, default `minecraft:infiniburn_overworld`
- `bedWorks`, `hasSkyLight`, `imitateOverworldBehaviour`, `piglinSafe`, `hasRaids` (`boolean`, optional) — canonical gameplay/environment toggles
- `minMonsterSpawnLightLimit`, `maxMonsterSpawnLightLimit`, `monsterSpawnBlockLightLimit` (`integer`, optional) — 0-15 each, defaults 0/7/0; minimum must not exceed maximum
- `enablePortal` (`boolean`, optional) — generate the canonical portal block/shape/teleporter outputs on Java mod generators, default false
- `enableIgniter` (`boolean`, optional) — generate the portal igniter item when portal generation is enabled, default true; generated igniters are placed in the vanilla tools creative tab
- `portalFrame` (`string`, optional) — concrete portal-frame block using the same supported block-reference forms as terrain blocks, default obsidian
- `igniterName` / `igniterRarity` (`string`, optional) — igniter display name and `COMMON`/`UNCOMMON`/`RARE`/`EPIC` rarity
- `portalLuminance` (`integer`, optional) — portal light emission from 0 to 15, default 11
- `portalParticle` / `portalSound` (`string`, optional) — generator-supported vanilla/custom particle and sound references, defaults `portal` and `block.portal.ambient`
- `portalTexture` / `igniterTexture` (`string`, optional) — existing simple workspace block/item texture names required when the corresponding portal outputs are generated

**Result fields:** canonical creation fields plus `worldGenType`, `useCustomEffects`, `biomeCount`, `caveBiomeCount`, `enablePortal`, `enableIgniter`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create minimal, custom-effect, custom-biome/cave-biome, fixed-time/gameplay-behavior, Nether-like, End-like, and Void dimensions; create default/custom/no-igniter portal dimensions; inspect canonical JSON, generated dimension/dimension-type/timeline/portal outputs, and packaged JAR entries; submit invalid biome/block/tag/texture/frame/particle/sound references, duplicate biomes/elements, malformed colors/tags, invalid world-generation/effect/rarity choices, numeric range violations, inverted spawn-light limits, unsupported dotted custom block references, disabled-igniter setting mismatches, stale generated-output collisions, and forced mutation-time output write failures — **Result:** prior dimension coverage passed 87/87 core probes, 25/25 review-edge probes, and 41/41 cross-generator probes; portal coverage passed 70/70 core probes and 19/19 cross-generator probes. Invalid inputs left the workspace unchanged or rolled back completely, forced mutation failure removed element/generated outputs, NeoForge `1.21.1` generated complete portal outputs, Java datapack/Bedrock generators rejected incomplete or unsupported portal output before mutation, direct workspace Gradle builds passed, generated portal/dimension outputs were packaged into the JAR, RCON proved a player transitioned into `compat20263:portal_visual_proof` through the generated portal, and real-GPU visual capture showed the generated portal in purple custom-dimension terrain (`/home/ubuntu/devin-evidence/dimension-portal/portal-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/dimension-portal/canonical-reviewfix-inspection.txt`, `/home/ubuntu/devin-evidence/dimension-portal/jar-inspection.txt`, `/home/ubuntu/devin-evidence/dimension-portal/walk-validation-rcon.log`, `/home/ubuntu/devin-evidence/dimension-portal/verify-inworld-visual.jsonlog`)

### `mcpext_create_ore_feature`

**Description:** Create a validated canonical ore feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is the typed built-in replacement for loose datapack-ore direct-file automation rather than a duplicate of upstream primitives: it validates the ore block, replacement block tag against active-version vanilla block-tag data or workspace tags, vein size, air-exposure discard chance, per-chunk count, canonical-editor absolute height range/distribution, generation step, individual vanilla or custom biome restrictions, generator biome-attachment output support, and generated-output collisions before mutation. Creation builds canonical Feature Blockly XML containing an ore feature plus count/in-square/height/biome placement, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, verifies written configured/placed feature and biome-modifier outputs exist and semantically match the preview, checkpoints successful creation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy datapack direct-file behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new ore feature element
- `oreBlock` (`string`, optional) — concrete ore block using a `Blocks.*` datalist key, vanilla `minecraft:` ID, or custom block element; tags, wildcard entries, missing custom blocks, and external namespaces are rejected, default iron ore
- `targetTag` (`string`, optional) — lowercase vanilla replacement tag such as `stone_ore_replaceables`/`minecraft:stone_ore_replaceables` or an existing workspace block tag in the mod namespace (`mod:` alias or explicit mod namespace); external namespaces, unknown vanilla block tags, item-only vanilla tags, and missing custom tags are rejected, default `stone_ore_replaceables`
- `veinSize` (`integer`, optional) — 1-64, default 9
- `discardChanceOnAirExposure` (`number`, optional) — finite 0-1, default 0
- `countPerChunk` (`integer`, optional) — constant ore placement attempts per chunk from 1-64, default 10
- `minY` / `maxY` (`integer`, optional) — absolute Y bounds from -2032 to 2031, defaults 0/64; `minY` must not exceed `maxY`
- `heightDistribution` (`string`, optional) — `uniform` or `triangular`, default `uniform`
- `generationStep` (`string`, optional) — canonical generation-step key supported and mapped by the active generator, default `UNDERGROUND_ORES`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage. Tags, duplicates, missing references, and external namespaces are rejected

**Result fields:** canonical creation fields plus `oreBlock`, `targetTag`, `veinSize`, `discardChanceOnAirExposure`, `countPerChunk`, `minY`, `maxY`, `heightDistribution`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, custom-block/triangular/restricted, workspace-block-tag, dense visual, and duplicate-name ore features; inspect canonical XML/JSON, generated configured/placed feature and NeoForge biome-modifier JSON, and packaged JAR entries; submit invalid block/tag/biome/type/distribution/generation-step references, malformed names, numeric-range violations, inverted heights, duplicate elements, stale generated-output collisions, and forced mutation-time generation failures — **Result:** all 90 final probes and 32 cross-generator probes passed, invalid inputs left the workspace unchanged or rolled back completely, forced mutation failure removed element/generated outputs, `neoforge-1.21.1` generated valid feature output, modern `datapack-26.3.x` and legacy `datapack-1.21.1` were rejected because they do not attach feature elements to biomes, and Bedrock addons were rejected before mutation, direct workspace Gradle build passed, RCON replacement scans proved generated redstone ore in natural terrain, and real-GPU in-world capture showed dense visible redstone ore (`/home/ubuntu/devin-evidence/ore-feature/ore-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/ore-feature/jar-inspection.txt`, `/home/ubuntu/devin-evidence/ore-feature/worldgen-rcon-verification-final.log`, `/home/ubuntu/devin-evidence/ore-feature/verify-inworld-visual-final.jsonlog`)

### `mcpext_create_block`

**Description:** Create a configurable basic block through MCreator's canonical schema-driven generated-JSON validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator block support, collision-free element and runtime block/item registry names, existing workspace textures, the supported ordinary/full-cube plus Stairs/Slab/Fence/Wall/Pane block-base subset, creative-tab/sound/map-color/note-instrument references, canonical editor numeric ranges, item-only settings when block items are disabled, external-loot versus custom-drop consistency, unbreakable versus strength-value consistency, concrete non-air/non-tag generator-supported custom drops, shaped-base gravity/waterlogging/connected-side and face-texture applicability, canonical shaped-base transparency defaults, armor runtime-alias-aware suffixed multi-item provider collisions, and existing generated outputs before mutation. It creates one canonical block element, semantically verifies generated Java/JSON outputs against canonical generation previews while accounting for MCreator's dry-run self-reference placeholder, and rolls back the created element atomically on failure. Inventories, energy/fluid storage, custom geometry binding, world generation, and procedure wiring intentionally remain available through focused composition tools. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new block element; runtime IDs use `<modid>:<registry_name>`
- `texture` (`string`, required) — existing simple workspace block texture used for every face unless face-specific textures are supplied, without `.png`
- `displayName` (`string`, optional) — single-line human-readable block name, maximum 256 characters; defaults to a readable form of `elementName`
- `textureTop`, `textureLeft`, `textureFront`, `textureRight`, `textureBack` (`string`, optional) — face-specific existing workspace block textures
- `particleTexture` (`string`, optional) — existing workspace block texture for particles; defaults to `texture`
- `itemTexture` (`string`, optional) — existing workspace item texture overriding the generated block-item icon; requires `hasBlockItem=true`
- `blockBase` (`string`, optional) — `Stairs`, `Slab`, `Fence`, `Wall`, or `Pane`; omit for a normal full cube. Shaped bases reject gravity, waterlogging, connected sides, and face textures their generated models cannot render: `textureLeft`/`textureRight`/`textureBack` for every shaped base, `textureTop`/`textureFront` for Fence/Wall, and `textureFront` for Pane. Stairs/Slab use `textureFront` as the shared side texture; Fence/Wall default to transparent zero-opacity behavior and Pane defaults to cutout-mipped rendering unless overridden
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `BUILDING_BLOCKS`; requires `hasBlockItem=true` when explicitly supplied
- `specialInformation` (`array`, optional) — up to 20 nonblank fixed tooltip lines, each at most 256 characters; requires `hasBlockItem=true`
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`; requires `hasBlockItem=true` when explicitly supplied
- `hardness`, `resistance` (`number`, optional) — canonical editor strength values; defaults 1/10, or 0/0 for unbreakable blocks
- `hasGravity`, `isWaterloggable` (`boolean`, optional) — ordinary block physics/state flags
- `hasBlockItem` (`boolean`, optional) — whether to generate the block item; default true
- `maxStackSize` (`integer`, optional) — canonical 1-99 item stack size, default 64; requires `hasBlockItem=true` when explicitly supplied
- `immuneToFire` (`boolean`, optional) — canonical item fire immunity; requires `hasBlockItem=true` when explicitly supplied
- `destroyTool` (`string`, optional) — `Not specified`, `pickaxe`, `axe`, `shovel`, or `hoe`, case-insensitive
- `vanillaToolTier` (`string`, optional) — `NONE`, `STONE`, `IRON`, or `DIAMOND`, case-insensitive
- `requiresCorrectTool` (`boolean`, optional) — require the configured tool for drops
- `customDrop` (`string`, optional) — concrete non-air/non-tag item/block reference supported by the active generator, replacing the default self-drop; mutually exclusive with `useLootTableForDrops=true`
- `dropAmount` (`integer`, optional) — canonical drop count from 0-99, default 1; mutually exclusive with `useLootTableForDrops=true`
- `xpAmountMin`, `xpAmountMax` (`integer`, optional) — canonical XP drop bounds from 0-1024; minimum must not exceed maximum
- `useLootTableForDrops` (`boolean`, optional) — use external loot-table drops instead of generating the standard block loot table
- `luminance`, `lightOpacity` (`integer`, optional) — fixed emitted light and opacity values from 0-15; luminance defaults to 0 and lightOpacity defaults to 15, or 0 when transparency is enabled without an explicit opacity
- `hasTransparency`, `transparencyType`, `connectedSides`, `emissiveRendering`, `displayFluidOverlay` — canonical visual/rendering controls; transparency types are `SOLID`, `CUTOUT`, `CUTOUT_MIPPED`, or `TRANSLUCENT`
- `unbreakable`, `isReplaceable`, `isLadder`, `isNotColidable` (`boolean`, optional) — canonical interaction/collision flags; nonzero explicit hardness/resistance conflict with `unbreakable=true`
- `soundOnStep`, `mapColor`, `noteBlockInstrument` (`string`, optional) — canonical datalist references; defaults `STONE`, `DEFAULT`, and `harp`
- `slipperiness` (`number`, optional) — canonical friction value from 0.01-5, default 0.6
- `speedFactor`, `jumpFactor` (`number`, optional) — canonical movement factors from -1000 to 1000, defaults 1
- `reactionToPushing` (`string`, optional) — `NORMAL`, `DESTROY`, `BLOCK`, `PUSH_ONLY`, or `IGNORE`, case-insensitive
- `ignitedByLava`, `flammability`, `fireSpreadSpeed` — canonical fire behavior controls with 0-1024 numeric ranges
- `tickRate`, `tickRandomly` — canonical ticking controls; tick rate uses the editor range 0-9999999
- `enchantPowerBonus` (`number`, optional) — canonical enchantment-power bonus from 0-1024
- `plantsGrowOn`, `canRedstoneConnect` (`boolean`, optional) — canonical plant/redstone interaction flags

**Result fields:** canonical creation fields plus `atomicRollback`, `blockId`, nullable `blockItemId`, `setBlockCommand`, nullable `giveCommand`, configured display/texture/base/tab metadata, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create configured full, slab, no-item, remaining shaped-base, external-loot/unbreakable, and visual fixture blocks; inspect canonical JSON, generated Java/models/blockstates/loot/localization/JAR entries; exercise repeat-element, true armor chestplate collisions plus free body/legs alias-derived registry IDs, custom items named Air, vanilla/datalist-air/tag/generator-unsupported custom drops, ignored shaped face textures, cross-registry no-item coexistence, missing/invalid textures, invalid references, canonical numeric boundaries, tooltip/display validation, conditional no-item/external-loot/unbreakable inputs, generated-output collisions, and forced post-store output corruption rollback; probe supported and unsupported generators; build the workspace directly; assert placed blocks and block items through RCON; and record the visible blocks in-game — **Result:** 67/67 core probes and 21/21 cross-generator probes passed, canonical/generated/JAR inspection passed 7/7 checks, invalid inputs failed before mutation or rolled back completely, NeoForge 1.21.1 generated valid block output while datapack/addon generators rejected before mutation, direct feature/clean workspace builds passed, clean JAR inspection passed 4/4, RCON block/item/world-cleanup assertions passed, and real-GPU in-world capture showed the visible crystal and slab formations (`/home/ubuntu/devin-evidence/basic-block/block-probes.json`, `/home/ubuntu/devin-evidence/basic-block/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/basic-block/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/basic-block/rcon-visual-verification.log`, `/home/ubuntu/devin-evidence/basic-block/video-contact-sheet.jpg`)

### `mcpext_create_item`

**Description:** Create a configurable basic item through MCreator's canonical schema-driven generated-JSON validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator item support, collision-free element and runtime item registry names, existing workspace item textures, built-in `Normal`/`Tool` model shapes, creative-tab/item-use-animation references, rarity values, canonical numeric ranges, durability/stacking consistency, melee-only inputs, food-only inputs, crafting-remainder applicability/exclusivity, durability-dependent repair behavior, ordinary-item use-animation applicability, concrete non-air/non-tag generator-supported recipe remainder/eat-result references, concrete or tag repair references, armor runtime-alias-aware suffixed item collisions, custom-Java opaque item collisions, existing generated outputs, and generated repair-tag targets before mutation, requiring explicit reuseEmptyRepairTag=true before reusing empty tags and never overwriting configured or non-empty tags. It creates one canonical item element, semantically verifies generated Java/JSON outputs against canonical generation previews while tolerating MCreator's organized imports and numeric JSON formatting, and rolls back the exact created element atomically on failure. Ranged behavior, inventory/GUI binding, music discs, custom geometry binding, animations, attributes, and procedure wiring intentionally remain available through focused composition tools. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new item element; runtime IDs use `<modid>:<registry_name>`
- `texture` (`string`, required) — existing simple workspace item texture used for the item icon, without `.png`
- `displayName` (`string`, optional) — single-line human-readable item name, maximum 256 characters; defaults to a readable form of `elementName`
- `guiTexture` (`string`, optional) — existing workspace item texture used for inventory/GUI rendering
- `modelType` (`string`, optional) — built-in `Normal` or `Tool` item model shape, case-insensitive; custom geometry can be attached afterward with `mcpext_bind_custom_model`
- `creativeTab` (`string`, optional) — creative-tab datalist key; defaults to `MATERIALS` for normal items and `TOOLS` for tool-shaped items
- `specialInformation` (`array`, optional) — up to 20 nonblank fixed tooltip lines, each at most 256 characters
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `stackSize` (`integer`, optional) — canonical 1-99 stack size, default 64; must be 1 when `damageCount` is above zero
- `enchantability` (`integer`, optional) — canonical enchantability value
- `useDuration` (`integer`, optional) — item use duration in ticks; food defaults to 32 and ordinary items to 0
- `toolType` (`number`, optional) — vanilla tool-type speed value, default 1
- `damageCount` (`integer`, optional) — durability damage count; values above zero require `stackSize=1`
- `recipeRemainder` (`string`, optional) — concrete non-air/non-tag item/item-form block reference left after crafting; requires `stayInGridWhenCrafting=true` and cannot combine with `damageOnCrafting`
- `destroyAnyBlock`, `immuneToFire`, `isPiglinCurrency` (`boolean`, optional) — canonical interaction/behavior flags
- `repairItems` (`array`, optional) — up to 20 distinct concrete or `TAG:` item/block references supported by the active generator; the wheat crop block input is normalized to harvested wheat seeds because the crop has no direct repair item form; requires positive `damageCount` because repair behavior only applies to durable items
- `reuseEmptyRepairTag` (`boolean`, optional) — explicitly reuse an existing completely empty canonical repair tag for this item; default false protects user-created empty tags, while configured or non-empty tags are never overwritten
- `stayInGridWhenCrafting` (`boolean`, optional) — keep the item in the crafting grid
- `damageOnCrafting` (`boolean`, optional) — consume durability when crafting; requires `stayInGridWhenCrafting=true` and positive `damageCount`, and cannot combine with `recipeRemainder` because the fixed remainder takes precedence
- `enableMeleeDamage` (`boolean`, optional) — enable custom melee behavior; `damageVsEntity` and `attackSpeed` are rejected when false/omitted
- `damageVsEntity`, `attackSpeed` (`number`, optional) — canonical melee damage/speed values used when melee behavior is enabled
- `isFood` (`boolean`, optional) — create edible food behavior; food-only inputs are rejected when false/omitted
- `nutritionalValue`, `saturation` (`number`, optional) — canonical food nutrition/saturation values
- `eatResultItem` (`string`, optional) — concrete non-air/non-tag item/item-form block reference produced after eating
- `isMeat`, `isAlwaysEdible` (`boolean`, optional) — canonical food behavior flags
- `useAnimation` (`string`, optional) — item use-animation datalist key; food defaults to `eat`, ordinary items to `none`; non-`none` ordinary-item animations require positive `useDuration` because they are otherwise never reached

**Result fields:** canonical creation fields plus `atomicRollback`, `itemId`, `giveCommand`, configured display/texture/model/tab metadata, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create fully configured tool-shaped, food, default, melee, crafting-remainder, and visual fixture items; inspect canonical JSON, generated Java/model/item-definition/localization/JAR entries; exercise repeat-element, armor/runtime registry collisions, custom-Java collision protection, missing/invalid textures and references, ignored food/melee inputs, invalid numeric/durability/crafting combinations, ordinary-item use-animation applicability, generated-output/repair-tag collisions, and forced post-store output corruption rollback; probe supported and unsupported generators; build the workspace directly; assert item-frame, armor-stand, and inventory state through RCON; and record the visible items in-game — **Result:** all 58 core probes and 21/21 cross-generator probes passed, canonical/generated/JAR inspection passed 5/5, direct workspace builds ended `BUILD SUCCESSFUL`, exact 184/184 legacy matrix parity was preserved, final clean JAR inspection passed 4/4 with 49 entries, RCON confirmed four glow item frames, three equipped armor stands, and one player inventory item, and real-GPU capture `/home/ubuntu/devin-evidence/basic-item/basic_items_5min.mp4` recorded the visible checkerboard item for 306.983333 seconds (`/home/ubuntu/devin-evidence/basic-item/item-probes.json`, `/home/ubuntu/devin-evidence/basic-item/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/basic-item/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/basic-item/rcon-visual-verification.log`, `/home/ubuntu/devin-evidence/basic-item/verify-inworld-visual.jsonlog`)

### `mcpext_create_item_extension`

**Description:** Create a canonical item extension that adds fuel, composter, and/or custom dispenser behavior to an existing item or item-form block. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator item-extension support, collision-free element names, concrete non-air/non-tag generator-supported item references, mutually exclusive fixed/procedural fuel burn time, compost chances, enabled-feature/input consistency, no-op extensions, overlapping fuel/compost/dispenser extensions already attached to the same item, procedure existence/types/return values/dependency contracts, missing generated procedure outputs, shared fuel/compost/dispenser registration collisions, and generated-output collisions before mutation. It creates one canonical ItemExtension element through generated-JSON validation/generation, verifies modern context-int provider JSON plus shared default-component registration or legacy furnace-fuel/compost data-map output and dispenser registration semantically, snapshots/restores affected generated outputs on rollback, rejects unsupported datapack/Bedrock generators before mutation, and rolls back the exact created element atomically on failure while restoring pre-existing exact game-rule localization values. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new item-extension element
- `item` (`string`, required) — concrete item or item-form block as a datalist key, vanilla `minecraft:` ID, or custom item/block element reference; tags, air, external references, and unavailable generator mappings are rejected
- `enableFuel` (`boolean`, optional) — whether the item can be used as furnace fuel; omitted means true when fuel settings are provided
- `fuelBurnTime` (`integer`, optional) — fixed burn time in ticks from 1 to 2147483647; default 1600 and mutually exclusive with `fuelPowerProcedure`
- `fuelPowerProcedure` (`string`, optional) — existing number-returning procedure controlling burn time; it may depend only on `itemstack` and must already have generated output
- `fuelSuccessCondition` (`string`, optional) — existing logic-returning procedure controlling whether the item acts as fuel; it may depend only on `itemstack` and must already have generated output
- `compostLayerChance` (`number`, optional) — composter layer chance from 0 to 1; 0 disables composting
- `hasDispenseBehavior` (`boolean`, optional) — whether to register custom dispenser behavior; omitted means true when dispenser procedure settings are provided
- `dispenseSuccessCondition` (`string`, optional) — existing logic-returning procedure controlling dispenser success; it may depend only on `x`, `y`, `z`, `world`, `itemstack`, and `direction`
- `dispenseResultItemstack` (`string`, optional) — existing itemstack-returning or non-returning procedure controlling dispenser output; it may depend only on `x`, `y`, `z`, `world`, `itemstack`, `direction`, and `success`

**Result fields:** canonical creation fields plus `atomicRollback`, `registryName`, `item`, `enableFuel`, `fuelBurnTime`, `usesFuelPowerProcedure`, `compostLayerChance`, `hasDispenseBehavior`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create fixed fuel/compost, fractional compost, procedural fuel with success condition, and custom dispenser extensions; inspect canonical definitions, context-int provider JSON, shared fuel/compost/dispenser Java, legacy fuel/data-map output, and packaged JAR entries; exercise duplicate/overlap/no-op/missing/air/tag/range/input-exclusivity/disabled-input/blank/missing/wrong-return/dependency/missing-generated-procedure rejection, wheat-seeds runtime overlap rejection, generated-output collision preservation, and supported/unsupported generators; build the workspace; prove furnace burn/smelting, hopper composter insertion, dispenser procedure output, and held custom item state through RCON; and record the visible furnace/composter/dispenser scene in-game — **Result:** 50/50 core probes and 25/25 cross-generator probes passed, canonical/generated/JAR inspection passed 21/21, NeoForge 1.21.1 generated verified legacy output while datapack 26.3.x/Bedrock addon rejected before mutation, direct workspace builds ended `BUILD SUCCESSFUL`, RCON verified lit furnace/smelting progress, composter level 1, a gold-block dispenser marker, and the held custom item, and real-GPU capture `/home/ubuntu/devin-evidence/item-extension/item_extension_visual_5min.mp4` recorded the visible scene for 307.05 seconds (`/home/ubuntu/devin-evidence/item-extension/item-extension-probes.json`, `/home/ubuntu/devin-evidence/item-extension/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/item-extension/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/item-extension/item-extension-rcon-verification.json`, `/home/ubuntu/devin-evidence/item-extension/verify-inworld-visual.jsonlog`)

### `mcpext_create_plant`

**Description:** Create a configurable basic plant through MCreator's canonical schema-driven generated-JSON validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator plant support, collision-free element and runtime block/item/feature registry names, existing workspace block/item/particle textures, normal/double/growapable plant applicability, built-in cross/crop model applicability including the untinted vanilla crop model, tint/item-tint consistency, suspicious-stew normal-plant settings, growapable height, item-only settings, physical/fire/movement/placement values, creative-tab and generator-supported datalist references, concrete non-air/non-tag custom drops, drop/XP consistency, world-generation settings and biome references, armor runtime-alias-aware suffixed item collisions, custom-Java opaque registry collisions, and existing generated outputs before mutation. It creates one canonical plant element, semantically verifies generated Java/model/blockstate/item/loot/world-generation outputs against canonical generation previews while accounting for MCreator's dry-run self-reference placeholder, and rolls back the exact created element atomically on failure. Sapling tree growth, custom geometry binding, tile entities, bonemeal behavior, and procedure wiring intentionally remain available through focused composition tools. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new plant element; runtime IDs use `<modid>:<registry_name>`
- `texture` (`string`, required) — existing simple workspace block texture used for the plant, without `.png`
- `displayName` (`string`, optional) — single-line human-readable plant name, maximum 256 characters; defaults to a readable form of `elementName`
- `textureBottom` (`string`, optional) — existing workspace block texture for the lower half of a double plant; defaults to `texture` and is rejected for non-double plants
- `itemTexture` (`string`, optional) — existing workspace item texture overriding the generated plant item icon
- `particleTexture` (`string`, optional) — existing workspace block texture for particles; defaults to `texture`
- `plantType` (`string`, optional) — `normal`, `double`, or `growapable`; saplings are intentionally outside this basic helper
- `modelShape` (`string`, optional) — built-in `cross` or `crop` model; double plants always use cross. Crop block models are untinted, so a non-default `tintType` requires `isItemTinted=true`
- `tintType` (`string`, optional) — `No tint`, `Grass`, `Foliage`, `Dry foliage`, `Birch foliage`, `Spruce foliage`, `Default foliage`, `Water`, `Sky`, `Fog`, or `Water fog`
- `isItemTinted` (`boolean`, optional) — apply the selected tint to the plant item; rejected when `tintType` is `No tint` or no block item exists
- `suspiciousStewEffect` (`string`, optional) — normal-plant suspicious-stew effect datalist key supported by the active generator, default `SPEED`
- `suspiciousStewDuration` (`integer`, optional) — normal-plant suspicious-stew duration from 0-100000, default 100; rejected for double/growapable plants
- `growapableMaxHeight` (`integer`, optional) — growapable-only maximum height from 1-14, default 3
- `creativeTab` (`string`, optional) — creative-tab datalist key, default `DECORATIONS`
- `specialInformation` (`array`, optional) — up to 20 nonblank fixed tooltip lines, each at most 256 characters
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `hasBlockItem` (`boolean`, optional) — generate the plant item; item-only settings are rejected when false
- `maxStackSize` (`integer`, optional) — canonical 1-99 stack size, default 64
- `immuneToFire` (`boolean`, optional) — canonical plant-item fire immunity
- `hardness`, `resistance` (`number`, optional) — canonical strength values; nonzero values conflict with `unbreakable=true`
- `luminance` (`integer`, optional) — fixed emitted light level from 0-15
- `unbreakable` (`boolean`, optional) — canonical unbreakable plant behavior
- `forceTicking` (`boolean`, optional) — force random ticking; rejected for growapable plants because they already random-tick
- `emissiveRendering`, `isSolid`, `isWaterloggable`, `isReplaceable`, `ignitedByLava` (`boolean`, optional) — canonical visual/physical/fire behavior flags
- `flammability`, `fireSpreadSpeed` (`integer`, optional) — canonical fire values from 0-1024, defaults 100/60
- `jumpFactor`, `speedFactor` (`number`, optional) — canonical movement factors from -1000 to 1000, default 1
- `placementType` (`string`, optional) — placement emulation used when `canBePlacedOn` is empty: `Plains`, `Desert`, `Beach`, `Cave`, `Water`, `Nether`, or `Crop`; rejected when concrete placement blocks are supplied because it would be ignored
- `canBePlacedOn` (`array`, optional) — distinct concrete block references supported by the active generator; air, tags, item-only entries, duplicates, and missing/external references are rejected
- `soundOnStep` (`string`, optional) — step-sound datalist key supported by the active generator, default `PLANT`
- `mapColor` (`string`, optional) — map-color datalist key supported by the active generator, default `DEFAULT`
- `aiPathNodeType` (`string`, optional) — path-node datalist key supported by the active generator, default `DEFAULT`
- `offsetType` (`string`, optional) — `XZ`, `XYZ`, or `NONE`; defaults to `XZ` for normal/double plants and `NONE` for growapable plants
- `customDrop` (`string`, optional) — concrete non-air/non-tag item or item-form block reference; rejected with `dropAmount=0` or external loot tables
- `dropAmount` (`integer`, optional) — canonical drop count from 0-200, default 1; zero creates an empty drop pool
- `xpAmountMin`, `xpAmountMax` (`integer`, optional) — canonical XP range from 0-1024; minimum must not exceed maximum
- `useLootTableForDrops` (`boolean`, optional) — use an external loot table instead of generating the default plant loot table; incompatible with `customDrop`/`dropAmount`
- `generateFeature` (`boolean`, optional) — generate the plant as a world-generation feature
- `restrictionBiomes` (`array`, optional) — individual vanilla or custom biome references restricting world generation; omit for generator-default biome coverage
- `generationType` (`string`, optional) — `Flower` or `Grass`, default `Flower`; rejected unless `generateFeature=true` and rejected for growapable plants because canonical growapable generation ignores it
- `frequencyOnChunks` (`integer`, optional) — canonical generation frequency from 0-40, default 5
- `patchSize` (`integer`, optional) — canonical patch size from 1-1024, default 64
- `generateAtAnyHeight` (`boolean`, optional) — use any-height world-generation placement instead of the default height range

**Result fields:** canonical creation fields plus `atomicRollback`, `plantId`, nullable `plantItemId`, nullable `featureId`, `setBlockCommands` plus nullable `setBlockCommand` (null for double plants because they require two commands), nullable `giveCommand`, configured display/texture/type/tab metadata, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create fully configured normal, world-generating double, growapable crop-shaped, no-item/external-loot, zero-drop, and visual fixture plants; inspect canonical JSON, generated Java/models/blockstates/item definitions/loot/world-generation JSON/localization/JAR entries; exercise repeat elements, armor/runtime registry collisions, missing/invalid textures and references, type/model/tint/item/drop/placement/world-generation conditional validation, numeric boundaries, generated-output collisions, and forced post-store output corruption rollback; probe supported and unsupported generators; build feature and clean workspaces directly; assert placed normal/double plants and plant items through RCON; and record the visible plants in-game — **Result:** all 60 core probes and 21/21 cross-generator probes passed, canonical/generated/JAR inspection passed 7/7 checks, invalid inputs failed before mutation or rolled back completely, NeoForge 1.21.1 generated valid world-generating plant output with configured/placed feature and biome-modifier JSON while datapack/addon generators rejected before mutation, direct feature/clean workspace builds passed, exact 184/184 legacy matrix parity was preserved, final clean JAR inspection passed 4/4 with 49 entries, RCON confirmed the normal flower, both double-plant halves, and both plant items, and real-GPU capture `/home/ubuntu/devin-evidence/basic-plant/basic_plants_5min.mp4` recorded the visible normal and double plants for 306.683333 seconds (`/home/ubuntu/devin-evidence/basic-plant/plant-probes.json`, `/home/ubuntu/devin-evidence/basic-plant/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/basic-plant/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/basic-plant/feature-workspace-build-grow.log`, `/home/ubuntu/devin-evidence/basic-plant/verify-inworld-visual.jsonlog`)


### `mcpext_create_advancement`

**Description:** Create a configurable basic advancement through MCreator's canonical schema-driven generated-JSON validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator advancement support, collision-free element names, single-line display text, concrete generator-supported icon/trigger item and block references, vanilla/custom parents, root-only existing screen-texture backgrounds, frame/toast/chat/hidden/display consistency, basic trigger-specific inputs, concrete biome/dimension references, existing workspace recipe triggers, existing workspace function/loot-table/recipe rewards whose generated data outputs are present, generated-output collisions, and canonical generated advancement output before completing mutation. It creates one canonical advancement element, verifies generated JSON against the canonical generation preview, and rolls back the exact created element atomically on failure. Complex multi-criteria trigger trees, custom JSON predicates, and arbitrary external recipes remain composition-tool scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new advancement element; runtime IDs use `<modid>:<registry_name>`
- `displayName` (`string`, optional) — single-line advancement title, maximum 256 characters; defaults to a readable form of `elementName`
- `description` (`string`, optional) — single-line advancement description, maximum 512 characters; defaults to `Complete the advancement`
- `icon` (`string`, optional) — concrete item or item-form block reference supported by the active generator; air, tags, wildcard/grouped entries, missing custom elements, and version-unavailable vanilla references are rejected; default stone
- `parent` (`string`, optional) — `No parent: root`/`root`/`none`, a vanilla advancement path such as `story/root`, or an existing custom advancement element/name/`CUSTOM:` reference
- `background` (`string`, optional) — existing simple workspace screen texture, with or without `.png`, for a visible root advancement background; rejected for non-root or display-disabled advancements because it would be ignored
- `frameType` (`string`, optional) — `task`, `goal`, or `challenge`, case-insensitive; default `task`
- `showToast`, `announceToChat`, `hidden` (`boolean`, optional) — canonical advancement display flags; explicit values are rejected when `disableDisplay=true` because they would be ignored
- `disableDisplay` (`boolean`, optional) — omit the advancement display object entirely
- `triggerType` (`string`, optional) — `custom`, `tick`, `item_in_inventory`, `item_consumed`, `item_with_duration_used`, `block_placed`, `biome_entered`, `dimension_entered`, `dimension_left`, `recipe_crafted`, or `recipe_unlocked`; default `custom`
- `triggerItem` (`string`, optional) — concrete item or item-form block for item triggers, default stone; rejected for other trigger types
- `triggerBlock` (`string`, optional) — concrete block for `block_placed`, default stone; rejected for other trigger types
- `triggerBiome` (`string`, optional) — vanilla or custom biome reference for `biome_entered`, default plains; vanilla names win unless an explicit custom reference is used; rejected for other trigger types
- `triggerDimension` (`string`, optional) — `Surface`/overworld, `Nether`, `End`, or an existing custom dimension for dimension triggers; vanilla names win unless an explicit custom reference is used; rejected for other trigger types
- `triggerRecipe` (`string`, optional) — existing workspace recipe element or exact case-sensitive generated recipe resource location for recipe triggers; exact resource locations win before aliases, while `CUSTOM:` remains an element-reference escape; missing, external, stale, or ungenerated recipes are rejected, and the field is rejected for other trigger types
- `rewardXP` (`integer`, optional) — experience reward from 0-64000, default 0
- `rewardFunction` (`string`, optional) — existing workspace function element with generated `.mcfunction` output
- `rewardLootTables` (`array`, optional) — up to 10 distinct existing workspace loot-table elements with generated loot-table JSON outputs
- `rewardRecipes` (`array`, optional) — up to 20 distinct existing workspace recipe elements with generated recipe JSON outputs

**Result fields:** canonical creation fields plus `atomicRollback`, `advancementId`, `grantCommand`, `revokeCommand`, configured display/parent/trigger metadata, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create fully configured reward/background/icon, every supported basic trigger, exact `minecraft`-namespaced recipe-trigger, custom-parent, display-disabled, and visual fixture advancements; inspect canonical/generated JSON and localization; submit invalid icons/parents/backgrounds/display combinations/trigger fields/references/rewards, stale ungenerated reward output, duplicate rewards, generated-output collisions, and forced post-store corruption; probe supported and unsupported generators; build the workspace directly; verify natural inventory/tick advancement completion through RCON; and record the visible toast/advancement feedback in-game — **Result:** 69/69 core positive/negative/collision/rollback probes, 18/18 exact-recipe/vanilla-default review-edge probes, 22/22 cross-generator probes, direct workspace build, RCON advancement assertions, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-advancement/`

### `mcpext_create_enchantment`

**Description:** Create a configurable basic enchantment through MCreator's canonical schema-driven generated-JSON validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator enchantment and equipment-slot support, collision-free element names, single-line display text, canonical rarity/anvil/level/damage ranges, generator-supported concrete supported item or single-tag inputs, vanilla/custom incompatible enchantment or single incompatible-tag references, self/duplicate/tag-list consistency, generated-output collisions, canonical generated enchantment JSON, localization, and managed enchantment tag membership before completing mutation. It creates one canonical enchantment element, verifies generated JSON against the canonical generation preview, and rolls back the exact created element atomically on failure. Complex enchantment effect trees and procedure-driven behavior remain composition-tool scope. Custom or external item/enchantment tags are accepted as references, but those tags must exist in the target runtime data. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new enchantment element; runtime IDs use `<modid>:<registry_name>`
- `displayName` (`string`, optional) — single-line enchantment name, maximum 256 characters; defaults to a readable form of `elementName`
- `weight` (`integer`, optional) — enchantment weight/rarity from 1-1024, default 10
- `anvilCost` (`integer`, optional) — anvil cost from 1-1024, default 1
- `maxLevel` (`integer`, optional) — maximum level from 1-255, default 4
- `supportedSlots` (`string`, optional) — `any`, `mainhand`, `offhand`, `hand`, `feet`, `legs`, `chest`, `head`, `armor`, `body`, or generator-supported `saddle`; default `any`; values unavailable in the active generator are rejected
- `damageModifier` (`integer`, optional) — damage-protection modifier per level from 0-1024, default 0
- `supportedItems` (`array`, optional) — either one item tag such as `TAG:minecraft:enchantable/sharp_weapon` or up to 50 distinct concrete non-air item/item-form-block references that map to real non-air content in the active generator; runtime IDs for grouped vanilla items resolve to their concrete zero subtype, explicit wildcard/grouped item data is rejected, and multiple entries reject tags; default `TAG:minecraft:enchantable/sharp_weapon`
- `incompatibleEnchantments` (`array`, optional) — up to 20 distinct vanilla/custom enchantment references or one enchantment tag; mapped vanilla registry IDs such as `sweeping_edge` resolve correctly, explicit custom references resolve first, vanilla names otherwise win before unqualified custom aliases, and self references are rejected
- `treasure`, `curse`, `generateInLootTables`, `villagerTrade` (`boolean`, optional) — canonical enchantment tag/availability flags; loot-table and villager-trade availability default true

**Result fields:** canonical creation fields plus `atomicRollback`, `enchantmentId`, `enchantCommand`, configured display/rarity/slot/item/incompatibility metadata, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, fully configured damage-protection, single-tag-exclusive, custom-item, saddle-slot, and visual fixture enchantments; inspect canonical/generated JSON, localization, managed tags, and packaged JAR entries; submit invalid slots/ranges/text, empty/blank/tag-mixed/duplicate/wildcard/air/external/missing supported items, missing/duplicate/self/tag-mixed incompatible enchantments, generated-output collisions, and forced post-store corruption; probe supported and unsupported generators including generator-specific saddle support; build the workspace directly; enchant a diamond sword through RCON; and record the visible enchanted-glint feedback in-game — **Result:** 33/33 core positive/negative/collision/rollback probes, 10/10 review-edge probes, 25/25 cross-generator probes, direct workspace build, RCON enchantment assertion, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-enchantment/`

### `mcpext_create_potion_effect`

**Description:** Create a configurable basic potion effect through MCreator's canonical schema-driven validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator potion-effect support, collision-free element names, single-line display text, opaque `#RRGGBB` color, BENEFICIAL/HARMFUL/NEUTRAL category, HUD/inventory rendering and honey-cure applicability, existing workspace effect-icon textures and canonical registry-named copy targets, vanilla/custom particle and sound references, instant-effect restrictions, unique finite per-level attribute modifiers, and generated-output collisions before mutation. It creates one canonical potion-effect element, verifies generated Java/localization/icon output semantically across NeoForge 26.3 and 1.21.1 template shapes, and rolls back the exact created element atomically on failure. A copied icon is removed only while its content still matches the copy created by the operation; externally replaced/imported target content is preserved rather than deleted. Complex procedure-driven effect behavior remains composition-tool scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new potion-effect element; runtime IDs use `<modid>:<registry_name>`
- `displayName` (`string`, optional) — single-line human-readable effect name, maximum 256 characters; defaults to a readable form of `elementName`
- `iconTexture` (`string`, optional) — existing workspace effect texture without `.png`; defaults to the element registry name. A different texture is copied canonically to the registry-named effect icon, and creation is rejected if that target already exists
- `color` (`string`, optional) — opaque effect color as `#RRGGBB`, default `#4CCB8A`
- `particle` (`string`, optional) — vanilla or custom particle reference used instead of default colored effect particles; custom particles accept element names or canonical namespaced registry IDs; rejected for instant effects
- `onAddedSound` (`string`, optional) — vanilla or custom sound played when the effect is applied
- `instant` (`boolean`, optional) — create an instant rather than persistent effect; persistent-only particle/honey/attribute/hidden-render inputs are rejected
- `category` (`string`, optional) — `BENEFICIAL`, `HARMFUL`, or `NEUTRAL`, default `NEUTRAL`
- `renderInInventory`, `renderInHUD` (`boolean`, optional) — canonical effect rendering visibility flags, default true
- `curedByHoney` (`boolean`, optional) — whether honey cures the persistent effect, default false
- `attributeModifiers` (`array`, optional) — up to 10 unique attribute modifiers with `attribute`, finite `amount` from -1024 to 1024, and optional `operation` (`ADD_VALUE`, `ADD_MULTIPLIED_BASE`, or `ADD_MULTIPLIED_TOTAL`)

**Result fields:** canonical creation fields plus `atomicRollback`, `effectId`, `giveCommand`, `clearCommand`, configured display/category/instant/color/icon/render/honey metadata, attribute-modifier count, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, fully configured copied-icon, instant, and visual fixture effects; inspect canonical/generated Java, localization, icons, registry output, and packaged JAR entries; submit invalid colors/text/categories/particles/sounds/icons/modifiers/instant-only combinations, repeat elements, generated-output/icon-copy collisions, forced post-store corruption, and externally imported replacement icon content during rollback; probe supported NeoForge 1.21.1 generation and unsupported datapack/Bedrock generators; build the workspace directly; verify effect application, active-effect NBT, icon visibility, and movement-speed modification through RCON; and record visible HUD icon/flame-particle feedback in-game — **Result:** 28/28 core positive/negative/collision/rollback probes, 7/7 review-edge probes, 21/21 cross-generator probes, direct workspace build, RCON effect assertions, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-potion-effect/`

### `mcpext_create_potion`

**Description:** Create a configurable basic potion through MCreator's canonical schema-driven validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator potion support, collision-free element names, single-line drinkable/splash/lingering/tipped-arrow display names, vanilla or custom potion-effect references (including stored custom registry names), duplicate effects, canonical duration/amplifier ranges, infinite-duration consistency, ambient/particle flags, generator-specific brewing-output shape, existing potion localization keys, and generated-output collisions before mutation. It creates one canonical potion element, verifies generated potion registration, brewing recipes where the active generator emits them, and all four vanilla item localizations semantically, and rolls back the exact created element atomically on failure. NeoForge 26.3 emits canonical gunpowder and dragon's-breath brewing recipes; NeoForge 1.21.1 has no element-specific potion recipe templates, so successful creation is verified through registration/localization instead. Complex brewing stands, custom potion item behavior, and procedure-driven effects remain composition-tool scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new potion element; runtime IDs use `<modid>:<registry_name>`
- `potionName` (`string`, optional) — single-line drinkable potion display name, maximum 256 characters; defaults to `Potion of <readable element name>`
- `splashName` (`string`, optional) — single-line splash potion display name, maximum 256 characters; defaults to `Splash Potion of <readable element name>`
- `lingeringName` (`string`, optional) — single-line lingering potion display name, maximum 256 characters; defaults to `Lingering Potion of <readable element name>`
- `arrowName` (`string`, optional) — single-line tipped arrow display name, maximum 256 characters; defaults to `Arrow of <readable element name>`
- `effects` (`array`, required) — 1-16 distinct potion-effect entries. Each entry has `effect` (vanilla or custom effect reference; custom effects accept element names or canonical namespaced stored registry IDs), optional `duration` in ticks from 1-72000 (default 3600), optional `infinite` (default false; mutually exclusive with explicit duration), optional `amplifier` 0-255 (default 0), optional `ambient` (default false), and optional `showParticles` (default true)

**Result fields:** canonical creation fields plus `atomicRollback`, `potionId`, drinkable/splash/lingering/tipped-arrow give commands, configured display names, effect count, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, fully configured multi-effect/custom-effect/infinite-effect, and visual fixture potions; inspect canonical/generated Java registration, brewing recipe JSON, localization, and packaged JAR entries; submit missing/empty/null/invalid/external/missing-custom/duplicate effects, invalid durations/amplifiers, infinite-duration conflicts, multiline/oversized display names, oversized effect lists, generated-output/localization collisions, renamed custom-effect registry references, and forced post-store corruption; probe supported NeoForge 1.21.1 generation and unsupported datapack/Bedrock generators; build the workspace directly; verify exact custom potion item components and area-effect-cloud potion NBT through RCON; and record visible item-frame/potion/particle gameplay in-game — **Result:** 26/26 core positive/negative/collision/rollback probes, 8/8 review-edge probes, 22/22 cross-generator probes, direct workspace build, RCON potion assertions, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-potion/`

### `mcpext_create_loot_table`

**Description:** Create a configurable basic loot table through MCreator's canonical schema-driven validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator loot-table support, collision-free element/resource names, canonical `mod`/`minecraft` namespaces, type-aware lowercase resource paths, NeoForge global-loot-modifier targets, self-modification, bounded pools/rolls/bonus rolls, concrete active-generator-mapped non-tag vanilla/custom item entries, weights, counts, enchantment levels, fortune/silk-touch applicability, generator-specific output semantics, and generated-output collisions before mutation. It creates one canonical loot-table element, verifies generated Java-edition or Bedrock loot JSON and optional NeoForge `neoforge:add_table` modifier output semantically against the canonical preview, and rolls back the exact created element atomically on failure. Custom namespaces are rejected because the canonical loot-table editor does not preserve them; Bedrock generators reject explicit types, non-default namespaces, and modifier targets because those inputs would otherwise be silently ignored. Complex loot conditions/functions beyond the canonical basic-entry fields remain composition-tool scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new loot-table element
- `name` (`string`, optional) — lowercase loot-table path without namespace; defaults to the canonical type-aware path such as `blocks/<registry_name>`
- `namespace` (`string`, optional) — `mod`, `minecraft`, or the workspace modid; custom namespaces are rejected, default `mod`
- `type` (`string`, optional) — `Block`, `Entity`, `Generic`, `Chest`, `Fishing`, `Empty`, `Advancement reward`, `Gift`, `Barter`, or `Archaeology`, default `Block`; fortune and silk-touch entry behavior is validated against the generator-supported tool-context types
- `lootTableToModify` (`string`, optional) — existing loot-table resource location modified through a NeoForge global loot modifier, for example `minecraft:entities/zombie`; rejected on non-NeoForge generators and when it targets the created table
- `pools` (`array`, required) — 1-16 pools with optional roll/bonus-roll ranges and 1-32 entries each. Entries require `item` and support `weight`, `minCount`, `maxCount`, `minEnchantmentLevel`, `maxEnchantmentLevel`, `affectedByFortune`, `explosionDecay`, and `silkTouchMode`; `air`/`empty` entries create canonical empty entries

**Result fields:** canonical creation fields plus `atomicRollback`, `resourceLocation`, `lootTableType`, optional Java-edition `lootCommand`, pool/entry counts, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, fully configured multi-pool custom/empty, NeoForge-modifier, explicit-`minecraft`-namespace, visual basic-table, base-path-`loot_modifiers`-segment, and zombie-modifier fixture tables; inspect canonical/generated JSON and packaged JAR entries; submit repeat/resource collisions, missing/empty/null pools and entries, invalid types/namespaces/names/modifier targets/self references, inverted/out-of-range rolls/counts/enchantment levels/weights, unknown/tag/external items, entity-type fortune/silk inputs, invalid silk modes, pool/entry caps, generated-output collisions, and forced post-store corruption; probe NeoForge 1.21.1 legacy output/global registration, datapack modern JSON output, and Bedrock distinct subtype item output plus unmapped/tag-mapped/unsupported-input rejection; build the workspace directly; verify guaranteed `loot give`/`loot spawn` contents plus an emerald zombie-drop modifier through RCON; and record visible custom-item/diamond loot drops in-game — **Result:** 42/42 core positive/negative/collision/rollback probes, 35/35 cross-generator probes, 7/7 canonical/generated/JAR checks, direct workspace build, RCON loot and modifier assertions, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-loot-table/`

### `mcpext_create_villager_trade`

**Description:** Create configurable villager or wandering-trader trades through MCreator's canonical schema-driven validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator villager-trade support, vanilla/custom/wandering profession references, concrete active-generator-mapped non-tag vanilla or custom item/block entries, secondary-price consistency, villager levels and wandering-trader category semantics, counts, use/experience limits, price multipliers, and generated-output collisions before mutation. It creates one canonical villager-trade element, verifies modern data-driven trade JSON and managed profession/category tags or legacy NeoForge global Java trade registration semantically, and rolls back the exact created element atomically on failure. Custom professions require an existing custom villager-profession element and a generator that supports profession elements; use an explicit `CUSTOM:` or mod-id reference when a custom profession shares a vanilla profession name. Wandering-trader levels 4/5 are rejected because vanilla has no corresponding trade category, and legacy NeoForge 1.21.1 wandering trades accept levels 1/2 and reject level 3 because buying cannot be represented distinctly from uncommon in the legacy rare-trade pool. Existing managed trade-tag entries that are not represented in workspace metadata are rejected as collisions before regeneration can overwrite them. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new villager-trade element
- `profession` (`string`, optional) — vanilla profession name or `minecraft:` ID, `wandering_trader`, or an existing custom villager-profession element/reference; defaults to `farmer`
- `trades` (`array`, required) — 1-64 trade entries. Each entry requires `price1` and `offer`, and supports `countPrice1`, optional `price2`, `countPrice2`, `countOffer`, `level` (1-5, or wandering categories 1 common/2 uncommon/3 buying), `maxTrades` 1-72000, `xp` 1-72000, and `priceMultiplier` 0-1

**Result fields:** canonical creation fields plus `atomicRollback`, normalized profession, `wanderingTrader`, trade count/details, `tradeElement`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create multi-entry farmer trades with secondary prices/defaults/custom items, all three wandering-trader categories, a custom-profession trade, default-value trades, and an in-game visual custom-profession trade; inspect canonical/generated JSON, managed tags, legacy global registration, and packaged JAR entries; submit duplicate elements, empty/oversized trade lists, unknown/tag/tag-mapped/external/air items, invalid counts/levels/use limits/XP/multipliers/secondary-price consistency, missing or invalid professions, generated-output collisions, and unsupported generators; probe NeoForge 1.21.1 legacy Java registration, datapack 26.3.x data-driven JSON/tags, and Bedrock rejection; build the workspace directly; open the custom trade GUI and verify exact emerald-to-CompatStone merchant-offer NBT through RCON — **Result:** core positive/negative/collision/rollback probes, cross-generator probes, canonical/generated/JAR checks, direct workspace build, RCON merchant-offer assertions, exact legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-villager-trade/`

### `mcpext_create_villager_profession`

**Description:** Create a configurable custom villager profession through MCreator's canonical schema-driven validation/generation pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator profession support, collision-free element names, concrete non-tag workstation blocks available in the active generator, vanilla/custom point-of-interest uniqueness including vanilla bed/bell/bee/portal/lodestone/lightning-rod/workstation POI blocks, vanilla or custom action sounds, hat modes, 64x64 entity textures, generated texture/final-copy/trade-set output collisions, and externally modified shared or profession-specific managed tag files before mutation. Exact byte-identical textures left behind by canonical deletion may be reused, while differing files are rejected. It can generate recolored vanilla-style normal and zombified profession overlays from the active vanilla resource pack, with a deterministic procedural fallback, creates one canonical villager-profession element through generated-JSON validation/generation, verifies profession/POI registration, action-sound generation, modern data-driven trade sets/tags or legacy registration, POI tag membership, texture copies, hat metadata, and localization semantically, and rolls back created element state plus managed tag files, newly created helper-owned textures, and preexisting byte-identical final texture copies atomically on failure. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new villager-profession element
- `displayName` (`string`, optional) — display name shown for the profession; defaults to a spaced form of `elementName`
- `pointOfInterest` (`string`, optional) — concrete non-tag vanilla or custom workstation block; defaults to `minecraft:crafting_table`. Items, tags, air, external/missing references, vanilla blocks that already have POI types, and blocks used by existing custom professions are rejected
- `actionSound` (`string`, optional) — vanilla or custom sound event played when the villager works; defaults to `entity.villager.work_librarian`
- `hat` (`string`, optional) — `None`, `Partial`, or `Full`, default `Partial`
- `professionTexture` / `zombifiedProfessionTexture` (`string`, optional) — existing 64x64 workspace entity textures, with or without `.png`; when omitted, recolored vanilla-style overlays are generated. The same texture may intentionally be shared
- `color` (`string`, optional) — hex RGB color used for generated overlays, default `#8A5A2B`; rejected when both textures are supplied

**Result fields:** canonical creation fields plus `atomicRollback`, normalized display/POI/sound/hat/color/texture inputs, generated-texture markers/template source, texture/final-copy/generated-output paths, profession resource location, and `validationResults`

**Verification:** **Test:** create generated-default, supplied-texture/full-hat, custom-block/no-hat, custom-sound, shared-texture, and composed visual professions; inspect canonical/generated JSON, Java registration, trade sets/tags, textures, hat metadata, localization, and packaged JAR entries; submit duplicate elements, vanilla/bed POI conflicts, duplicate custom POI use, item/tag/external/air/missing blocks, invalid sounds/hats/colors/textures, undersized textures, inert colors, generated-output collisions, unmanaged shared-tag entries, non-empty profession trade tags, and forced post-store corruption; probe NeoForge 1.21.1 legacy registration plus datapack/Bedrock rejection; naturally acquire the profession from a note block in-game and open the composed custom trade GUI — **Result:** 30/30 core probes, 12/12 edge probes, 30/30 cross-generator probes, 12/12 canonical/generated/JAR checks, direct workspace builds, RCON profession/acquisition/merchant-offer assertions, exact 184/184 legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/basic-villager-profession/`

### `mcpext_create_villager_economy`

**Description:** Compose a custom currency item, custom villager profession, and profession-bound villager trades into one cohesive villager economy through MCreator's canonical schema-driven validation/generation pipelines. This is a typed high-level orchestration feature, not a loose legacy duplicate registered into built-in MCP. It validates generator item/profession/trade support, normalized names, currency texture/model/rarity/stack inputs, workstation/point-of-interest uniqueness, action sounds, hat modes, profession colors, trade entries and counts, exact generator-supported item/block references, and generated-output collisions through the composed canonical helpers before each element is stored. Trade `price1`, `price2`, or `offer` values may use `currency`, `{currency}`, or `$currency` to reference the created currency item; at least one trade must use that alias so the result is genuinely economy-shaped. The orchestrator creates the currency item first, then the profession, then the trade definition, atomically rolling back exact created elements plus profession textures, trade sets, managed tag metadata/files, generated outputs, and preexisting unrelated empty external tag keys when validation or generation fails, while preserving concurrent unrelated tag edits. It semantically verifies canonical element definitions, currency-resource references, modern or legacy profession registration/trade wiring, and localization before returning. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `economyName` (`string`, required) — base CamelCase economy name used for optional display text; normalized before mutation but not itself created as an element
- `currencyItemName` (`string`, optional) — currency item element name; defaults to `<economyName>Currency`
- `currencyTexture` (`string`, required) — existing workspace item texture for the currency, with or without `.png`
- `currencyDisplayName` (`string`, optional) — defaults to a spaced currency-element name
- `currencyRarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `UNCOMMON`
- `currencyStackSize` (`integer`, optional) — 1-99, default 64; currency-alias `price1`/`price2` counts may not exceed this stack size
- `professionName` (`string`, optional) — custom profession element name; defaults to `<economyName>Profession`
- `professionDisplayName` (`string`, optional) — defaults to a spaced profession-element name
- `pointOfInterest` (`string`, optional) — concrete non-tag vanilla/custom workstation block, default `minecraft:crafting_table`; vanilla POI blocks and blocks already used by custom professions are rejected
- `actionSound` (`string`, optional) — vanilla/custom profession action sound, default `entity.villager.work_librarian`
- `hat` (`string`, optional) — `None`, `Partial`, or `Full`, default `Partial`
- `professionColor` (`string`, optional) — hex color used to generate vanilla-style profession overlays, default `#8A5A2B`
- `tradeElementName` (`string`, optional) — trade element name; defaults to `<economyName>Trades`
- `trades` (`array`, required) — 1-64 canonical villager-trade entries. Each requires `price1` and `offer`; supported fields match `mcpext_create_villager_trade`. At least one `price1`, `price2`, or `offer` must use the currency alias

**Result fields:** `success`, normalized economy/currency/profession/trade names, `currencyResourceLocation`, profession resource location, generated output counts/paths, trade count, currency-reference count, validation results, and composed rollback metadata.

**Verification:** **Test:** create a fully configured ArcaneMarket economy using a sun-coin currency, crafting-table workstation, emerald buying trade, and currency selling trade; create a DefaultMarket economy exercising derived names/defaults, secondary-price inputs, and all currency-alias forms; inspect canonical definitions, generated JSON/Java/tags/textures/localization, and packaged JAR contents; submit duplicate/collision names, missing textures, trades without currency references, invalid tags/levels/counts/POIs/sounds/colors, missing custom item references, and generated-output collisions; force item/profession/trade post-store rollback, inspect `.mcreator` tag metadata, verify concurrent unrelated tag edits survive rollback, and verify preexisting unrelated empty external tags survive rollback; probe NeoForge 1.21.1 legacy output and datapack/Bedrock premutation rejection; build directly, open the trade GUI, and verify exact merchant offers through RCON — **Result:** 28/28 core probes, 24/24 cross-generator probes, 8/8 canonical/generated/JAR checks, direct workspace builds, RCON merchant-offer assertions, exact legacy matrix parity, and real-GPU visual proof passed with persistent evidence under `/home/ubuntu/devin-evidence/villager-economy/`

### `mcpext_create_ore_material`

**Description:** Compose a custom ore block, raw material item, processed material item, block loot table, ore-generation feature, and optional furnace/blast-furnace recipes into one cohesive ore-material progression through MCreator's canonical schema-driven validation/generation pipelines. This is a typed high-level orchestration feature, not a loose legacy duplicate registered into built-in MCP. It validates generator item/block/loot-table/feature/recipe support, complete ore-feature biome attachment before mutation, existing block/item textures, normalized collision-free element names, rarity/creative-tab/mining/drop/generation/cooking inputs, exact vanilla/custom references, and generated-output collisions through the composed canonical helpers. The orchestrator creates items first, then the ore block, silk-aware block loot table, natural ore feature, and cooking recipes in dependency order; verifies canonical element wiring, generated JSON, localization, and recipe references semantically; rejects disabled-recipe inputs that would be ignored; and rolls back every element created by the call atomically when any composed step fails. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `materialName` (`string`, required) — CamelCase base material name used to derive default element names
- `oreTexture` / `rawItemTexture` / `processedItemTexture` (`string`, required) — existing workspace block/item texture names without `.png`
- `oreElementName` / `rawItemElementName` / `processedItemElementName` / `lootTableElementName` / `featureElementName` / `smeltingRecipeElementName` / `blastingRecipeElementName` (`string`, optional) — collision-free CamelCase element names; defaults are `<material>Ore`, `Raw<material>`, `<material>Ingot`, `<material>OreLoot`, `<material>OreFeature`, `<material>Smelting`, and `<material>Blasting`
- `oreDisplayName` / `rawItemDisplayName` / `processedItemDisplayName` (`string`, optional) — display names; default to readable element names
- `materialRarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`, default `COMMON`
- `oreCreativeTab` (`string`, optional) — creative-tab datalist key, default `DECORATIONS`
- `oreHardness` / `oreResistance` (`number`, optional) — finite 0-64000, defaults 3/3
- `vanillaToolTier` (`string`, optional) — `NONE`, `STONE`, `IRON`, or `DIAMOND`, default `STONE`
- `requiresCorrectTool` (`boolean`, optional) — default true
- `oreXpAmountMin` / `oreXpAmountMax` (`integer`, optional) — 0-1024 with min <= max; max defaults to min
- `rawDropCountMin` / `rawDropCountMax` (`integer`, optional) — 1-64 with min <= max; defaults 1/min
- `affectedByFortune` / `explosionDecay` / `silkTouchDropsOre` (`boolean`, optional) — default true; when silk mode is enabled the ore block drops with Silk Touch and raw material drops without it
- `targetTag` (`string`, optional) — vanilla or existing workspace replacement block tag, default `stone_ore_replaceables`
- `veinSize` (`integer`, optional) — 1-64, default 9
- `discardChanceOnAirExposure` (`number`, optional) — finite 0-1, default 0
- `countPerChunk` (`integer`, optional) — 1-64, default 10
- `minY` / `maxY` (`integer`, optional) — absolute Y bounds from -2032 to 2031, defaults 0/64; min must not exceed max
- `heightDistribution` (`string`, optional) — `uniform` or `triangular`, default `uniform`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting natural generation
- `createSmeltingRecipe` / `createBlastingRecipe` (`boolean`, optional) — default true; at least one must remain enabled, and inputs belonging to a disabled recipe type are rejected
- `smeltingXp` / `blastingXp` (`number`, optional) — finite 0-256; defaults 0.7/smelting XP
- `smeltingCookingTime` / `blastingCookingTime` (`integer`, optional) — 1-1000000 ticks, defaults 200/100

**Result fields:** `created`, `atomicRollback`, normalized material/element names, ore/raw/processed item IDs, loot-table and feature resource locations, recipe element names, `silkTouchDropsOre`, `compositionVerified`, and the nested canonical creation results for each composed element.

**Verification:** **Test:** create fully configured Sunstone and smelting-only Moonstone ore materials; inspect canonical/generated loot, feature, biome-modifier, recipe, Java, localization, and packaged JAR outputs; probe missing textures, invalid rarity/tier/ranges/distribution/generation inputs, duplicate/colliding names, disabled or absent recipes, late feature-validation failure, loot/recipe generated-output collisions, and atomic rollback; probe NeoForge 1.21.1 output plus datapack/Bedrock premutation rejection; build directly and run RCON feature/loot/recipe/furnace verification — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/ore-material/`

### `mcpext_create_material_progression`

**Description:** Compose a mineable ore, raw/processed material items, block loot, natural ore generation, furnace/blast-furnace cooking, armor, tools, and equipment crafting recipes into one cohesive mine-smelt-craft-equip progression through MCreator's canonical schema-driven validation/generation pipelines. This is a typed high-level orchestration feature, not a loose legacy duplicate registered into built-in MCP. It prevalidates ore-material inputs, normalized collision-free ore/equipment element names, armor/tool texture targets, generated recipe and repair-tag outputs, generator armor/tool coverage, and disabled-input consistency before mutation. The orchestrator composes the canonical ore-material, armor-set, and tool-set helpers in dependency order; uses the processed ore item as the armor/tool repair and crafting material; verifies canonical equipment and shaped-recipe cross-references semantically; and rolls back created elements, generated equipment textures, owned repair tags, and managed artifact files atomically on failure. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `materialName` (`string`, required) — CamelCase base material name used for display text and derived ore/equipment element names
- `oreTexture` / `rawItemTexture` / `processedItemTexture` (`string`, required) — existing workspace block/item texture names without `.png`
- Ore-material optional fields match `mcpext_create_ore_material`: explicit ore/raw/processed/loot/feature/cooking element names, display names, rarity/creative tab, hardness/resistance/tool tier, XP and raw-drop ranges, fortune/explosion/silk behavior, replacement tag, vein size/air-discard/count/height distribution/biome restrictions, smelting/blasting enablement, XP, and cooking times
- `createArmor` / `createTools` (`boolean`, optional) — default true; at least one must remain enabled, and inputs belonging to a disabled equipment family are rejected
- `includeEquipmentRecipes` (`boolean`, optional) — default true; creates shaped armor/tool recipes using the processed material
- `equipmentColor` (`string`, optional) — hex RGB color used for generated armor and tool textures, default `#6A5ACD`
- Armor optional fields: `enableHelmet`, `enableBody`, `enableLeggings`, `enableBoots`, `armorDisplayName`, `armorTextureTemplate` (`Standard`, `Chainmail`, or `Leather`), `armorCreativeTab`, `armorMaxDamage`, `armorEnchantability`, `armorToughness`, `armorKnockbackResistance`, and `armorImmuneToFire`
- Tool optional fields: `enableSword`, `enablePickaxe`, `enableAxe`, `enableShovel`, `enableHoe`, `toolDisplayName`, `toolCreativeTab`, `toolUsageCount`, `toolEfficiency`, `toolEnchantability`, `toolBlockDropsTier` (`WOOD`, `STONE`, `IRON`, `DIAMOND`, `GOLD`, or `NETHERITE`), and `toolImmuneToFire`

**Result fields:** `created`, `atomicRollback`, normalized material name, processed-material reference, armor/tool/recipe enablement, `compositionVerified`, and nested canonical ore-material, armor-set, and tool-set creation results.

**Verification:** **Test:** create a fully configured Aurorium ore/armor/tool progression, a tools-only Crystalite progression using a custom processed gem without equipment recipes, and an armor-only chestplate-only Amberline progression; inspect canonical ore/armor/tool wiring, equipment recipes, generated textures, repair tags, generated recipe JSON, Java, localization, and packaged JAR outputs; probe collisions, both equipment families disabled, ignored disabled-family inputs, invalid colors/stats/durability, missing textures, invalid cooking/generation inputs, all armor pieces or tools disabled, equipment preflight collisions, vanilla-word bases, rollback, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly and run furnace/blast-furnace/loot-mining/player-equipment/armor-stand RCON verification — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/material-progression/`

### `mcpext_create_dimension_realm`

**Description:** Compose a custom biome, a biome-restricted visible decorative block feature, and a portal-enabled custom dimension with a custom igniter into one atomic realm through MCreator's canonical schema-driven validation/generation pipelines. This is a typed high-level orchestration feature, not a loose legacy duplicate registered into built-in MCP. It prevalidates Java-mod generator support, biome/dimension/feature coverage, collision-free composed element names, required portal textures, disabled-input consistency, custom/default-effect and fixed-time applicability, particle consistency, feature-specific inputs/ranges including overlap with the selected world height, generation-step support, and column-direction generator support before mutation. The orchestrator composes the canonical biome, block-feature, and dimension helpers in dependency order; wires the dimension to the composed biome and restricts the feature to that biome; verifies canonical composition semantically; and rolls back exact created elements atomically on failure. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `realmName` (`string`, required) — CamelCase base name used for the dimension, default `<realmName>Biome`, and default `<realmName>Feature`
- `portalTexture` / `igniterTexture` (`string`, required) — existing workspace block/item texture names without `.png` used by the generated portal block and igniter item
- `dimensionName` / `biomeName` / `featureName` (`string`, optional) — custom composed element names; all resolved names must be distinct and collision-free
- Biome optional fields: `biomeDisplayName`, terrain blocks, sky/fog/grass/foliage/water/water-fog colors, `rainingPossibility`, `temperature`, overworld/cave/Nether spawn booleans (default false so realm biomes stay dimension-local), `treesPerChunk`, `defaultFeatures`, `spawnParticles`, `particle`, and `particlesProbability`
- Dimension optional fields: `worldGenType`, `mainFillerBlock`, `fluidBlock`, `seaLevel`, `useCustomEffects`, `defaultEffects`, cloud/sky/fog/fixed-time/respawn/bed/water-vaporization/ambient-light/coordinate-scale/skylight settings
- Portal optional fields: `portalFrame`, `igniterName`, `igniterRarity`, `portalLuminance`, `portalParticle`, and `portalSound`
- `includeFeature` (`boolean`, optional) — default true; when false all feature-specific inputs are rejected instead of ignored
- Feature optional fields: `featureType` (`simple_block` or `block_column`), `featureBlock`, `featureCountPerChunk`, `featureMinY`, `featureMaxY`, `featureHeightDistribution`, `featureGenerationStep`, `featureScheduleTick`, `featureColumnHeight`, `featureDirection`, and `featurePrioritizeTip`

**Result fields:** `created`, `atomicRollback`, normalized realm name, composed element names and biome/dimension/feature IDs, `includeFeature`, portal/igniter enablement, `compositionVerified`, and nested canonical biome, feature, and dimension creation results.

**Verification:** **Test:** create a fully configured Aetherion realm, a featureless custom-name realm, a void/default-effects realm, and a particle-inferred realm; inspect canonical dimension/biome/feature wiring, generated worldgen JSON, biome modifiers, portal/teleporter Java, localization, and packaged JAR outputs; probe collisions, missing textures, duplicate derived names, ignored disabled inputs, invalid feature ranges outside world height, incompatible fixed-time/effect combinations, fixed-time values without fixed time, generation steps, atomic rollback, NeoForge 1.21.1 fixed-time output, and datapack/Bedrock premutation rejection; build directly, enter the generated portal through RCON/player teleportation, verify the custom dimension/biome and real feature blocks in-world, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/dimension-realm/`

### `mcpext_create_keybind`

**Description:** Create a validated canonical key binding through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator support, trigger-key datalist mappings, generator-appropriate built-in or Java-safe custom categories, existing-procedure return/dependency compatibility, command/procedure input exclusivity, derived procedure-name collisions, and generated-output collisions before mutation. Optional press/release server commands are compiled into canonical execute-command procedure elements. The helper stores and regenerates the canonical keybind, verifies generated network/key-mapping/procedure output and localization semantically, and rolls back all created elements atomically on failure. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase keybind element name
- `triggerKey` (`string`, required) — keyboard or mouse trigger from the active generator key-button datalist, such as `G`, `F1`, `SPACE`, `ENTER`, `MOUSELEFT`, or `MOUSERIGHT`
- `keyBindingName` (`string`, optional) — controls-menu display name, defaulting to a spaced form of `elementName`
- `category` (`string`, optional) — built-in controls category for the active generator or a lowercase custom category using letters, digits, and underscores; modern generators use constants such as `movement`, `misc`, `multiplayer`, `gameplay`, `inventory`, `creative`, `spectator`, and `debug`, while legacy generators use their own built-ins such as `ui`
- `onKeyPressed` / `onKeyReleased` (`string`, optional) — existing non-returning procedure references compatible with keybind dependencies; release procedures may also use `pressedms`
- `pressCommand` / `releaseCommand` (`string`, optional) — server commands compiled into canonical press/release execute-command procedures
- `pressProcedureName` / `releaseProcedureName` (`string`, optional) — explicit names for command-generated procedures, valid only with the matching command input

**Result fields:** canonical creation fields plus normalized trigger/name/category, `networkPayloadId`, `controlsLocalizationKey`, generated command-procedure metadata, `generatedOutputs`, `validationResults`, and `atomicRollback`.

**Verification:** **Test:** create a command-free keybind, command-driven keybinds with custom categories, existing-procedure reuse, and a visual `G` keybind whose press/release commands create redstone/lapis walls; inspect canonical keybind/procedure definitions, generated shared key-mapping registration, network payload dispatch, generated command procedures, localization, and packaged JAR classes; probe invalid keys/categories, missing/non-procedure references, input conflicts, newlines, explicit/derived procedure collisions, generated-output collisions, duplicate names, rollback, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, reset and physically press `G` with xdotool after stable client input, verify both server-side walls through RCON, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/keybind/`

### `mcpext_create_painting`

**Description:** Create a validated canonical painting through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator painting/texture support, block-pixel dimensions, title/author text, exact existing-texture dimensions, color/input applicability, generated texture/output collisions, and canonical painting-variant output collisions before mutation. When no texture is supplied, the helper creates deterministic geometric pixel art at the requested resolution; when a texture is supplied, it must be an existing simple workspace `other` texture whose PNG dimensions exactly match `width x height`. The helper stores and regenerates the canonical painting, writes the registry-named painting texture with atomic bytes and concurrent-modification protection, verifies painting-variant JSON, vanilla placeable-tag membership, localization, and texture contents semantically, and rolls back element state plus newly created texture artifacts atomically on failure. Byte-identical source/target texture artifacts left behind by deletion may be reused; differing replacement content is rejected rather than overwritten. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase painting element name
- `texture` (`string`, optional) — existing simple workspace `other` texture name without `.png`; omit to generate deterministic geometric art
- `width` / `height` (`integer`, optional) — painting dimensions in pixels, each a multiple of 16 from 16 through 256; both default to 16 (one block)
- `title` (`string`, optional) — human-readable painting title, defaulting to a spaced form of `elementName`
- `author` (`string`, optional) — painting author, defaulting to the workspace author or `MCreatorMCP`
- `primaryColor` / `secondaryColor` (`string`, optional) — generated-art colors as `#RRGGBB`, valid only when `texture` is omitted

**Result fields:** canonical creation fields plus title/author, pixel and block dimensions, texture/generated-texture metadata, registry painting-texture path, `paintingVariant`, entity selector, `generatedOutputs`, `validationResults`, and `atomicRollback`.

**Verification:** **Test:** create default, large rectangular, custom-texture, same-name-texture, deletion/recreation, collision, and visual `Aurora Vista` paintings; inspect canonical definitions, painting-variant JSON, vanilla placeable tags, localization, byte-identical texture copies, and packaged JAR resources; probe duplicate names, invalid dimensions/colors/text input, missing or wrong-sized textures, generated-output/source/target texture collisions, atomic rollback, byte-identical artifact reuse, differing replacement-target protection, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, summon/verify the painting entity through RCON, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/painting/`

### `mcpext_create_banner_pattern`

**Description:** Create a validated canonical banner pattern through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator banner-pattern/texture support, display text, exact 64x64 source textures, generated texture/output collisions, canonical banner-pattern JSON output collisions, file-only or otherwise unpreserved shared no-item-required tag content while preserving explicit workspace tag membership, differing pre-existing en_us banner color labels, and banner/shield target-texture collisions before mutation. When textures are omitted, the helper generates coordinated deterministic geometric banner and shield art; when only one texture is supplied, the other reuses it. The helper stores and regenerates the canonical banner pattern, atomically writes canonical `textures/entity/banner/<registry>.png` and `textures/entity/shield/<registry>.png` copies without overwriting differing replacement content, verifies banner-pattern JSON, all sixteen color localization keys, optional no-item-required tag membership, and byte-identical target textures semantically, and rolls back element state plus newly created texture artifacts atomically on failure. Byte-identical artifacts left behind by deletion may be reused; differing replacement content is rejected rather than overwritten. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase banner-pattern element name
- `name` (`string`, optional) — human-readable pattern name shown by looms and banner/shield descriptions, defaulting to a spaced form of `elementName`
- `texture` (`string`, optional) — existing simple workspace `other` texture name without `.png` for the banner; must be exactly 64x64. If omitted, `shieldTexture` is reused when supplied; otherwise deterministic geometric art is generated
- `shieldTexture` (`string`, optional) — existing simple workspace `other` texture name without `.png` for the shield; must be exactly 64x64. If omitted, `texture` is reused when supplied; otherwise coordinated deterministic art is generated
- `requireItem` (`boolean`, optional) — whether the pattern requires a banner-pattern item instead of appearing in the loom by default, default `false`; this helper creates only the pattern

**Result fields:** canonical creation fields plus display name, registry name, require-item behavior, banner/shield texture metadata and canonical target paths, generated-output paths, validation results, and atomic rollback metadata.

**Verification:** **Test:** create generated, custom-texture, single-texture fallback, deletion/recreation, collision, and visual banner patterns; inspect canonical definitions, banner-pattern JSON, no-item-required tags, all sixteen color localizations, byte-identical canonical target textures, and packaged JAR resources; probe duplicate names, invalid names/textures/dimensions, generated-output/source/banner-target/shield-target collisions, externally authored or noncanonical no-item-required tag protection, differing pre-existing banner localization protection, atomic rollback, byte-identical artifact reuse, differing replacement-target protection, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, place a wall banner with explicit pattern NBT, verify it through RCON, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/banner-pattern/`

### `mcpext_create_armor_trim`

**Description:** Create a validated canonical armor trim through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator armor-trim/armor-texture support, display text, concrete smithing-template item references, vanilla armor-trim-template reuse, existing armor-trim and orphaned generated smithing-recipe template conflicts, exact 64x32 armor layer textures, generated source/target texture collisions, canonical trim-pattern/recipe/palette output collisions, and differing pre-existing `en_us` trim names before mutation. When no armor texture base is supplied, the helper generates deterministic transparent grayscale humanoid and leggings trim layers using vanilla trim-palette shades; when one is supplied, both `<base>_layer_1.png` and `<base>_layer_2.png` must exist. The helper stores and regenerates the canonical armor trim, verifies trim-pattern JSON, smithing-recipe template/base/addition/pattern output, trim-palette metadata, localization, and byte-identical copied humanoid/leggings textures semantically, and rolls back element state plus newly created texture artifacts atomically on failure. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase armor-trim element name
- `name` (`string`, optional) — human-readable trim-pattern name, defaulting to a spaced form of `elementName`
- `item` (`string`, optional) — concrete smithing-template item/block reference; defaults to `minecraft:paper`. Vanilla armor-trim smithing templates, air, tags, missing references, and items already used by another armor trim or generated smithing-trim recipe are rejected
- `armorTextureFile` (`string`, optional) — existing workspace armor texture base name without `.png` and without `_layer_1`/`_layer_2`; both layer PNGs must exist and be exactly 64x32. If omitted, deterministic transparent grayscale trim layers are generated

**Result fields:** `created`, `atomicRollback`, armor-trim ID, translation key, normalized item, texture base/source/target paths, whether textures were generated, generated-output paths, and validation results.

**Verification:** **Test:** create generated, custom-texture, custom-template-item, and visual armor trims; inspect canonical definitions, trim-pattern JSON, smithing recipes, palette metadata, localization, byte-identical canonical texture copies, and packaged JAR resources; probe duplicate names, explicit air/tags/vanilla trim templates, missing/wrong-sized/suffixed armor textures, template conflicts including orphaned generated recipes, generated-output/source/target collisions, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, equip an armor stand with trim-component armor through RCON, verify the custom smithing recipe registration, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/armor-trim/`

### `mcpext_create_command`

**Description:** Create a validated canonical basic Brigadier command through MCreator's schema-driven generated-Java validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator command/procedure support, unique lowercase command literals, command availability type, permission level, required mutually exclusive behavior inputs, existing non-returning procedure dependency compatibility, generated procedure-name/generated-output collisions, and server-command syntax constraints before mutation. A single `actionCommand` becomes a canonical entity-aware execute-command procedure that executes as the source entity UUID and source rotation while retaining the source level and coordinates supplied by the command caller, with an entity-absent fallback for non-entity sources that is evaluated before the entity action so removal actions cannot execute twice; alternatively an existing procedure compatible with command-provided `x`/`y`/`z`/`world`/`entity`/`arguments` dependencies can be reused. Client-side commands reject server-side procedures before mutation. The helper stores and regenerates the command, verifies command literal registration, registration event, permission/availability behavior, executable procedure invocation, and generated command-procedure output semantically, and rolls back exact created elements atomically on failure. Unsupported datapack and Bedrock generators reject before mutation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase command element name
- `commandName` (`string`, optional) — lowercase Brigadier command literal using letters, digits, and underscores; defaults to the snake_case element name and must not already be used by another workspace command
- `type` (`string`, optional) — `STANDARD`, `CLIENTSIDE`, `SINGLEPLAYER_ONLY`, or `MULTIPLAYER_ONLY`, default `STANDARD`
- `permissionLevel` (`string`, optional) — `No requirement` or numeric level `1` through `4`; defaults to MCreator's restrictive level `4`
- `procedure` (`string`, optional) — existing non-returning procedure element to execute; incompatible with `actionCommand`
- `actionCommand` (`string`, optional) — one server command, without a leading `/` or control characters/newlines, executed through a generated canonical entity-aware execute-command procedure that preserves the source entity UUID/rotation when present and the caller-supplied source level/coordinates in all cases; incompatible with `procedure` and rejected for `CLIENTSIDE` commands
- `procedureName` (`string`, optional) — CamelCase generated action-procedure element name, defaulting to `<elementName>Action` and used only with `actionCommand`

**Result fields:** canonical creation fields plus command name, type, permission level, referenced procedure, generated-output paths, optional generated action-procedure metadata/dependencies, validation results, and atomic rollback metadata.

**Verification:** **Test:** create default, custom-action, existing-procedure, client/singleplayer/multiplayer, and visual commands; inspect canonical definitions, generated registration/procedure Java, full-regeneration dependency-aware invocations, and packaged JAR classes; probe duplicate elements/literals, invalid literal/type/permission values, missing/exclusive behavior inputs, missing/non-procedure/unsupported-dependency references, slash/control/overlong action commands, client-side action-command incompatibility, generated-output collisions, atomic rollback, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, execute the custom command as a player through RCON, verify its persistent world mutation, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/basic-command/`

### `mcpext_create_creative_tab`

**Description:** Create a validated canonical custom creative inventory tab through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod generator creative-tab support, collision-free element names, display text, concrete generator-supported icon references, initial content element existence/type/generator coverage/code-lock state, duplicate element aliases, generated localization collisions, and stale nonempty creative-tab ordering metadata before mutation. Vanilla `minecraft:` item or item-form-block IDs resolve through modern subtype-aware datalist mappings; multi-item family entries, tags, air, missing references, and external namespaces are rejected. The helper stores one canonical tab, establishes deterministic custom ordering metadata, and optionally assigns up to 32 existing item-producing block/item-style elements through canonical generated-JSON element updates in the supplied order without removing their existing vanilla/custom tab memberships. When initial contents are supplied, the generated shared creative-tab registration is verified semantically for registration, translation key, concrete icon, display-item ordering, search bar, hidden title, and canonical ordering metadata; localization is verified for every creation. Unsupported datapack and Bedrock generators reject before mutation. Failure after mutation rolls back modified element memberships, ordering metadata, and the created tab atomically. Empty tabs are canonical but intentionally do not emit a runtime creative-tab registration until item-producing content is assigned, matching MCreator generator behavior. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase creative-tab element name
- `displayName` (`string`, optional) — creative-inventory display name, defaulting to a spaced form of `elementName`; control characters are rejected
- `icon` (`string`, optional) — concrete item or item-form-block reference used as the tab icon, default `Blocks.STONE#0`; accepts datalist keys, vanilla `minecraft:` IDs, or workspace custom item/block references, including exact multi-item suffixes where appropriate
- `showSearch` (`boolean`, optional) — add a search bar inside the custom tab, default `false`
- `hideTitle` (`boolean`, optional) — hide the tab title inside the creative inventory, default `false`
- `initialElements` (`array[string]`, optional) — up to 32 existing item-producing workspace elements to assign to this tab in the supplied order; exact element names or registry-name aliases are accepted and duplicates are rejected

**Result fields:** canonical creation fields plus display/icon/search/title configuration, custom tab key, localization key, initial element names/count, generated shared creative-tab output path when present, registration verification state, validation results, and atomic rollback metadata.

**Verification:** **Test:** create empty, ordered-content, vanilla-icon/block-content, deletion/recreation, and visual custom tabs; inspect canonical definitions, item memberships, ordering metadata, generated shared creative-tab Java, localization, and packaged JAR classes/resources; probe missing/invalid/duplicate names, control-character display text, family/tag/air/external icon references, missing/duplicate/excessive initial elements, tab elements as content, NeoForge 1.21.1 output, and datapack/Bedrock premutation rejection; build directly, open the creative inventory in-game, and capture GPU visual proof of the generated tab and contents — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/creative-tab/`

### `mcpext_create_special_entity`

**Description:** Create a validated canonical boat, chest boat, raft, or chest raft through MCreator's schema-driven special-entity validation/generation pipeline. This is a typed canonical migration feature, not a loose legacy duplicate registered into built-in MCP. It validates generator special-entity/texture support, entity type, display text, rarity, creative-tab references, exact vanilla boat texture dimensions, square item textures, generated texture/copy-target collisions, procedure return/dependency compatibility, item/entity registration collisions, and generated-output collisions before mutation. When textures are omitted, the helper creates deterministic plank-style entity textures and boat item icons in the correct dimensions. On modern NeoForge generators it verifies the generated custom entity class, entity/item registration, boat renderer/model layer, dispense behavior, localization, creative-tab membership, entity/item boat tags, and copied entity texture semantically. On boat-type enum-extension generators such as NeoForge 1.21.1 it verifies the enum boat variant, boat item, dispense behavior, item localization/model/tag, and texture copy instead; collision procedures are rejected there because that generator cannot implement them. Unsupported datapack and Bedrock generators reject before mutation. Failure rolls back exact created elements plus newly created texture/copy artifacts atomically; byte-identical artifacts left behind by deletion may be reused without overwriting differing user content. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase special-entity element name
- `entityType` (`string`, optional) — `Boat`, `ChestBoat`, `Raft`, or `ChestRaft`; omitted values default to `Boat`, with chest/raft types inferred from element names ending in `ChestBoat`, `ChestRaft`, or `Raft`
- `displayName` (`string`, optional) — human-readable entity/item name, defaulting to MCreator's readable boat-with-chest wording
- `entityTexture` (`string`, optional) — existing simple workspace entity texture without `.png`; must be exactly 128x64 for boats/rafts or 128x128 for chest variants. Omit to generate a deterministic texture
- `itemTexture` (`string`, optional) — existing square workspace item texture without `.png`, using dimensions that are a multiple of 16 from 16 through 1024. Omit to generate a deterministic boat icon
- `primaryColor` / `secondaryColor` (`string`, optional) — generated-texture colors as `#RRGGBB`, valid when at least one texture is generated
- `creativeTab` (`string`, optional) — one creative-tab key, default `TOOLS`; mutually exclusive with `creativeTabs`
- `creativeTabs` (`array[string]`, optional) — up to 16 creative-tab keys, or an empty array for no creative tab; mutually exclusive with `creativeTab`
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`, default `COMMON`
- `onTickUpdate` (`string`, optional) — existing non-returning procedure compatible with `x/y/z/world/entity` dependencies
- `onPlayerCollidesWith` (`string`, optional) — existing non-returning procedure compatible with `x/y/z/world/entity/sourceentity` dependencies; rejected on enum-extension generators that cannot implement collision hooks

**Result fields:** canonical creation fields plus entity type/display/rarity/creative tabs, texture/generated-texture metadata, procedure references, implementation shape (`custom-entity` or `boat-type-enum-extension`), item/entity identifiers, give/summon commands where applicable, `generatedOutputs`, `validationResults`, and `atomicRollback`.

**Verification:** **Test:** create generated boats, inferred chest rafts, existing-texture rafts, procedure-linked boats, deletion/recreation fixtures, and a visual Aurora boat; inspect canonical JSON, generated entity/registration/model/item/tag/localization/texture output, NeoForge 1.21.1 enum-extension output, and packaged JAR entries; probe invalid types/rarities/tabs/textures/colors/procedures, duplicate/overlapping names, stale generated outputs, differing generated-texture/copy-target collisions, atomic cleanup, and datapack/Bedrock premutation rejection; build directly, summon and orbit the generated boat in-game, verify it through RCON, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/special-entity/`

### `mcpext_create_music_disc`

**Description:** Create a validated canonical music-disc item through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed canonical generation feature, not a loose legacy duplicate registered into built-in MCP. It validates Java-mod item and sound support, collision-free element names, existing item textures, creative-tab/rarity inputs, sound configuration exclusivity, custom sound resource names/files/categories, vanilla or existing workspace sound references, canonical length/comparator ranges, detached definitions, localization collisions, shared `minecraft:music_discs` tag contents (including file-only entries for the proposed disc ID), existing generated `sounds.json` canonicality, and generated-output collisions before mutation. The helper either imports one or more `.ogg` files as a new canonical sound event or reuses an existing vanilla/custom sound, creates one canonical item with music-disc fields through the canonical item pipeline, verifies the jukebox-song JSON, music-disc tag membership, generated sound registration, item outputs, and localization semantically, rejects unsupported datapack/Bedrock generators before mutation, and rolls back the exact created item, imported sound event, copied audio files, localization values, and managed tag entries atomically on failure. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase music-disc item element name
- `texture` (`string`, required) — existing workspace item texture without `.png`
- `displayName` (`string`, optional) — human-readable item name, defaulting to a readable form of the element name
- `soundEvent` (`string`, optional) — existing vanilla or workspace sound reference, including reverse-mapped modern IDs such as `minecraft:music_disc.cat` and legacy keys such as `minecraft:record.cat`; mutually exclusive with `audioFiles`
- `soundName` (`string`, optional) — new workspace sound-event resource name when importing audio, defaulting to the element registry name
- `audioFiles` (`array[string]`, optional) — existing local `.ogg` files to import as the disc sound; mutually exclusive with `soundEvent`
- `category` (`string`, optional) — imported sound category, default `record`
- `subtitle` (`string`, optional) — imported sound subtitle text
- `musicDiscDescription` (`string`, optional) — jukebox-song description, defaulting to `displayName`
- `lengthInTicks` (`integer`, optional) — song length from 1 to 72000 ticks, default 100
- `comparatorOutput` (`integer`, optional) — comparator analog output from 0 to 15, default 0
- `creativeTab` (`string`, optional) — creative-tab key, default `TOOLS`
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`, default `UNCOMMON`

**Result fields:** canonical creation fields plus sound reference/sound event metadata, disc description/length/comparator output, generated outputs, composition verification state, validation results, and atomic rollback metadata.

**Verification:** **Test:** create imported-sound, existing-custom-sound, vanilla-sound, shared-tag, and visual music discs; inspect canonical item JSON, jukebox-song JSON, generated item/sound/tag/localization outputs, NeoForge 1.21.1 output, and packaged JAR entries; probe missing/conflicting/foreign sound inputs, invalid lengths/comparator values, missing textures, creation-only categories, duplicates, file-only shared-tag entries (including the proposed disc ID), file-only/noncanonical generated sound-manifest content, output collisions, and rollback; build directly, place the visual disc in item frames/a jukebox in-game, verify it through RCON, and capture GPU visual proof — **Result:** final verification results are recorded in `DEVIN_PROGRESS.md` and `TEST_RESULTS.md` with persistent evidence under `/home/ubuntu/devin-evidence/music-disc/`

### `mcpext_create_block_feature`

**Description:** Create a validated canonical simple-block or block-column feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This completes the typed built-in migration of the non-ore `createDatapackFeature` cases rather than duplicating upstream primitives or writing datapack files directly: it validates the feature type, concrete placed block, per-chunk count, canonical-editor absolute height range/distribution, generation step, individual vanilla or custom biome restrictions, feature-specific option applicability, generator biome-attachment output support, and generated-output collisions before mutation. Creation builds canonical Feature Blockly XML containing the selected block feature plus count/in-square/height/biome placement, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, verifies written configured/placed feature and biome-modifier outputs exist and semantically match the preview, checkpoints successful creation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy datapack direct-file behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new block feature element
- `featureType` (`string`, optional) — `simple_block` or `block_column`, default `simple_block`
- `block` (`string`, optional) — concrete block using a `Blocks.*` datalist key, vanilla `minecraft:` ID, or custom block element; tags, wildcard entries, missing custom blocks, air, and external namespaces are rejected, default stone
- `countPerChunk` (`integer`, optional) — constant placement attempts per chunk from 1-64, default 10
- `minY` / `maxY` (`integer`, optional) — absolute Y bounds from -2032 to 2031, defaults 0/64; `minY` must not exceed `maxY`
- `heightDistribution` (`string`, optional) — `uniform` or `triangular`, default `uniform`
- `generationStep` (`string`, optional) — canonical generation-step key supported and mapped by the active generator, default `UNDERGROUND_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage. Tags, duplicates, missing references, and external namespaces are rejected
- `scheduleTick` (`boolean`, optional) — simple-block-only canonical schedule-tick flag, default false; rejected for block columns
- `columnHeight` (`integer`, optional) — block-column-only height from 1-64, default 5; rejected for simple blocks
- `direction` (`string`, optional) — block-column-only `DOWN`, `UP`, `NORTH`, `SOUTH`, `WEST`, or `EAST`, default `UP`; rejected for simple blocks
- `prioritizeTip` (`boolean`, optional) — block-column-only canonical tip-priority flag, default false; rejected for simple blocks

**Result fields:** canonical creation fields plus `featureType`, `block`, `countPerChunk`, `minY`, `maxY`, `heightDistribution`, `generationStep`, `restrictionBiomeCount`, feature-specific simple/column options, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom simple-block features, directional block-column features, canonical-editor height-boundary features, dense glowstone/redstone visual features, and duplicate-name fixtures; inspect canonical XML/JSON, generated configured/placed feature and NeoForge biome-modifier JSON, and packaged JAR entries; submit invalid feature types, item/tag/air/missing block references, invalid numeric ranges, inverted heights, invalid distributions/generation steps, tag/external/missing/duplicate biome restrictions, incompatible simple/column options, duplicate elements, stale generated-output collisions, and forced mutation-time generation failures — **Result:** all 80 core probes and 38/38 cross-generator probes passed, invalid inputs left the workspace unchanged or rolled back completely, forced mutation failure removed element/generated outputs, `neoforge-1.21.1` generated valid block-column output, rejected unsupported `scheduleTick` before mutation while accepting simple blocks without that option, modern `datapack-26.3.x` and legacy `datapack-1.21.1` were rejected because they do not attach feature elements to biomes (including a `CrystalBiomeModifier` regression case), and Bedrock addons were rejected before mutation, direct workspace Gradle build passed, and real-GPU in-world capture showed generated glowstone/redstone block formations (`/home/ubuntu/devin-evidence/block-feature/block-probes.json`, `/home/ubuntu/devin-evidence/block-feature/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/block-feature/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/block-feature/jar-inspection.txt`, `/home/ubuntu/devin-evidence/block-feature/worldgen-scan-rcon.log`, `/home/ubuntu/devin-evidence/block-feature/verify-inworld-visual.jsonlog`)

### `mcpext_create_tree_feature`

**Description:** Create a validated canonical simple tree feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, tree shape, concrete soil/trunk/foliage blocks, height and count ranges, generation step, individual biome restrictions, canonical Feature Blockly XML, generated tree provider/placer output, surface-heightmap placement, biome attachment, and generated-output collisions before mutation. Creation serializes the selected simple tree shape plus count/in-square/world-surface-heightmap/biome placement, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports both modern direct blockstate-provider output and legacy wrapped configured-feature output, rejects generators without biome attachment before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new tree feature element
- `treeType` (`string`, optional) — `oak`, `acacia`, `dark oak`, `jungle bush`, `mega jungle`, or `fancy oak`; separators/case are normalized, default `oak`
- `dirtBlock` (`string`, optional) — concrete soil block using a `Blocks.*` key, vanilla `minecraft:` ID, or custom block element; default dirt
- `trunkBlock` (`string`, optional) — concrete trunk block; default oak log
- `foliageBlock` (`string`, optional) — concrete foliage block; default oak leaves
- `baseHeight` (`integer`, optional) — base trunk height 1-32, default 4
- `heightVariationA` / `heightVariationB` (`integer`, optional) — trunk-height variation values 0-24, defaults 2/0
- `forceDirt` (`boolean`, optional) — force the soil provider directly instead of the modern cannot-replace-below-tree-trunk rule; default false
- `ignoreVines` (`boolean`, optional) — canonical tree ignore-vines flag; default true
- `countPerChunk` (`integer`, optional) — constant placement attempts per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `treeType`, block references, height values, `forceDirt`, `ignoreVines`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create every supported tree shape, a custom gold/redstone visual tree, force-dirt/vine/biome-restricted variants, duplicate-name fixtures, stale-output collisions, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid tree types, item/tag/air/missing block references, invalid heights/counts/generation steps, biome validation failures, and unsupported generators — **Result:** 91/91 core probes, 32/32 cross-generator probes, and 15/15 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy wrapped tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature twice and proved trunk/foliage blocks; the GPU proof is `/home/ubuntu/devin-evidence/tree-feature/tree_feature_visual_5min.mp4` (306.834s, SHA-256 `613fa46fed93d28d969f29bceec24ae0425301e56c2c01fc358cac2fa92c8f8c`) (`/home/ubuntu/devin-evidence/tree-feature/video-validation.json`, `/home/ubuntu/devin-evidence/tree-feature/tree-feature-rcon-verification.json`).

### `mcpext_create_random_patch_feature`

**Description:** Create a validated canonical random-patch worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete patch blocks, tries/spread/count ranges, placement condition, schedule-tick support, generation step, individual biome restrictions, canonical Feature Blockly XML, generated patch/simple-block output, surface-heightmap placement, biome attachment, and generated-output collisions before mutation. Creation serializes count/in-square/world-surface-heightmap/biome placement, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern `simple_random_selector` output and legacy nested `random_patch` output, rejects unsupported generators or legacy `scheduleTick` before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new random-patch feature element
- `block` (`string`, optional) — concrete block placed by the patch using a `Blocks.*` key, vanilla `minecraft:` ID, or custom block element; default red tulip
- `tries` (`integer`, optional) — patch placement tries 1-4096, default 128
- `xzSpread` / `ySpread` (`integer`, optional) — horizontal/vertical patch spread radii 0-16, defaults 7/3
- `condition` (`string`, optional) — `air`, `air_or_water`, `replaceable`, `solid`, `would_survive`, or `true`; separators/case are normalized, default `air`
- `scheduleTick` (`boolean`, optional) — schedule a block tick for the simple block placement when the active generator emits that modern output; default false
- `countPerChunk` (`integer`, optional) — constant patch placement attempts per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `block`, `tries`, `xzSpread`, `ySpread`, `condition`, `scheduleTick`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom patches across every supported placement condition, schedule-tick and biome/count variants, duplicate-name fixtures, stale-output collisions, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid blocks/conditions/ranges/generation steps/biomes and unsupported generators — **Result:** 108/108 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy nested random-patch output while datapack/Bedrock rejected before mutation; RCON placed the visual feature twice and scanned/restored generated gold blocks; the GPU proof is `/home/ubuntu/devin-evidence/random-patch-feature/random_patch_feature_visual_5min.mp4` (306.634s, SHA-256 `8912dde406fd57398ce48872436e005c51f26e395b427cefc5aaceb871c85501`) (`/home/ubuntu/devin-evidence/random-patch-feature/video-validation.json`, `/home/ubuntu/devin-evidence/random-patch-feature/random-patch-rcon-verification.json`).


### `mcpext_create_geode_feature`

**Description:** Create a validated canonical layered geode worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete shell/filling/crystal blocks including hollow air filling, crystal list shape, layer scale, invalid-block threshold, rarity and absolute height ranges, generation step, individual biome restrictions, canonical Feature Blockly XML, generated layered geode output, exact rarity/in-square/uniform-height/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical geode feature and placement chain, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern direct `minecraft:geode` output and legacy wrapped configured-feature output, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new geode feature element
- `fillingBlock` (`string`, optional) — geode filling block; `minecraft:air` is supported for hollow geodes and is the default
- `innerLayerBlock` / `alternateInnerLayerBlock` / `middleLayerBlock` / `outerLayerBlock` (`string`, optional) — concrete shell layer blocks using `Blocks.*` keys, vanilla `minecraft:` IDs, or custom block elements; defaults match vanilla amethyst geode layers
- `crystalBlocks` (`array[string]`, optional) — 1-16 concrete crystal/inner-placement blocks in placement order; defaults to vanilla small/medium/large amethyst buds and amethyst cluster
- `size` (`number`, optional) — geode scale 0.01-1.0 scaling canonical layer radii, default 1.0
- `invalidBlocksThreshold` (`integer`, optional) — invalid surrounding blocks tolerated before placement fails, 0-4096, default 1
- `rarity` (`integer`, optional) — one-in-N chunk rarity filter 1-1024, default 24
- `minY` / `maxY` (`integer`, optional) — absolute generation height bounds -2032 through 2031, defaults -58/30
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `LOCAL_MODIFICATIONS`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus shell/filling/crystal block references, `size`, `invalidBlocksThreshold`, `rarity`, `minY`, `maxY`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom geodes with scaled layers, custom block references, hollow air filling, single-crystal and multi-crystal lists, biome-restricted variants, duplicate-name fixtures, stale-output collisions, and forced generation failures; inspect canonical XML, generated feature/placed-feature/biome-modifier JSON, and packaged JAR entries; submit invalid blocks/lists/ranges/heights/generation steps/biomes and unsupported generators — **Result:** 86/86 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy wrapped geode output while datapack/Bedrock rejected before mutation; RCON placed the visual feature and scanned/restored generated shell/crystal blocks (gold_block 10/10, diamond_block 692/692, obsidian 684/684, copper_block 688/688); the GPU proof is `/home/ubuntu/devin-evidence/geode-feature/geode_feature_visual_5min.mp4` (307.234s, SHA-256 `be2438dadef93940bac8431afc3a941b6e47b419af3783238340e43800b0f5f1`) (`/home/ubuntu/devin-evidence/geode-feature/video-validation.json`, `/home/ubuntu/devin-evidence/geode-feature/geode-rcon-verification.json`).

### `mcpext_create_lake_feature`

**Description:** Create a validated canonical lake worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, lava/custom-fluid fill references, solid non-fluid barrier references, rarity, generation step, individual biome restrictions, canonical Feature Blockly XML, generated lake configured-feature output, exact rarity/in-square/surface-heightmap/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical lake feature and placement chain, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern direct `minecraft:lake` output and legacy wrapped configured-feature output, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Vanilla water is rejected because MCreator warns that naturally generated water lake features can crash during world generation. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new lake feature element
- `fluidBlock` (`string`, optional) — lava or a custom fluid element using a `Blocks.*` key, vanilla `minecraft:` ID, or supported `CUSTOM:` reference; defaults to lava. Vanilla water, waterlogged/non-fluid blocks, and solid blocks are rejected before mutation
- `borderBlock` (`string`, optional) — solid non-fluid barrier block using a `Blocks.*` key, vanilla `minecraft:` ID, or custom block element; defaults to stone. Vanilla/custom fluid blocks are rejected before mutation
- `rarity` (`integer`, optional) — one-in-N chunk rarity filter 1-1024, default 8
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `LAKES`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `fluidBlock`, `borderBlock`, `rarity`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom lakes with custom rarity and fluid/barrier block references, biome-restricted variants, duplicate-name fixtures, stale-output collisions, and forced generation failures; inspect canonical XML, generated feature/placed-feature/biome-modifier JSON, and packaged JAR entries; submit water fluids, waterlogged/non-fluid fills, fluid barriers, invalid blocks/ranges/generation steps/biomes, and unsupported generators — **Result:** 76/76 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid direct lake output while datapack/Bedrock rejected before mutation; RCON placed the visual feature and scanned/restored generated lava/gold-barrier blocks (lava 109/109, gold_block 188/188); the GPU proof is `/home/ubuntu/devin-evidence/lake-feature/lake_feature_visual_5min.mp4` (306.75s, SHA-256 `0180ae86511cc81fa30e8b56fbdf28a280b9f368ccbda4404dedeef99a3de5bf`) (`/home/ubuntu/devin-evidence/lake-feature/video-validation.json`, `/home/ubuntu/devin-evidence/lake-feature/lake-rcon-verification.json`).

### `mcpext_create_huge_fungus_feature`

**Description:** Create a validated canonical huge fungus worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete ground/stem/hat/decor block references, the planted flag, bedrock ground rejection (vanilla count-on-every-layer placement skips positions above bedrock), placement count range, generation step, individual biome restrictions, canonical Feature Blockly XML, generated huge-fungus configured-feature output, exact count-on-every-layer/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical huge fungus feature (valid base block, stem, hat, decor, replaceable-by-trees block predicate) and the vanilla count-on-every-layer placement chain (the mechanism vanilla nether fungus vegetation uses, since heightmap placement resolves to the bedrock roof in nether-like dimensions), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern primitive-string blockstate output and legacy `config`-wrapped object blockstate output, fails closed when a generator emits a `planted` value strict boolean codecs cannot parse as the requested state, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new huge fungus feature element
- `groundBlock` (`string`, optional) — valid base block the fungus grows on, using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to crimson nylium
- `stemBlock` (`string`, optional) — stem block forming the fungus trunk; defaults to crimson stem
- `hatBlock` (`string`, optional) — hat block forming the fungus cap; defaults to nether wart block
- `decorBlock` (`string`, optional) — decor block scattered on the cap; defaults to shroomlight
- `planted` (`boolean`, optional) — bonemeal-grown behavior flag, default false for natural world generation
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `groundBlock`, `stemBlock`, `hatBlock`, `decorBlock`, `planted`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom/planted/restricted huge fungi, custom ground/stem/hat/decor variants, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing/custom/external/air references for all four block inputs, invalid count/generation-step/biome values, and unsupported generators — **Result:** 86/86 core probes, 35/35 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy `config`-wrapped huge-fungus output and rejected the unparseable legacy string `planted` case before mutation while datapack/Bedrock rejected before mutation; RCON placed the visual feature cluster twice (ten successful placements) and scanned/restored generated stem/hat/decor blocks (redstone_block 94, diamond_block 442, emerald_block 19); the strict-smoothness GPU proof is `/home/ubuntu/devin-evidence/huge-fungus-feature/fungus_feature_visual_5min.mp4` (305.0s, SHA-256 `3135c1b2f1761dc5ec60cfbe88c12d7310117c92289f48f09222a10c4bc5e64e`) (`/home/ubuntu/devin-evidence/huge-fungus-feature/fungus-rcon-verification.json`).

### `mcpext_create_spring_feature`

**Description:** Create a validated canonical spring worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, water/lava/custom-fluid references (flowing variants rejected), concrete solid non-fluid valid-block references with exact registry identities resolved through generator mappings, rock/hole/count ranges plus geometric feasibility (rockCount + holeCount must not exceed the five neighbor positions; rockCount zero is impossible when requiresBlockBelow is true), namespaced fluid references restricted to the workspace mod id with explicit minecraft:water/lava aliases, generation step, individual biome restrictions, canonical Feature Blockly XML, generated spring configured-feature output, exact count/in-square/very-biased-to-bottom-height-range/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla spring feature shape (holderset valid_blocks, count/in-square/biased-height placement chain matching vanilla overworld lava springs), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, handles codec default-value omission (`requires_block_below`/`rock_count`/`hole_count` omitted when default) and single-entry holderset bare-string serialization, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new spring feature element
- `fluid` (`string`, optional) — fluid placed by the spring: `WATER`, `LAVA`, `minecraft:water`/`minecraft:lava` aliases, or a custom fluid element reference (`CUSTOM:` key or `<workspace-modid>:<path>`); defaults to `LAVA`. Flowing variants and external namespaces are rejected
- `validBlocks` (`array[string]`, optional) — up to 32 concrete solid non-fluid blocks the spring can generate inside, using `Blocks.*` keys, vanilla `minecraft:` IDs, or custom block elements; defaults to the vanilla overworld spring set (stone variants, deepslate, tuff, calcite, dirt). Air, fluids, tags, items, and unknown/external references are rejected before mutation
- `requiresBlockBelow` (`boolean`, optional) — whether the spring requires solid valid block below the fluid, default true
- `rockCount` / `holeCount` (`integer`, optional) — exact valid-block/air neighbor counts 0-5, defaults 4/1 matching vanilla springs. Note vanilla placement always requires a valid block directly above the fluid regardless of these counts
- `count` (`integer`, optional) — placement count per chunk 1-256, default 20 matching vanilla springs
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `FLUID_SPRINGS`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `fluid`, `validBlockCount`, `requiresBlockBelow`, `rockCount`, `holeCount`, `count`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom springs with lava/water fluids, custom valid-block lists, biome-restricted variants, duplicate-name fixtures, stale-output collisions, and forced generation failures; inspect canonical XML, generated feature/placed-feature/biome-modifier JSON, and packaged JAR entries; submit invalid fluid references (items, flowing variants, unknown custom/external fluids), invalid valid-block references (items, tags, air, water fluids, unknown custom entries, oversized lists), invalid rock/hole/count ranges, generation steps, and biomes, plus unsupported generators — **Result:** 72/72 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy spring output while datapack/Bedrock rejected before mutation; RCON placed the visual feature in two three-position rounds (six successful placements) embedded in the controlled chamber walls and scanned/restored generated lava source blocks (lava 3/3); the strict-smoothness synchronized audio+video GPU proof is `/home/ubuntu/devin-evidence/spring-feature/spring_feature_visual_5min.mp4` (305.0s, SHA-256 `12b8f64a961ed5ed0ef6998f16b3cbe0f425887de8c15c1d1d5ee811d3f95e1e`) with exactly 18,300/18,300 frames at 60.0 fps, zero queue/drop/duplicate events, zero missed display frames, 0/61 low-motion windows, and synchronized AAC stereo 48kHz audio exactly matching the 305.0s video duration with non-silent lava ambience (max volume -8.1dB), visibly showing lava spring columns cascading out of the chamber walls and pooling on the floor (`/home/ubuntu/devin-evidence/spring-feature/spring-rcon-verification.json`).


### `mcpext_create_spruce_tree_feature`

Creates a validated canonical spruce tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), vanilla-codec-bounded foliage radius (0-16) and foliage trunk height (0-24) uniform ranges verified against decompiled `SpruceFoliagePlacer` sources, height ranges, force-dirt semantics, ignore-vines flag, optional beehive decorator probability, generation step, individual biome restrictions, canonical Feature Blockly XML, generated spruce tree output with straight trunk placer, spruce foliage placer and exact block identities, count/in-square/water-depth/heightmap/biome anchoring matching vanilla taiga tree placement, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom-block, force-dirt, fixed-radius, and biome-restricted spruce trees with optional beehive decorators, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid radius/foliage-height/height/chance/count/generation-step/biome values, and unsupported generators — **Result:** 94/94 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped spruce tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold trunk scan 97, redstone canopy scan 1352) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/spruce-tree-feature/spruce_tree_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/spruce-tree-feature/spruce-tree-rcon-verification.json`).

### `mcpext_create_pine_tree_feature`

Creates a validated canonical pine tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, pine/mega-pine variant selection, concrete soil/trunk/foliage block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), vanilla-codec-bounded foliage height (0-24) uniform range verified against decompiled `PineFoliagePlacer`/`MegaPineFoliagePlacer` sources, height ranges, force-dirt semantics, ignore-vines flag, optional beehive decorator probability, generation step, individual biome restrictions, canonical Feature Blockly XML, generated pine tree output with straight or giant trunk placer, pine or mega-pine foliage placer and exact block identities, count/in-square/water-depth/heightmap/biome anchoring matching vanilla taiga tree placement, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom-block, force-dirt, mega-pine variant, fixed-zero-foliage-height, and biome-restricted pine trees with optional beehive decorators, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid variant/foliage-height/height/chance/count/generation-step/biome values, and unsupported generators — **Result:** 90/90 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped pine tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold trunk scan 95, redstone canopy scan 154) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/pine-tree-feature/pine_tree_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/pine-tree-feature/pine-tree-rcon-verification.json`).

### `mcpext_create_underwater_magma_feature`

Creates a validated canonical underwater magma feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, radius/search-range/probability ranges, generation step, individual biome restrictions, canonical Feature Blockly XML, generated underwater_magma configured-feature output with exact radius/search-range/probability values, count/in-square/height-range(uniform above-bottom 0 to absolute 256)/surface-relative-threshold(OCEAN_FLOOR_WG, unbounded below, at most -2)/biome anchoring matching the vanilla underwater magma placement chain verified against 26.3 datapack data, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state. Magma blocks are hardcoded by the canonical feature type, matching vanilla behavior.

**Verification:** **Test:** create default, custom-probability custom-radius custom-search-range, zero-probability zero-radius, full-probability full-count, and biome-restricted underwater magma features plus marker-containing element names, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid probability/count bounds, invalid generation-step/biome values, and unsupported generators — **Result:** 85/85 core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped underwater magma output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (magma scan 1805) in the controlled underwater stone-basin scene; the GPU proof is `/home/ubuntu/devin-evidence/underwater-magma-feature/magma_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/underwater-magma-feature/underwater-magma-rcon-verification.json`).

### `mcpext_create_no_op_feature`

Create a canonical no-op worldgen feature — a placement-only anchor that places nothing, matching the vanilla `minecraft:no_op` feature type — with configurable count per chunk, generation step, and individual biome restrictions, exposed as a typed extension tool.

**Parameters:** `elementName` (required); `countPerChunk` (1-16, default 1); `generationStep` (default `VEGETAL_DECORATION`); `restrictionBiomes` (optional list).

**Behavior:** validates generator feature support, count bounds, generation step, and biome restrictions before mutation; writes canonical Feature Blockly XML plus generated no-op configured-feature output with an empty configuration, count/in-square/heightmap/biome placement chain, and biome attachment; rejects generators without feature generation (datapack/Bedrock) before mutation; rolls back the new element plus partial generated outputs atomically on failure. Supports modern flat output and legacy config-wrapped output.

**Verification:** create default, custom-count, full-count, and biome-restricted no-op features plus marker-name, duplicate/stale-output, forced-rollback, and invalid-input fixtures — **Result:** 66/66 core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped no-op output while datapack/Bedrock rejected before mutation (`/home/ubuntu/devin-evidence/no-op-feature/no-op-probes.json`, `/home/ubuntu/devin-evidence/no-op-feature/cross-generator-probes.json`).

### `mcpext_create_waterlogged_vegetation_patch_feature`

Creates a validated canonical waterlogged vegetation patch feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, floor-surface enforcement (ceiling rejected because water can never form there), concrete vegetation and ground block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), uniform radius (capped at 15 so the vanilla sampled extent always fits the worldgen write reach)/depth ranges, vertical range, chance ranges, replaceable target tag, generation step, individual biome restrictions, canonical Feature Blockly XML, generated waterlogged_vegetation_patch configured-feature output with exact block identities and an inline simple-block nested vegetation feature, count/in-square/height-range/environment-scan(down, air-tag search, solid target)/offset/biome anchoring matching the vanilla lush-caves clay-pool placement chain verified against 26.3 datapack data, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state. The waterlogged patch converts tagged ground, places water at non-exposed converted positions, and plants vegetation at the surface positions themselves (the vanilla behavior verified against decompiled `WaterloggedVegetationPatchFeature` sources), so lush-cave-style water pools form even without pre-existing water.

**Verification:** **Test:** create default, custom-block, maximum-radius, and biome-restricted vegetation patches with ceiling/radius-boundary rejection coverage, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid surface/radius/depth/range/chance/tag/count/generation-step/biome values, and unsupported generators — **Result:** 97/97 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped waterlogged-vegetation-patch output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold ground conversion 954, redstone vegetation 280, water pool blocks 287 scanned) in the controlled dirt-floor water-pool scene; the GPU proof is `/home/ubuntu/devin-evidence/waterlogged-vegetation-patch-feature/waterlogged_vegetation_patch_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/waterlogged-vegetation-patch-feature/waterlogged-vegetation-patch-rcon-verification.json`).

### `mcpext_create_block_pile_feature`

Creates a validated canonical block pile feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete pile block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), generation step, individual biome restrictions, canonical Feature Blockly XML, generated block_pile configured-feature output with the exact state-provider block, count/in-square/heightmap(MOTION_BLOCKING)/biome anchoring matching the canonical surface-scatter placement chain (vanilla piles are village-piece decorations whose placed features carry empty placement, so biome-attached generation follows the surface-scatter chain verified against 26.3 datapack data), biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom vanilla-block, custom block-element, full-count, and biome-restricted block pile features plus marker-containing element names, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid count/generation-step/biome values, and unsupported generators — **Result:** True/True core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped block pile output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold pile scan 101) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/block-pile-feature/block_pile_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/block-pile-feature/block-pile-rcon-verification.json`).

### `mcpext_create_seagrass_feature`

Creates a validated canonical seagrass feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, tall-seagrass probability range, generation step, individual biome restrictions, canonical Feature Blockly XML, generated weighted_random_selector configured-feature output with the exact tall/short seagrass weights and nested water-above predicate (legacy pre-26.x output emits the seagrass feature type with a plain probability), in-square/count/offset/heightmap(OCEAN_FLOOR)/water-predicate/biome anchoring matching the vanilla seagrass placement chain verified against 26.3 datapack data with the canonical uniform horizontal offset approximation, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state. Seagrass blocks are hardcoded by the canonical feature type, matching vanilla behavior.

**Verification:** **Test:** create default, custom-probability, zero-probability, decimal-rounding-boundary, full-probability full-count, and biome-restricted seagrass features plus marker-containing element names, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid probability/count bounds, invalid generation-step/biome values, and unsupported generators — **Result:** 84/84 core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy seagrass probability output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (seagrass scan 17) in the controlled underwater sand basin scene; the GPU proof is `/home/ubuntu/devin-evidence/seagrass-feature/seagrass_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/seagrass-feature/seagrass-rcon-verification.json`).

### `mcpext_create_forest_rock_feature`

Creates a validated canonical forest rock feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete rock block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), generation step, individual biome restrictions, canonical Feature Blockly XML, generated block_blob/forest_rock configured-feature output with the exact state block and the modern forest_rock_can_place_on tag where emitted, count/in-square/heightmap(MOTION_BLOCKING)/biome anchoring matching the vanilla forest rock placement chain verified against 26.3 datapack data, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom vanilla-block, custom block-element, full-count, and biome-restricted forest rock features plus marker-containing element names, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid count/generation-step/biome values, and unsupported generators — **Result:** True/True core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped forest rock output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold rock scan 147) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/forest-rock-feature/forest_rock_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/forest-rock-feature/forest-rock-rcon-verification.json`).

### `mcpext_create_bamboo_feature`

Creates a validated canonical bamboo feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, podzol conversion probability range (0.0-1.0, matching vanilla `bamboo_some_podzol` 0.2 and `bamboo_no_podzol` 0.0 semantics), generation step, individual biome restrictions, canonical Feature Blockly XML, generated bamboo configured-feature output with the exact probability, count/in-square/water-depth/heightmap/biome anchoring matching the vanilla bamboo vegetation placement chain verified against 26.3 datapack data, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state. Bamboo stalk and podzol blocks are hardcoded by the canonical bamboo feature type, matching vanilla behavior.

**Verification:** **Test:** create default, custom-probability, zero-probability, full-probability, and biome-restricted bamboo features, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid probability/count/generation-step/biome values and unsupported generators — **Result:** True/True core probes, 36/36 cross-generator probes, and 13/13 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped bamboo output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (bamboo scan 100, podzol scan 73) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/bamboo-feature/bamboo_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/bamboo-feature/bamboo-rcon-verification.json`).

### `mcpext_create_azalea_tree_feature`

Creates a validated canonical azalea tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), vanilla-codec-bounded foliage density (0-256 leaf placement attempts) and trunk bend-length (1-64 uniform range) verified against decompiled `RandomSpreadFoliagePlacer`/`BendingTrunkPlacer` sources, height ranges, minimum height for leaves, force-dirt semantics, ignore-vines flag, optional beehive decorator probability, generation step, individual biome restrictions, canonical Feature Blockly XML, generated azalea tree output with bending trunk placer, random-spread foliage placer and exact block identities, count/in-square/water-depth/heightmap/biome anchoring matching vanilla tree placement, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom-block, force-dirt, mega-azalea variant, fixed-zero-foliage-height, and biome-restricted azalea trees with optional beehive decorators, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid variant/foliage-height/height/chance/count/generation-step/biome values, and unsupported generators — **Result:** 94/94 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped azalea tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold trunk scan 116, redstone canopy scan 1844) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/azalea-tree-feature/azalea_tree_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/azalea-tree-feature/azalea-tree-rcon-verification.json`).

### `mcpext_create_mangrove_tree_feature`

Creates a validated canonical mangrove tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage/root/muddy-root/above-root/propagule block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), write-reach-bounded root width, trunk height/offset ranges, branch-per-log/skew/placement/decorator chance ranges, force-dirt semantics, ignore-vines flag, optional propagule/leave-vine/beehive decorators, generation step, individual biome restrictions, canonical Feature Blockly XML, generated mangrove tree output with upwards-branching trunk placer, random-spread foliage placer, mangrove root placer and exact block identities, count/in-square/water-depth/heightmap/biome anchoring matching vanilla mangrove placement, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom-block, tall-variant, force-dirt, decorator-disabled, and biome-restricted mangrove trees with propagule/leave-vine/beehive decorators, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid height/offset/root-size/chance/count/generation-step/biome values, and unsupported generators — **Result:** 118/118 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped mangrove tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold trunk scan 138, redstone canopy scan 2383, diamond root scan 191) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/mangrove-tree-feature/mangrove_tree_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/mangrove-tree-feature/mangrove-tree-rcon-verification.json`).

### `mcpext_create_cherry_tree_feature`

Creates a validated canonical cherry tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when identity cannot be resolved), vanilla-codec-bounded branch count (1-3) and horizontal length (2-12, codec minimum 2 capped at the worldgen write reach of 16 minus the fixed foliage radius 4) uniform ranges verified against decompiled `CherryTrunkPlacer` sources, height/chance ranges, force-dirt semantics, ignore-vines flag, optional beehive decorator probability, generation step, individual biome restrictions, canonical Feature Blockly XML, generated cherry tree output with cherry foliage/trunk placers and exact block identities, count/in-square/surface-water-depth/heightmap/biome anchoring matching vanilla cherry grove placement, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state.

**Verification:** **Test:** create default, custom-block, codec-boundary, force-dirt, and biome-restricted cherry trees with optional beehive decorators, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid height/branch/chance/count/generation-step/biome values, and unsupported generators — **Result:** 103/103 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped cherry tree output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold trunk scan 114, redstone canopy scan 2479) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/cherry-tree-feature/cherry_tree_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/cherry-tree-feature/cherry-tree-rcon-verification.json`).

### `mcpext_create_vegetation_patch_feature`

**Description:** Create a validated canonical vegetation-patch worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, floor/ceiling surface selection, concrete vegetation and ground block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when a block identity cannot be resolved, including block-variant suffixes such as `CUSTOM:DimensionName.portal`), uniform radius (capped at 15 so the vanilla sampled extent always fits the worldgen write reach)/depth ranges, vertical range, chance ranges, replaceable target tag, generation step, individual biome restrictions, canonical Feature Blockly XML, generated vegetation-patch configured-feature output with exact block registry identities and an inline simple-block nested vegetation feature, exact count/in-square/height-range/environment-scan/offset/biome anchoring matching vanilla lush-caves vegetation-patch placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla vegetation-patch shape (lush-cave moss-patch style surface conversion with vegetation scattered on converted ground and the vanilla lush-caves scan-anchored placement chain (height-range sampling plus an environment scan down through `#minecraft:air` onto solid ground, reaching enclosed caves and open surface alike)), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern flat output and legacy config-wrapped output, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new vegetation-patch feature element
- `surface` (`string`, optional) — patch surface: `floor` or `ceiling`; default `floor`
- `xzRadiusMin`/`xzRadiusMax` (`integer`, optional) — uniform horizontal patch radius range 1-64, defaults 2-4
- `verticalRange` (`integer`, optional) — vertical range scanned for replaceable blocks 1-256, default 5
- `vegetationChance` (`number`, optional) — chance 0.0-1.0 that a ground position grows vegetation, default 0.6
- `vegetationBlock` (`string`, optional) — vegetation block placed on converted ground using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; default `minecraft:short_grass`
- `groundBlock` (`string`, optional) — ground block replacing the target surface using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; default `minecraft:moss_block`
- `depthMin`/`depthMax` (`integer`, optional) — uniform conversion depth range 1-128, defaults 1-3
- `replaceableTag` (`string`, optional) — block tag the patch may replace, optional leading `#`, default `minecraft:lush_ground_replaceable`
- `extraBottomBlockChance` (`number`, optional) — chance 0.0-1.0 of an extra ground block below the conversion depth, default 0.0
- `extraEdgeColumnChance` (`number`, optional) — chance 0.0-1.0 of an extra ground column at patch edges, default 0.75
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `surface`, `xzRadiusMin`, `xzRadiusMax`, `verticalRange`, `vegetationChance`, `vegetationBlock`, `groundBlock`, `depthMin`, `depthMax`, `replaceableTag`, `extraBottomBlockChance`, `extraEdgeColumnChance`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, custom-block, ceiling, and biome-restricted vegetation patches, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid surface/radius/depth/range/chance/tag/count/generation-step/biome values, and unsupported generators — **Result:** 95/95 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped vegetation-patch output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold ground conversion 1051, redstone vegetation 700 scanned) in the controlled dirt-platform scene; the GPU proof is `/home/ubuntu/devin-evidence/vegetation-patch-feature/vegetation_patch_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/vegetation-patch-feature/vegetation-patch-rcon-verification.json`).

### `mcpext_create_block_column_feature`

**Description:** Create a validated canonical block-column worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, column growth direction, ordered base-to-tip layers with concrete block references resolved to exact registry identities through generator mappings and workspace element metadata (failing closed when a block identity cannot be resolved, including block-variant suffixes such as `CUSTOM:DimensionName.portal`), layer count and uniform height ranges capped by the vanilla codec, generation step, individual biome restrictions, canonical Feature Blockly XML, generated block-column configured-feature output with exact layer block registry identities, count/in-square/uniform-height/environment-scan/offset/biome placement matching vanilla column placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla block-column shape (cave-vine/pointed-dripstone style vertical columns with the `#minecraft:air`-tag allowed placement and scan search condition covering cave and void air exactly like vanilla, and the anchoring environment-scan placement chain scanning toward the surface opposite column growth — scan up plus offset down one for hanging columns, scan down plus offset up one for standing columns), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern flat output and legacy config-wrapped output including the legacy `random_offset`/`xz_spread`/`y_spread` placement spelling, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new block-column feature element
- `direction` (`string`, optional) — column growth direction: `up` for floor-standing columns or `down` for ceiling-hanging columns; default `down`
- `layers` (`array[string]`, optional) — ordered column layers from base to tip, each formatted `<block>` or `<block>,<minHeight>,<maxHeight>` with a uniform height provider (default heights 1-3); blocks use `Blocks.*` keys, vanilla `minecraft:` IDs, or supported custom block elements; at most 8 layers; omit for a single dripstone-block layer of heights 1-4
- `prioritizeTip` (`boolean`, optional) — whether the tip layer keeps its full height when space is limited, matching vanilla cave vines; default `true`
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `direction`, `prioritizeTip`, `layers` (each with `block`, `minHeight`, `maxHeight`), `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default, custom-layer, multi-layer up-direction, and biome-restricted block columns, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air layer block references, malformed/inverted/out-of-range layer heights, excessive layer counts, invalid direction/count/generation-step/biome values, and unsupported generators — **Result:** 86/86 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped block-column output while datapack/Bedrock rejected before mutation; RCON placed hanging and standing visual features across two rounds (gold column blocks 131, redstone hanging tips 20, diamond standing columns 73 scanned) in the controlled chamber scene; the GPU proof is `/home/ubuntu/devin-evidence/block-column-feature/block_column_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/block-column-feature/block-column-rcon-verification.json`).

### `mcpext_create_root_system_feature`

**Description:** Create a validated canonical root-system worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, tree shape selection, concrete trunk/foliage/root/hanging-root block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when a block identity cannot be resolved, including block-variant suffixes such as `CUSTOM:DimensionName.portal`), codec-capped radius/height/attempt/space ranges, generation step, individual biome restrictions, canonical Feature Blockly XML, generated root-system configured-feature output with an inline nested simple tree, exact count/in-square/uniform-height/environment-scan/offset/biome placement matching vanilla rooted azalea trees, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla root-system shape (azalea-style root formation with hanging roots below an inline simple tree, the azalea-root-replaceable target tag, and the count/square/uniform-height/environment-scan-up/offset placement chain matching vanilla lush-cave azalea placement), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern flat output and legacy config-wrapped output including the legacy `random_offset`/`xz_spread`/`y_spread` placement spelling, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new root-system feature element
- `treeType` (`string`, optional) — nested tree shape: `oak`, `acacia`, `dark oak`, `jungle bush`, `mega jungle`, or `fancy oak`; default `oak`
- `trunkBlock` (`string`, optional) — tree trunk block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to oak log
- `foliageBlock` (`string`, optional) — tree foliage block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to oak leaves
- `rootBlock` (`string`, optional) — root column block placed below ground using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to rooted dirt
- `hangingRootBlock` (`string`, optional) — hanging root block placed beneath the root formation using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to hanging roots
- `rootRadius` (`integer`, optional) — root formation radius 1-64, default 3
- `rootColumnMaxHeight` (`integer`, optional) — maximum root column height 1-4096, default 100
- `rootPlacementAttempts` (`integer`, optional) — root placement attempts 1-256, default 20
- `hangingRootRadius` (`integer`, optional) — hanging root radius 1-64, default 3
- `hangingRootsVerticalSpan` (`integer`, optional) — hanging roots vertical span 1-16, default 2
- `hangingRootPlacementAttempts` (`integer`, optional) — hanging root placement attempts 1-256, default 20
- `requiredVerticalSpaceForTree` (`integer`, optional) — required vertical space for the tree 1-64, default 3
- `allowedVerticalWaterForTree` (`integer`, optional) — allowed vertical water for the tree 1-64, default 2
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `treeType`, `trunkBlock`, `foliageBlock`, `rootBlock`, `hangingRootBlock`, `rootRadius`, `rootColumnMaxHeight`, `rootPlacementAttempts`, `hangingRootRadius`, `hangingRootsVerticalSpan`, `hangingRootPlacementAttempts`, `requiredVerticalSpaceForTree`, `allowedVerticalWaterForTree`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default oak, custom-block, hanging-root, and biome-restricted root systems, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing-custom/external/air block references, invalid tree-type/radius/attempt/count/generation-step/biome values, and unsupported generators — **Result:** 103/103 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy config-wrapped root-system output while datapack/Bedrock rejected before mutation; RCON placed the visual feature across two rounds (gold root columns 127, hanging redstone roots 21, diamond foliage 164 scanned) in the controlled cave-mound scene; the GPU proof is `/home/ubuntu/devin-evidence/root-system-feature/root_system_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/root-system-feature/root-system-rcon-verification.json`).

### `mcpext_create_replace_sphere_feature`

**Description:** Create a validated canonical replace-sphere (blob) worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete target/blob block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when a block identity cannot be resolved, including block-variant suffixes such as `CUSTOM:DimensionName.portal`), uniform vertical radius ranges capped by the vanilla codec, generation step, individual biome restrictions, canonical Feature Blockly XML, generated replace-blobs configured-feature output, exact count/in-square/full-height-range/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla blob shape (target/blob blockstates, uniform radius, and the count/square/uniform full-height placement chain matching vanilla nether blackstone/basalt blobs), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern flat output and legacy config-wrapped output, accepts vanilla's per-target blob feature-type registration, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new replace-sphere feature element
- `targetBlock` (`string`, optional) — terrain block the blob replaces, as a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to netherrack
- `blobBlock` (`string`, optional) — blob material block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to basalt
- `radiusMin` (`integer`, optional) — minimum vertical blob radius 0-12, default 3
- `radiusMax` (`integer`, optional) — maximum vertical blob radius 0-12, not smaller than radiusMin, default 7
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-64, default 8
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `UNDERGROUND_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `targetBlock`, `blobBlock`, `radiusMin`, `radiusMax`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default netherrack/basalt, custom-target, custom-blob, and biome-restricted spheres, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing/custom/external/air references, invalid radius/count/generation-step/biome values, and unsupported generators — **Result:** 82/82 core probes, 36/36 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy replace-blobs output while datapack/Bedrock rejected before mutation; RCON placed the visual feature in two rounds (6 successful placements) and scanned/restored generated blob blocks (gold_block 366); the GPU proof is `/home/ubuntu/devin-evidence/replace-sphere-feature/sphere_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/replace-sphere-feature/sphere-rcon-verification.json`).

### `mcpext_create_disk_feature`

**Description:** Create a validated canonical disk worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete disk/target/underside block references with exact registry identities resolved through generator mappings and workspace element metadata (failing closed when a block identity cannot be resolved, including block-variant suffixes such as `CUSTOM:DimensionName.portal`), uniform radius and half-height ranges capped by the vanilla codec, generation step, individual biome restrictions, canonical Feature Blockly XML, generated rule-based disk configured-feature output, exact count/in-square/top-solid-heightmap/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla disk shape (rule-based blockstate provider with fallback disk block, optional sandstone-style underside rule placing a different block where the position below is air, matching-blocks target predicate, uniform radius, and the count/square/top-solid OCEAN_FLOOR_WG heightmap placement chain), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern flat output and legacy config-wrapped/simple-state-provider output, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new disk feature element
- `diskBlock` (`string`, optional) — disk material block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to clay
- `targetBlocks` (`array[string]`, optional) — target blocks the disk replaces, as `Blocks.*` keys, vanilla `minecraft:` IDs, or supported custom block elements (at most 16, no duplicates); defaults to dirt
- `undersideBlock` (`string`, optional) — underside block used where the disk hangs over air below, matching the vanilla sand-disk sandstone underside rule; omit for a uniform disk
- `radiusMin` (`integer`, optional) — minimum disk radius 0-8, default 2
- `radiusMax` (`integer`, optional) — maximum disk radius 0-8, not smaller than radiusMin, default 3
- `halfHeight` (`integer`, optional) — disk half height 0-4 controlling vertical thickness, default 1
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `UNDERGROUND_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `diskBlock`, `targetBlocks`, `undersideBlock`, `radiusMin`, `radiusMax`, `halfHeight`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default clay, underside-rule, custom-block, and biome-restricted disks, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing/custom/external/air references, duplicate/oversized target lists, invalid radius/half-height/count/generation-step/biome values, and unsupported generators — **Result:** 91/91 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy disk output including the underside rule while datapack/Bedrock rejected before mutation; RCON placed the visual feature twice and scanned/restored generated disk blocks (gold_block 200, redstone_block 13 underside over the air pocket); the GPU proof is `/home/ubuntu/devin-evidence/disk-feature/disk_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/disk-feature/disk-rcon-verification.json`).

### `mcpext_create_huge_mushroom_feature`

**Description:** Create a validated canonical huge mushroom worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, RED/BROWN variant selection, concrete cap/stem block references with exact registry identities resolved through generator mappings (failing closed when a block identity cannot be resolved), foliage radius and placement count ranges, generation step, individual biome restrictions, canonical Feature Blockly XML, generated huge-mushroom configured-feature output, exact count/in-square/surface-heightmap/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical vanilla huge mushroom shape (cap/stem blockstate providers and the count/square/WORLD_SURFACE_WG heightmap placement chain matching vanilla mushroom-island vegetation), uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, handles codec `foliage_radius` default-value omission, validates mandatory `can_place_on` presence exactly where the modern flat codec requires it while accepting legacy config-wrapped codecs that predate the field, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new huge mushroom feature element
- `mushroomType` (`string`, optional) — `RED` or `BROWN`; controls the vanilla feature type and default cap block/radius, default `RED`
- `capBlock` (`string`, optional) — cap block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to the red or brown mushroom block matching the variant
- `stemBlock` (`string`, optional) — stem block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to mushroom stem
- `radius` (`integer`, optional) — cap foliage radius 0-8, default 2 for RED or 3 for BROWN
- `countPerChunk` (`integer`, optional) — placement count per chunk 1-16, default 1
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `VEGETAL_DECORATION`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `mushroomType`, `capBlock`, `stemBlock`, `radius`, `countPerChunk`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default RED, BROWN-variant, and custom cap/stem mushrooms, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid variant/item/tag/missing/custom/external/air references, invalid radius/count/generation-step/biome values, and unsupported generators — **Result:** 84/84 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy huge-mushroom output while datapack/Bedrock rejected before mutation; RCON placed the visual feature ten times and scanned/restored generated cap/stem blocks (diamond_block 225, redstone_block 24); the GPU proof is `/home/ubuntu/devin-evidence/huge-mushroom-feature/mushroom_feature_visual_5min.mp4` (`/home/ubuntu/devin-evidence/huge-mushroom-feature/mushroom-rcon-verification.json`).

### `mcpext_create_delta_feature`

**Description:** Create a validated canonical delta worldgen feature element through MCreator's schema-driven generated-JSON validation/generation pipeline. This is a typed worldgen feature helper, not a loose legacy duplicate registered into built-in MCP: it validates generator feature support, concrete contents/rim block references, size/rim-size ranges capped by the vanilla codec at 1-16, rarity, surface heightmap, generation step, individual biome restrictions, canonical Feature Blockly XML, generated delta configured-feature output, exact rarity/in-square/heightmap/downward-solid-scan/biome placement, biome attachment, and generated-output collisions before mutation. Creation serializes the canonical delta feature and placement chain, uses a canonical no-write generator preview and the shared generated-JSON validation/generation/history pipeline, supports modern primitive-string blockstate output and legacy direct-object/wrapped configured-feature output, rejects unsupported generators before mutation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new delta feature element
- `contentsBlock` (`string`, optional) — contents block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to lava
- `rimBlock` (`string`, optional) — rim block using a `Blocks.*` key, vanilla `minecraft:` ID, or supported custom block element; defaults to magma block
- `size` (`integer`, optional) — delta formation size 1-16, default 5
- `rimSize` (`integer`, optional) — delta rim size 1-16, default 1
- `rarity` (`integer`, optional) — one-in-N chunk rarity filter 1-1024, default 8
- `heightmap` (`string`, optional) — surface heightmap, default `WORLD_SURFACE_WG`
- `generationStep` (`string`, optional) — canonical generation-step key supported by the active generator, default `SURFACE_STRUCTURES`
- `restrictionBiomes` (`array[string]`, optional) — individual vanilla or custom biome references restricting generation; omit for generator-default biome coverage

**Result fields:** canonical creation fields plus `contentsBlock`, `rimBlock`, `size`, `rimSize`, `rarity`, `heightmap`, `generationStep`, `restrictionBiomeCount`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default/custom/restricted deltas, custom contents/rim variants, duplicate/stale-output fixtures, and forced generation failures; inspect canonical XML, generated configured/placed/biome-modifier JSON, and packaged JAR entries; submit invalid item/tag/missing/custom/external/air references, invalid size/rim-size/rarity/heightmap/generation-step/biome values, and unsupported generators — **Result:** 74/74 core probes, 33/33 cross-generator probes, and 14/14 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated valid legacy delta output while datapack/Bedrock rejected before mutation; RCON placed the visual feature twice and scanned/restored generated contents/rim blocks (gold_block 208/208, redstone_block 145/145); the GPU proof is `/home/ubuntu/devin-evidence/delta-feature/delta_feature_visual_5min.mp4` (304.967s, SHA-256 `f6eabb8f44a5c50bbfa9ef338d9b3e440b17aefb5f9dc7ff83f692d278f5d8d0`) (`/home/ubuntu/devin-evidence/delta-feature/video-validation.json`, `/home/ubuntu/devin-evidence/delta-feature/delta-rcon-verification.json`).

### `mcpext_create_mcfunction`

**Description:** Create a validated canonical MCreator Function element through the schema-driven generated-JSON validation/generation pipeline. This is the typed built-in replacement for loose `createMcfunction` direct-file automation rather than a duplicate of upstream primitives: it validates generator function-element coverage, a safe lowercase function resource path with optional `/` subfolders, single-line commands without leading `/` even after whitespace trimming, at least one executable non-comment command line, existing function resource locations, exact canonical `.mcfunction` output path/content, and stale generated-output collisions before mutation. Creation uses the shared canonical validation/generation/history pipeline, verifies the written `.mcfunction` exactly matches the canonical no-write generator preview, checkpoints successful creation, and rolls back the new element plus partial generated outputs if validation, generation, or output verification fails. Legacy datapack direct-file behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new function element
- `functionName` (`string`, optional) — lowercase function resource path without namespace or `.mcfunction`; may contain `/` subfolders, defaults to the snake_case element name. Uppercase input, extensions, empty/dot/dot-dot segments, path traversal, backslashes, colons, and unsafe paths are rejected
- `commands` (`array[string]`, required) — command lines without leading `/`; blank lines and comments are allowed, but at least one executable non-comment line is required. Embedded newlines, leading slashes including whitespace-indented slashes, null lines, and unsupported control characters are rejected

**Result fields:** canonical creation fields plus `functionName`, `resourceLocation`, `commandCount`, `generatedOutputs`, and `validationResults`. `resourceLocation` is the generator-correct callable function identifier: namespaced as `modid:path` on Java generators and namespace-free as `path` on Bedrock addons

**Verification:** **Test:** create default and nested-path functions, inspect canonical element JSON/generated `.mcfunction`/packaged JAR entries, execute a visible function through RCON in-game, and submit duplicate element/resource locations, empty or comment-only commands, leading-slash/embedded-newline/control-character lines, malformed resource paths, stale output collisions, and forced mutation-time write failures — **Result:** all 56 core probes and 57/57 cross-generator probes passed, invalid inputs left the workspace unchanged or rolled back completely, forced mutation failure removed element/generated outputs, NeoForge 1.21.1, modern/legacy Java datapacks, and Bedrock addons all generated canonical function output, direct workspace Gradle build passed, the function was packaged into the JAR, and real-GPU in-world capture showed the executed function building a visible glowstone/redstone/beacon showcase (`/home/ubuntu/devin-evidence/mcfunction/mcfunction-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/jar-inspection.txt`, `/home/ubuntu/devin-evidence/mcfunction/verify-inworld-visual.jsonlog`)

### `mcpext_create_animated_creature`

**Description:** Create a complete animated living creature through one typed canonical orchestration helper. The helper validates the creature, texture, model, animation input mode, animation resource/generated-output collisions, playback settings, and all living-entity AI/boss/combat inputs before mutation. It can bind an existing canonical animation, import a `.java` `AnimationDefinition` source, or generate a small deterministic `pulse` or `spin` animation preset. Generated presets use a model-appropriate body part by default for built-in models and support an explicit `animationTargetPart` so the baked animation can target a real custom model part rather than being silently dropped by renderer bake failures. The orchestrator then creates the living entity through the canonical AI-behavior pipeline, binds the selected subanimation through canonical generated-JSON validation/generation, verifies generated output, and atomically rolls back created elements plus imported/generated canonical animation resources and generated animation-source copies on failure.

**Parameters:**
- `creatureName` (`string`, required) — CamelCase living-entity element name
- `texture` (`string`, required) — imported workspace entity texture name, with or without `.png`
- `model` (`string`, optional) — built-in model such as `Biped` or `Spider`, an imported compatible Java model, or `Default` as an alias for `Biped`
- `animationName` (`string`, optional) — existing canonical animation class name; mutually exclusive with `animationSourcePath` and generated-preset inputs
- `animationSourcePath` (`string`, optional) — `.java` animation source to import canonically before binding; mutually exclusive with `animationName` and generated-preset inputs
- `animationPreset` (`string`, optional) — generated preset `pulse` or `spin`, default `pulse` when neither an existing animation nor source path is supplied
- `animationTargetPart` (`string`, optional) — target model part for generated presets; when omitted, a model-appropriate body part is used (`body0` for Spider, `cube` for Slime, `body_front` for Salmon, `segment2` for Silverfish, otherwise `body`). Letters, digits, and underscores up to 64 characters
- `subanimation` (`string`, optional) — animation field to bind; inferred only when the selected animation has exactly one subanimation
- `speed` (`number`, optional) — playback speed 0-100
- `walking` (`boolean`, optional) — whether playback is walk-controlled
- `amplitude` (`number`, optional) — walking amplitude 0-1000; valid only for walking bindings
- `conditionProcedure` (`string`, optional) — existing logic-returning procedure controlling playback
- `syncedDataCondition` (`string`, optional) — boolean entity-data property created on the new creature and used as the playback condition; mutually exclusive with `conditionProcedure`
- `syncedDataConditionInitialValue` (`boolean`, optional) — initial value for `syncedDataCondition`, default false; valid only when `syncedDataCondition` is provided
- AI/boss/combat inputs mirrored from `mcpext_create_ai_behavior`, including `aiBase`, `mobBehaviourType`, `mobCreatureType`, `hasAI`, combat/movement values, boss-bar settings, immunities, ranged settings, and `aiTasksXml`

**Result fields:** `created`, `atomicRollback`, creature element/registry/summon metadata, selected animation name/source/preset/target/subanimation, nested canonical creature creation result, animation import metadata when applicable, and nested animation-binding result

**Verification:** **Test:** create generated pulse/spin creatures with default/custom target parts, existing-animation, imported-source, static no-AI, procedure-conditioned, synced-data-conditioned, boss/AI, walking, and post-rollback retry creatures; inspect canonical living-entity JSON, canonical animation resources, generated animation copies/renderers, and packaged JAR outputs; submit duplicate elements, missing textures/animations/sources/procedures, malformed entity-data names and condition exclusivity, invalid animation input combinations, malformed generated target parts, unsupported presets, missing/invalid subanimations, invalid playback values, incompatible walking/amplitude input, invalid AI combinations, stale generated-output collisions, and forced rollback cases — **Result:** 49/49 core probes and 20/20 cross-generator probes passed, canonical/generated/JAR inspection passed 30/30 checks, invalid inputs failed before mutation or rolled back the creature and animation artifacts completely, unsupported datapack/addon generators rejected before mutation while NeoForge 1.21.1 generated valid output, direct workspace Gradle build passed, RCON entity assertions passed, and real-GPU in-world capture showed both generated pulse and spin creatures (`/home/ubuntu/devin-evidence/animated-creature/animated-creature-probes.json`, `/home/ubuntu/devin-evidence/animated-creature/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/animated-creature/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/animated-creature/verify-inworld-visual.jsonlog`)

### `mcpext_create_ai_behavior`

**Description:** Create a living entity preconfigured for AI behavior through MCreator's canonical schema-driven element pipeline. The helper validates living-entity/generator coverage, imported entity textures, built-in or imported Java models, editor-enforced AI combinations, limited AI base/behavior/creature values, numeric ranges, boss-bar presentation/combat resilience values, ranged projectile requirements, projectile-element references, entity-registry collisions, and Blockly AI task XML before storing, validating, generating, and checkpointing the element. Creation uses safe automation defaults with no natural spawning and no spawn egg unless later edited; AI itself is enabled by default.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new living entity element
- `texture` (`string`, required) — imported workspace entity texture name, with or without `.png`; the helper returns/stores the canonical `.png` file name
- `model` (`string`, optional) — built-in model such as `Biped` or `Spider`, an imported compatible Java model, or `Default` as an alias for `Biped`; selecting a built-in model applies the same hitbox width/height as MCreator's editor
- `aiBase` (`string`, optional) — canonical AI base such as `(none)` or `Zombie`; input is case-insensitive. Bases that the generator marks unmodifiable, currently including `Bat`, `MagmaCube`, and `Slime` in NeoForge 26.3, allow stock default AI tasks but are rejected when semantically custom AI XML is present instead of silently discarding it
- `mobBehaviourType` (`string`, optional) — `Mob`, `Creature`, or `Raider`; raiders require `aiBase` `(none)` because MCreator's editor does not support custom AI bases for raiders
- `mobCreatureType` (`string`, optional) — `UNDEFINED`, `UNDEAD`, `ARTHROPOD`, `ILLAGER`, or `WATER`
- `hasAI` (`boolean`, optional) — explicitly enable/disable AI; `false` cannot be combined with AI base, AI XML, or ranged settings. Existing breedable entities must keep AI enabled
- `health`, `attackStrength`, `attackKnockback`, `movementSpeed`, `followRange` (optional) — combat/movement values validated against MCreator's canonical numeric annotations
- `isBoss` (`boolean`, optional) — enable/disable the boss bar; supplying boss-bar settings without `isBoss` infers boss behavior, while `isBoss=false` cannot be combined with those settings. Boss bars require AI enabled because generated boss-bar progress updates run during AI server steps
- `bossBarColor` (`string`, optional) — `PINK`, `BLUE`, `RED`, `GREEN`, `YELLOW`, `PURPLE`, or `WHITE`; input is case-insensitive
- `bossBarType` (`string`, optional) — `PROGRESS`, `NOTCHED_6`, `NOTCHED_10`, `NOTCHED_12`, or `NOTCHED_20`; input is case-insensitive
- `knockbackResistance`, `armorBaseValue`, `trackingRange`, `xpAmount` (optional) — boss/combat resilience, tracking, and reward values validated against MCreator's canonical numeric annotations
- `immuneToFire`, `immuneToArrows`, `immuneToFallDamage`, `immuneToCactus`, `immuneToDrowning`, `immuneToLightning`, `immuneToPotions`, `immuneToPlayer`, `immuneToExplosion`, `immuneToTrident`, `immuneToAnvil`, `immuneToWither`, `immuneToDragonBreath` (`boolean`, optional) — canonical damage-type immunities for boss/custom combat entities
- `ranged` (`boolean`, optional) — enable/disable ranged attacks; supplying ranged settings without `ranged` infers ranged behavior, while `ranged=false` cannot be combined with those settings
- `rangedAttackItem` (`string`, optional) — concrete projectile item as a datalist key, vanilla `minecraft:` ID, custom item/block-provider reference, or existing canonical key; required when `rangedItemType` is `Default item`, ignored for custom projectile elements, and tags/unknown/external IDs are rejected; generated default projectile entity IDs are preflighted against elements that provide the active generator's `entity` base type, so non-entity boat types in older generators do not cause false collisions
- `rangedItemType` (`string`, optional) — `Default item` or an existing projectile element name; a custom projectile element does not require `rangedAttackItem`
- `rangedAttackInterval` / `rangedAttackRadius` (optional) — ranged attack timing and distance within canonical numeric ranges
- `aiTasksXml` (`string`, optional) — well-formed Blockly XML with exactly one top-level `aitasks_container`; every nested block type must be supported by the active generator so unsupported tasks are rejected instead of silently omitted. If omitted, MCreator's canonical default AI task XML is used

**Result fields:** `created`, `elementName`, `elementType`, `mobModelName`, `mobModelTexture`, `modelWidth`, `modelHeight`, `hasAI`, `aiBase`, `mobBehaviourType`, `mobCreatureType`, combat/boss/ranged values, `validationResults`

**Verification:** **Test:** create `BridgeAiMob` with texture/model aliases, `Zombie` AI base, custom AI XML, undead creature type, combat stats, and `minecraft:arrow` ranged behavior; submit duplicate/missing-texture/unknown-model/malformed-XML/unmodifiable-base/missing-or-invalid-projectile inputs; probe projectile-registry collisions including generator-dependent boat/entity base types, default AI tasks on fixed bases, editor-overridden AI combinations, and built-in model hitboxes — **Result:** creation succeeded with canonical `Items.ARROW` normalization and persisted generated JSON; invalid inputs failed before mutation; Spider persisted 1.4x0.9 dimensions; regeneration and direct workspace Gradle builds passed; NeoForge 1.21.1 non-entity boats did not falsely collide while 26.3 entity-registering boats still did (`/tmp/pr42-runtime-final.log`, `/tmp/pr42-reviewfix-probes.log`, `/tmp/pr42-finalreview-probes.log`, `/tmp/pr42-boat-collision-probe.log`, `/tmp/pr42-special-collision-probe.log`, `/tmp/pr42-boatfix-workspace-build.log`)

### `mcpext_create_raid_invasion`

**Description:** Create a raid/wave invasion event as canonical mcfunction elements through the schema-driven function pipeline: a start function that initializes the wave scoreboard and spawns the first wave in a ring around the executor, a self-rescheduling check function (every five seconds through `/schedule`) that detects wave clears — no tagged wave mobs remaining — and a spawn function the check schedules one tick ahead, which increments the wave score, announces the wave through tellraw, and spawns the larger wave. Victory is declared after the final wave clears. The three-function split is load-bearing: detection and action cannot share a condition within one tick, because summon lines would invalidate the mob-absence condition for later lines and any score mutation would invalidate the wave match. Wave size grows by `scalePerWave` each wave; multiple mob entries cycle within each wave. Vanilla mob ids serialize namespaced and custom mobs resolve through the living-entity element's actual registry name. The mechanic is pure datapack mcfunction logic with no Java code; creation is all-or-nothing with automatic rollback across both elements, and addon generators are rejected because Bedrock has no `/schedule` command.

**Parameters:**
- `name` (`string`, required) — name for the invasion, normalized to snake_case function/element names
- `mobs` (`array`, required) — wave mob entity references: vanilla ids or `CUSTOM:<living entity element name>`; multiple entries cycle within each wave
- `waves` (`integer`, optional) — number of waves, 1-8. Default 3
- `baseCount` (`integer`, optional) — mobs in the first wave, 1-16. Default 2
- `scalePerWave` (`integer`, optional) — additional mobs per wave after the first, 0-8. Default 1

**Result fields:** `created`, `atomicRollback`, `name`, `waves`, `baseCount`, `scalePerWave`, `mobs`, `totalFinalWaveMobs`, `startCommand`, `startFunctionElement`, `checkFunctionElement`, `spawnFunctionElement` (`spawnFunctionElement` is omitted for single-wave raids, which need no escalation)

**In-world behavior:** later waves spawn in a ring around the tagged invasion starter (`@a[tag=<name>_mob_starter,limit=1]`) rather than whichever player is nearest the server origin, and victory untags starters. Wave increments are gated on a tagged starter being online, so the invasion pauses rather than skipping unspawned waves when the starter disconnects, and resumes when they return. Wave-clear detection is entity-select based, so it shares the universal datapack limitation that mobs in unloaded chunks are invisible to `@e`: if every player leaves and the wave mobs unload, the invasion can end early. Keeping players engaged — the natural state of a wave defense — keeps the chunks ticking.

**Verification:** **Test:** created vanilla-mob and custom-mob invasions, inspected generated start/check function content (scoreboard init, tagged ring summons, escalation/victory logic, reschedule guard), verified mob cycling and registry-name resolution, and submitted missing/non-entity custom mobs, empty mob lists, out-of-range waves, and element collisions — **Result:** 11/11 core probes passed with invalid inputs failing before mutation and collisions rejected, cross-generator probing verified positive creation on all three Java generators while addon rejected before mutation, in-world verification proved the escalation loop with wave-clear oracle probes, and exact legacy matrix parity held (`/home/ubuntu/devin-evidence/raid/raid-probes.json`, `/home/ubuntu/devin-evidence/raid/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/raid/raid-rcon-verification.json`)

### `mcpext_create_carver`

**Description:** Inject a canonical carver — cave tunnels/rooms or surface-visible canyons/ravines — into biomes through a mod-namespace configured carver plus a NeoForge `add_carvers` biome modifier attachment in the air carving step. The configuration follows the exact vanilla codec shape verified against extracted 26.3 server datapack data: caves use the very-biased-to-bottom count, trapezoid thickness, and weird-thickness bias of vanilla `cave.json`; canyons use the width-smoothness-3, y-scale-3 ravine shape of vanilla `canyon.json`. Probability defaults to the vanilla per-type value (cave 0.15, canyon 0.01) and height bounds default to the vanilla ranges (cave above-bottom 8 to absolute 180, canyon absolute 10 to 67). On legacy NeoForge 1.21.1 the config-wrapped shape is emitted instead — with the `lava_level`, `replaceable`, and `yScale` fields the older codec requires — under `worldgen/configured_carver`. Vanilla biome entries serialize namespaceless and custom biomes resolve through the biome element's actual registry name. Written outputs are verified semantically after writing; creation is all-or-nothing with automatic rollback and rejected before mutation on non-NeoForge generators whose biome modifiers would be inert.

**Parameters:**
- `name` (`string`, required) — name for the injected carver, normalized to snake_case file names
- `carverType` (`string`, required) — `cave` (tunnels and rooms underground) or `canyon` (surface-visible ravines)
- `probability` (`number`, optional) — carving probability per chunk in (0, 1]; vanilla defaults cave 0.15, canyon 0.01
- `minY` / `maxY` (`integer`, optional) — carving height bounds; vanilla defaults per type
- `biomes` (`array`, optional) — biome restrictions as vanilla ids or `CUSTOM:<biome element name>`; omit for any biome

**Result fields:** `created`, `atomicRollback`, `name`, `carverType`, `carverId`, `probability`, `biomeRestriction`, `carverPath`, `biomeModifierPath`, `outputsVerified`

**Verification:** **Test:** created cave/canyon fixtures with vanilla defaults, probability and height overrides, biome-restricted arrays; submitted invalid types, out-of-range probabilities, inverted heights, and output collisions — **Result:** 10/10 core probes passed, cross-generator probing verified legacy NeoForge 1.21.1 config-wrapped output while datapack and addon generators rejected before mutation, in-world verification proved natural carving of fresh chunks, and exact legacy matrix parity held (`/home/ubuntu/devin-evidence/carver/carver-probes.json`, `/home/ubuntu/devin-evidence/carver/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/carver/carver-rcon-verification.json`)

### `mcpext_create_raw_worldgen_feature`

**Description:** Inject a canonical vanilla worldgen feature the generator does not template — monster room dungeons, coal/diamond fossils, or ice spikes — into biomes through raw canonical datapack JSON: a mod-namespace placed feature referencing the vanilla configured feature directly (exactly as vanilla placed features reference configured features across files) plus a NeoForge `add_features` biome modifier attachment. Placement defaults match the vanilla chains verified against extracted 26.3 server datapack data: monster_room count 10 uniform height 0 to below-top 0 in the underground-structures step, fossils rarity 64, ice spikes count 3 on the motion-blocking heightmap in the surface-structures step. Explicit height inputs force height-range placement; count and rarity are mutually exclusive. Vanilla biome entries serialize namespaceless and custom biomes resolve through the biome element's actual registry name. Written outputs are verified semantically after writing; creation is all-or-nothing with automatic rollback and rejected before mutation on non-NeoForge generators (datapack, bedrock/addon): feature element coverage alone is not sufficient because the biome attachment mechanism is a NeoForge biome modifier that would be inert on datapack generators.

**Parameters:**
- `name` (`string`, required) — name for the injected placement, normalized to snake_case file names
- `featureType` (`string`, required) — `monster_room` (dungeon with spawner and loot chests), `fossil_coal`, `fossil_diamonds`, or `ice_spike`
- `count` (`integer`, optional) — placement count per chunk, 1-256, mutually exclusive with rarity. Vanilla defaults: monster_room 10, ice_spike 3
- `rarity` (`integer`, optional) — rarity filter chance (1 in N chunks), mutually exclusive with count. Vanilla fossil default 64
- `minHeight` / `maxHeight` (`integer`, optional) — absolute placement heights; force height-range placement and concentrate attempts underground for much higher effective density than the vanilla below-top distribution
- `biomes` (`array`, optional) — biome restrictions as vanilla ids or `CUSTOM:<biome element name>`; omit for any biome

**Result fields:** `created`, `atomicRollback`, `name`, `featureType`, `vanillaFeature`, `placedFeatureId`, `generationStep`, `count`, `rarity`, `biomeRestriction`, `placedFeaturePath`, `biomeModifierPath`, `outputsVerified`

**Verification:** **Test:** created dungeon/fossil/ice-spike fixtures with vanilla-default and overridden count/rarity/height placement, biome-restricted arrays, and inspected written placed-feature and biome-modifier JSON; submitted count+rarity conflicts, invalid feature types, out-of-range counts, inverted heights, and output collisions — **Result:** 11/11 core probes passed, cross-generator probing verified datapack and addon generators reject before mutation while NeoForge 1.21.1 writes canonical output, invalid inputs failed before mutation with zero workspace mutation, and in-world verification proved natural generation: offline region-file inspection of freshly generated chunks found monster-room mossy cobblestone and spawners in the Nether, where vanilla never generates them, plus packed-ice spike generation in ice-spikes biome chunks (`/home/ubuntu/devin-evidence/raw-worldgen/raw-worldgen-probes.json`, `/home/ubuntu/devin-evidence/raw-worldgen/raw-worldgen-rcon-verification.json`)

### `mcpext_create_natural_spawn`

**Description:** Atomically create a living entity preconfigured for natural world spawning through MCreator's canonical schema-driven element pipeline. The helper forces `spawnThisMob=true` and validates spawn weight (1-1000, MCreator's canonical spinner bounds), group size bounds (1-128, min<=max), spawn category (`monster`, `creature`, `ambient`, `axolotls`, `undergroundWaterCreature`, `waterCreature`, or `waterAmbient`; `misc` is rejected because Minecraft excludes that category from the natural spawn cycle, so the mob would never spawn), optional biome restrictions through canonical biome reference validation, idle despawn behavior, and monster room (dungeon) spawner inclusion before storing, validating, generating, and checkpointing the element. After generation the helper semantically verifies the emitted biome modifier output — `neoforge:add_spawns` type, entity type reference, exact weight, canonical group count, and every restricted biome — plus the global monster room data map when dungeon spawning is enabled. Vanilla biome entries serialize namespaceless (`"plains"`, valid resource-location syntax defaulting to minecraft) and custom biomes as `<modid>:<snake_case_registry_name>`; modern generators emit scalar/uniform count providers while legacy NeoForge 1.21.1 emits `minCount`/`maxCount` fields, and both canonical forms are verified. Creation is all-or-nothing with automatic rollback on any failure and is rejected before mutation on generators without living entity support (datapack, bedrock/addon).

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new living entity element
- `texture` (`string`, required) — imported workspace entity texture name, with or without `.png`
- `model` (`string`, optional) — built-in model such as `Biped` or `Spider`, or an imported compatible Java model; `Default` is accepted as `Biped`
- `aiBase` (`string`, optional) — canonical AI base such as `(none)` or `Zombie`; providing one enables AI
- `health` (`integer`, optional) — canonical max health value
- `weight` (`integer`, optional) — natural spawn weight 1-1000; higher means more frequent. Vanilla zombies use 95-100, rare mobs 1-10. Default 20
- `minGroupSize` / `maxGroupSize` (`integer`, optional) — group size per spawn attempt, 1-128, min<=max. Default 4
- `spawnType` (`string`, optional) — spawn category. Default `monster`
- `biomes` (`array`, optional) — biome restrictions as vanilla ids (`minecraft:plains` or `plains`) or `CUSTOM:<biome element name>`; omit for spawning in any biome (`neoforge:any` wildcard)
- `despawnWhenIdle` (`boolean`, optional) — despawn when idle far from players, like vanilla monsters. When omitted, defaults to true for the `monster` category and false for other categories, following vanilla spawn ecology: persistent mobs are excluded from the spawn cap, so a persistent monster default would break the spawn cycle through unbounded accumulation
- `spawnInDungeons` (`boolean`, optional) — appear in monster room (dungeon) spawners with weight 100. Default false

**Result fields:** `created`, `atomicRollback`, `elementName`, `elementType`, `entityRegistryName`, `entityType`, `summonCommand`, `spawnType`, `weight`, `minGroupSize`, `maxGroupSize`, `biomeRestriction`, `despawnWhenIdle`, `despawnWhenIdleDefaulted`, `spawnInDungeons`, `spawnBiomeModifierPath`, `spawnBiomeModifierVerified`, `dungeonSpawnVerified`, `creature` (nested creation result)

**Verification:** **Test:** created biome-restricted (plains, weight 80, group 2-4, despawn), biome-unrestricted (`neoforge:any` wildcard, scalar count), dungeon-inclusive (monster room data map weight 100), and scalar/uniform-count fixtures; submitted weight/group/category/texture/biome/duplicate invalid inputs — **Result:** creation succeeded with exact canonical biome modifier output verified semantically after generation; invalid inputs failed before mutation with zero workspace mutation; cross-generator probing verified legacy NeoForge 1.21.1 `minCount`/`maxCount` output while datapack and Bedrock addon generators rejected before mutation; in-world verification proved natural spawning with non-vacuous `execute if entity` oracle probes climbing from count 4 to 202 over five minutes with no summon of the fixture type anywhere in the harness. 19/19 core probes, 34/34 cross-generator probes, 10/10 canonical/generated/JAR checks, exact 184/184 legacy matrix parity (`/home/ubuntu/devin-evidence/natural-spawn/natural-spawn-probes.json`, `/home/ubuntu/devin-evidence/natural-spawn/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/natural-spawn/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/natural-spawn/natural-spawn-rcon-verification.json`)

### `mcpext_update_ai_behavior`

**Description:** Update AI, combat, boss presentation, texture/model, and ranged settings on an existing living entity through MCreator's canonical validation/generation pipeline. The update first round-trips the existing generated JSON, applies typed mutations, validates the final state, and stores/generates through the same canonical path as creation. Inputs that MCreator's editor would forcibly rewrite, such as custom AI bases on raiders or disabled AI on breedable mobs, are rejected before mutation. Locked-code elements are rejected because generated JSON cannot represent manual code edits; validation or generation failures restore the original definition and generated files.

**Parameters:** `elementName` (`string`, required) plus the optional fields documented for `mcpext_create_ai_behavior`. Omitted fields keep their current values.

**Result fields:** `updated`, `elementName`, `elementType`, canonical behavior values, `validationResults`, and optional `jsonValidationNotes`

**Verification:** **Test:** update `BridgeAiMob` combat values, switch AI base to `(none)`, disable then re-enable ranged behavior through ranged settings, submit wrong-type/contradictory/out-of-range/malformed-XML inputs, try an unsupported AI block type, and lock/unlock the element around a locked-update attempt — **Result:** valid updates persisted canonically, ranged settings inferred `ranged=true`, unsupported/incorrect inputs left the definition unchanged, and locked-code updates were rejected without mutation (`/tmp/pr42-runtime-final.log`, `/tmp/pr42-edge-final.log`)


Boss-combat verification: final probes created `ProbeBoss` with a purple notched boss bar, combat stats, tracking/XP values, and fire/arrow/fall/lightning/explosion immunities; updated it to a red progress boss bar with potion/wither immunities; toggled boss behavior off/on on `ImplicitBoss`; verified a no-AI non-boss control entity generated `setNoAi(true)` without boss-bar code; and submitted invalid colors/types/ranges, conflicting `isBoss=false` boss-bar input, and no-AI boss-bar combinations. All 26/26 core probes passed, invalid create/update inputs left canonical JSON unchanged, NeoForge 26.3 generated `ServerBossEvent` boss-bar code and combat attributes, direct workspace compilation passed, the mod JAR packaged the boss entity/renderer/texture outputs, and real-GPU in-world capture showed the purple boss entity with a red `Probe Boss` boss bar (`/home/ubuntu/devin-evidence/boss-attributes/boss-probes.json`, `/home/ubuntu/devin-evidence/boss-attributes/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/boss-attributes/verify-inworld-visual.jsonlog`).

### `mcpext_get_event_procedures`

**Description:** Inspect the direct procedure-reference fields on one mod element without mutating the workspace. Results distinguish plain procedures from logic/number/string/string-list retval fields, report fixed fallback values, resolve whether referenced procedure elements exist, and include canonical procedure return type, dependencies, and Blockly XML when available.

**Parameters:** `elementName` (`string`, required) — exact mod element name

**Result fields:** `elementName`, `elementType`, `eventCount`, and `events[]` entries containing `eventType`, `fieldType`, `declaringClass`, optional `procedureName`, optional retval `fixedValue`, `procedureExists`, and existing-procedure metadata

**Verification:** **Test:** inspect `CompatStone` before and after attaching plain and number-returning procedures — **Result:** all 28 direct block procedure fields were listed, canonical procedure references/XML/dependencies were reported, and clearing `luminance` preserved fixed fallback `7.0` (`/tmp/pr43-edge-final.log`, `/tmp/pr43-event-inspection-final.txt`)

### `mcpext_update_event_procedure`

**Description:** Attach an existing procedure, create and attach a missing procedure when `createIfMissing=true`, replace procedure Blockly XML, or clear a direct event reference through MCreator's canonical generated-JSON validation/generation pipeline. Procedure XML must contain exactly one top-level `event_trigger`, use only Blockly procedure blocks supported by the active generator, and compile without Blockly errors before mutation. The helper also validates retval compatibility and the event dependency context using MCreator's editor metadata, so entity/position/world-dependent procedures cannot be attached to events that do not provide those dependencies. Retval fixed fallback values are preserved when replacing or clearing references. When a shared procedure dependency signature changes, callers are regenerated recursively while their customized localization labels are preserved. Locked-code elements are rejected, and procedure edits are rolled back if attachment validation or generation fails.

**Parameters:**
- `elementName` (`string`, required) — exact mod element name
- `eventType` (`string`, required) — direct procedure-reference field name such as `onRightClicked` or `luminance`
- `procedureName` (`string`, conditionally required) — existing procedure element or the new procedure to create; omit only when `clear=true`
- `xml` (`string`, optional) — replacement procedure Blockly XML; required structure/block support/compile validity is checked before mutation
- `createIfMissing` (`boolean`, optional) — create the named procedure when absent; empty event-trigger XML is used when `xml` is omitted
- `clear` (`boolean`, optional) — remove only the event reference while preserving the procedure element and retval fixed fallback value

**Result fields:** `updated`, `elementName`, `elementType`, `eventType`, `fieldType`, `procedureName`, `procedureCreated`, `procedureXmlUpdated`, `validationResults`, `cleared`, `procedureExistedBefore`, `procedureReturnType`, `procedureDependencies`

**Verification:** **Test:** create/attach a number-returning procedure to `luminance`, clear it, replace XML on an existing procedure, submit wrong-return/dependency-mismatch/unknown-event/unsupported-block/compile-error inputs, and inspect canonical `.mod.json` files — **Result:** valid updates generated canonical code, fixed fallback `7.0` survived clearing, invalid operations failed before mutation, and both newly created procedures and existing procedure XML were rolled back correctly (`/tmp/pr43-edge-final.log`)

### `mcpext_create_procedure_and_attach`

**Description:** Create one new canonical procedure element and attach it to a direct event field in one orchestrated operation. This is the typed built-in replacement for the legacy loose helper: it uses canonical procedure-name validation, Blockly compile validation, generator-supported block validation, return/dependency compatibility checks, generated-JSON UI validation, code regeneration, history checkpoints, and removal rollback when attachment fails.

**Parameters:** `procedureName`, `elementName`, `eventType` (`string`, required); optional `xml` (`string`) as documented for `mcpext_update_event_procedure`

**Result fields:** same as `mcpext_update_event_procedure`

**Verification:** **Test:** create `PR43DirectXml` from positional command XML and attach it to `CompatStone.onHitByProjectile` — **Result:** canonical procedure JSON and generated Java were produced, dependencies were `x/y/z/world`, and the workspace compiled (`/tmp/pr43-edge-final.log`, `/tmp/pr43-workspace-build-final.log`)

### `mcpext_list_procedure_templates`

**Description:** List curated high-level procedure templates with parameter names, defaults, approximate dependency requirements, required Blockly block types, and whether those blocks are supported by the active generator. Support detection follows MCreator's own union of generator statistics, internal Blockly blocks, and dynamic blocks.

**Parameters:** none

**Result fields:** `templates[]` entries containing `templateName`, `description`, `parameters`, `defaults`, `requiredBlocks`, `approximateDependencies`, and `supportedByGenerator`

**Verification:** **Test:** list templates in NeoForge 26.3 — **Result:** control-flow templates (`if_then`, `if_else`, `repeat`) and the empty template reported `supportedByGenerator=true` after internal/dynamic block support was included (`/tmp/pr43-template-list-final.txt`)

### `mcpext_apply_procedure_template`

**Description:** Render a curated procedure template, create or update the target procedure, and attach it canonically. Templates normalize beginner-friendly vanilla IDs such as `minecraft:stone`, `minecraft:cow`, `minecraft:regeneration`, and `minecraft:entity.creeper.primed` into MCreator/generator datalist keys, reject item/block/entity/effect/sound references that do not exist or have the wrong kind, validate numeric/boolean/enum parameters strictly, XML-escape user text, compile the rendered Blockly XML, and enforce event dependency and retval compatibility. Existing procedures are protected unless `overwriteExisting=true`; failed attachment restores existing XML or removes newly created procedures.

**Parameters:**
- `elementName`, `eventType`, `templateName` (`string`, required)
- `procedureName` (`string`, optional) — omitted values use a deterministic CamelCase `<Element><Event>Procedure` name
- `values` (`object`, optional) — template parameters such as `item`, `amount`, `message`, `actbar`, `command`, `block`, `entity`, `potion`, `level`, `duration`, `power`, `mode`, `sound`, `volume`, `pitch`, `category`, `condition`, `actionCommand`, `thenCommand`, `elseCommand`, `times`
- `overwriteExisting` (`boolean`, optional) — allow replacement of an existing procedure's Blockly XML

**Templates:** `empty`, `give_item`, `send_message`/`message`, `execute_command`, `entity_execute_command`, `kill_entity`, `set_block`, `spawn_entity`, `apply_potion`, `explode`, `play_sound`, `if_then`, `if_else`, and `repeat`

**Result fields:** same as `mcpext_update_event_procedure`

**Verification:** **Test:** apply all batch concrete/control templates across compatible `CompatStone` events, overwrite an existing procedure with permission, verify overwrite protection, use a custom block reference, and build the workspace directly — **Result:** all batch template applications passed, `CUSTOM:CompatStone` normalized into a valid custom block reference, invalid overwrite/dependency/retval cases failed safely, generated Java used correct vanilla/custom mappings, and direct workspace Gradle builds passed for block and item events (`/tmp/pr43-template-probe1.log`, `/tmp/pr43-edge-final.log`, `/tmp/pr43-item-probe-final.log`, `/tmp/pr43-workspace-build-final.log`, `/tmp/pr43-item-workspace-build.log`)

### `mcpext_create_recipe_chain`

**Description:** Create an ordered chain of linked recipe elements through MCreator's canonical generated-JSON validation/generation pipeline. This is the typed built-in replacement for high-level recipe-chain automation rather than a duplicate of upstream single-element primitives: every step is prevalidated before mutation, every step after the first must consume the immediately preceding step output in at least one input slot, and creation is atomic. If canonical validation or generation fails for any later step, previously created chain recipe elements and generated recipe/advancement outputs are removed.

**Parameters:**
- `recipeName` (`string`, required) — CamelCase prefix used for generated `<prefix>Step<N>` element names unless a step supplies `elementName`
- `recipes` (`array[object]`, required, maximum 64) — ordered recipe steps. Each step requires `recipeType` and `output`; optional typed fields include `elementName`, `inputs`, `craftingGrid`, `outputCount`, `shapeless`, `smithingTemplate`, `group`, `craftingBookCategory`, `cookingBookCategory`, `xpReward`, `cookingTime`, `unlockingItems`, `namespace`, and `registryName`

**Step rules:** canonical recipe types are `Crafting`, `Smelting`, `Blasting`, `Smoking`, `Stone cutting`, `Campfire cooking`, `Smithing`, and `Brewing`, with beginner-friendly aliases normalized. Shapeless crafting uses 1–9 `inputs`; shaped crafting requires exactly nine row-major `craftingGrid` slots. Cooking and stone cutting use one input; smithing uses `[base, addition]` plus optional `smithingTemplate`; brewing uses `[input, reagent]`. References may be MCreator datalist keys, vanilla `minecraft:` IDs, exact `CUSTOM:` item/block references, or `TAG:namespace:path` where ingredients accept tags. Brewing input/output also accept valid `POTION:` references. Outputs must be concrete items/item-form blocks or brewing potions, never tags. Vanilla item/block references must be supported by the active generator rather than merely present in the global datalist. Output counts are 1–99 only for crafting/stone cutting; cooking categories are `MISC`/`FOOD`/`BLOCKS`; crafting categories are `MISC`/`BUILDING`/`REDSTONE`/`EQUIPMENT`; XP is 0–256; cooking time is 0–1000000 ticks. Type-inapplicable fields are rejected rather than silently ignored. Canonical no-write generation preflight also rejects recipe types the active generator does not emit, generated-output path collisions, and explicitly requested XP/cooking-time/recipe-book-category values that the active generator would ignore.

**Result fields:** `created`, `createdCount`, `chainLinked`, `atomicRollback`, and `createdRecipes[]` with `elementName`, `recipeType`, `resourceLocation`, normalized `inputs`/`output`, `outputCount`, and canonical `validationResults`

**Verification:** **Test:** create an eight-step chain covering all recipe types including a vanilla tag input and brewing potion output, plus a shaped/custom `CompatStone` chain, then inspect canonical `.mod.json`, generated recipe/advancement JSON, and build the workspace — **Result:** all chains were generated with correct shaped/shapeless/cooking/stonecutting/smithing/brewing JSON and `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` passed. Thirty-one final-build negative probes rejected invalid recipe types, missing/external references, malformed or missing tags, tag outputs, invalid potions, bad counts/categories/numeric ranges, unlinked chains, type-inapplicable fields, malformed resource names, batch/internal collisions, empty references, and oversized chains without mutation. Generated-output collision probes rejected both an existing brewing-file overwrite and the same slash-path collision inside one batch. A concurrent element-name race failed step 6, rolled back five earlier recipes, and preserved the intervening element. Cross-generator probes rejected datapack brewing/unsupported copper torches and Bedrock smithing plus explicitly ignored XP/time/category fields without mutation. In-world RCON unlocked all nine non-brewing generated recipes for `Dev`; the brewing step is not recipe-book unlockable in this runtime, but its generated brewing JSON was packaged and the test report had `recipeParseErrors=0`. The 1920x1080/60 fps GPU video ran 308.567 seconds and showed the client joined in-world with `CompatStone` (`/tmp/pr44-final-positive-calls.json`, `/tmp/pr44-final-negative-probes.json`, `/tmp/pr44-final-collision-probes.json`, `/tmp/pr44-final-element-name-race-probe.json`, `/tmp/pr44-final-datapack-generator-probes.json`, `/tmp/pr44-final-addon-generator-probes.json`, `/tmp/pr44-final-workspace-build.log`, `/tmp/pr44-verify-inworld2.json`, `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat/run/logs/evidence/pr44_recipe_chain_final2_5min.mp4`)

### `mcpext_add_gradle_dependency`

**Description:** Add or update a Maven dependency line in the workspace `build.gradle` using validated Gradle configuration names and Maven coordinates. Existing dependencies with the same group/artifact in the same configuration are updated in place; exact repeats are idempotent. Commented-out dependencies and braces inside strings/comments are not treated as real dependency declarations, and `buildscript` dependencies blocks are not confused with project dependencies blocks. Project dependencies blocks are searched for an existing coordinate; same-line space and parenthesized single/double-quoted notation can be updated, inline blocks remain syntactically separated during insertion, and complex unsupported notation for the same configuration fails closed instead of creating a duplicate. The same Maven artifact may still be declared independently in different Gradle configurations.

**Parameters:**
- `configuration` (`string`, required) — Gradle configuration such as `implementation`, `compileOnly`, `runtimeOnly`, or `testImplementation`
- `dependency` (`string`, required) — Maven coordinates in `group:artifact:version` form, optionally with classifier/extension parts; quotes, backslashes, whitespace, control characters, and interpolation characters are rejected so generated single-quoted Groovy lines cannot escape the string
- `mcreatorDependency` (`boolean`, optional) — legacy compatibility flag; `true` is rejected intentionally. Enable real MCreator mod APIs with `mcpext_enable_mod_api` first, then add any separate Maven dependency explicitly

**Result fields:** `action` (`inserted`, `updated`, or `already-present`), `configuration`, `dependency`, `dependencyLine`, `changed`, `path`

**Verification:** **Test:** insert, repeat, update version, use buildscript/commented-out/inline-block/comment-prefix/dependency-constraint fixtures, reject single-line and multiline dependency configuration closures without duplication, update parenthesized and CRLF notation, update across multiple dependencies blocks, allow the same artifact in another configuration, reject quote injection/non-identifier configurations and `mcreatorDependency=true` — **Result:** all positive and negative Gradle probes passed (`/tmp/pr38-reviewfix-probe.log`)

### `mcpext_edit_access_transformer`

**Description:** Edit `src/main/resources/META-INF/accesstransformer.cfg` inside MCreator's regeneration-safe `custom ATs` user code block. Generated access transformers outside the block are preserved. Appending skips duplicate non-comment entries; replacement replaces only the custom user block rather than the whole generated file.

**Parameters:**
- `entries` (`array[string]`, required) — access transformer lines or comments. Class-only entries, field entries, method/constructor entries, dot owners, slash owners, and upstream `-f` modifier forms are validated; malformed owners and user-block marker injection are rejected
- `replace` (`boolean`, optional) — replace only the contents of the custom ATs user code block; defaults to append/merge

**Result fields:** `changed`, `replace`, `replaceScope`, `addedEntries`, `duplicateEntriesSkipped`, `entryCount`, `regenerationSafe`, `path`

**Verification:** **Test:** append comment/member/class-only entries, repeat duplicate, reject malformed entries/extra non-comment tokens and marker injection, then replace the custom block around a generated entry with overlapping entries — **Result:** entries stayed inside the user block, duplicates were skipped, invalid input did not mutate the file, overlapping replacement entries were retained, and generated entries outside the block survived replacement (`/tmp/pr38-reviewfix-probe.log`)

### `mcpext_edit_server_properties`

**Description:** Merge or replace `run/server.properties` with key/value validation, comment preservation, duplicate-key cleanup, leading-whitespace key handling, Java-properties escaping, atomic writes, and secret-safe result metadata.

**Parameters:**
- `properties` (`object`, required unless `replace=true`) — map of server property keys to string values; keys must use letters/numbers/dots/underscores/dashes and values cannot contain line breaks or NUL
- `replace` (`boolean`, optional) — replace the whole file instead of merging; defaults to false

**Result fields:** `changed`, `replace`, `updatedKeys`, `addedKeys`, `removedDuplicateLines`, `removedContinuationLines`, `path`. Property values are intentionally not echoed. Backslash-continued Java-properties lines are treated as one logical property during merge/removal.

**Verification:** **Test:** merge `motd`/`max-players`, update a key written with leading whitespace, remove stale continuation lines for a continued value, remove a duplicate hidden after a backslash-terminated comment, replace the file, and reject an invalid key — **Result:** merge/replace/validation passed and result metadata did not echo property values (`/tmp/pr38-reviewfix-probe.log`)

### `mcpext_add_mixin_stub`

**Description:** Create a validated Mixin class stub, register it in a generator-independent `<modid>.mcpext.mixins.json` config, and declare that config inside the `neoforge.mods.toml` custom mixins user code block. Existing stubs are protected unless `overwrite=true`; incomplete preexisting mixin configs receive required defaults copied from the active generator mixin template where available, while malformed configs fail before file mutation.

**Parameters:**
- `className` (`string`, required) — Java class name for the mixin stub, without package or `.java` suffix
- `targetClass` (`string`, required) — fully qualified Java target class used in `@Mixin`; nested classes must use canonical dot names rather than binary `$` names
- `code` (`string`, optional) — Java members/injection methods inside the generated class body
- `overwrite` (`boolean`, optional) — replace an existing same-name stub; defaults to false

**Result fields:** `className`, `targetClass`, `overwritten`, `mixinConfigPath`, `mixinConfigRegistered`, `modsTomlChanged`, `customCodeIncluded`, `path`

**Verification:** **Test:** create/register a stub, reject duplicate overwrite/invalid names/binary nested targets/malformed package/client/mixin config entries, then run a clean no-build-cache workspace Gradle `build` before cleanup — **Result:** file/config/TOML registration succeeded, generator-template defaults were applied, overwrite protection worked, all negative probes failed before mutation, and `compileJava` plus `BUILD SUCCESSFUL` genuinely executed with the registered mixin (`/tmp/pr38-reviewfix-probe.log`, `/tmp/pr38-mixin-build.log`)

### `mcpext_list_installed_plugins`

**Description:** List installed MCreator plugins and metadata without requiring a selected workspace

**Parameters:** none

**Verification:** **Test:** query application metadata — **Result:** returned eight plugins including MCreatorMCP and MCreator Link metadata. Marked read-only.

### `mcpext_list_recent_workspaces`

**Description:** List recently opened MCreator workspaces without requiring a selected workspace

**Parameters:** none

**Verification:** **Test:** query application metadata — **Result:** returned a nonzero structured workspace list containing the compatibility workspace path. Marked read-only.

### `mcpext_list_generators`

**Description:** List generator configurations installed in the MCreator application without requiring a selected workspace

**Parameters:** none

**Result fields:** `generatorCount` and `generators` entries with `id`, display `name`, `minecraftVersion`, `buildFileVersion`, `flavor`, `baseLanguage`, and `status`

**Verification:** **Test:** invoke through `http://localhost:3025/mcp` — **Result:** returned seven generators including `neoforge-26.3`; marked read-only

### `mcpext_switch_generator`

**Description:** Switch the selected workspace to another installed generator using MCreator's canonical cleanup, generator switch, workspace-generator hook, workspace-base setup, Gradle synchronization, cache reload, base generation, setup completion, full code regeneration, and broken-reference scan. The tool preflights target-generator API/mod-element/variable compatibility and generated Java sound-registration-name collisions before destructive cleanup; the sound check applies only when the target generator actually emits sound Java registration names and is marked destructive. Long-running Gradle/setup work continues on a background finalizer so the built-in MCP executor is not blocked indefinitely.

**Parameters:**
- `generatorName` (`string`, required) — target generator ID from `mcpext_list_generators`, such as `neoforge-26.3` or `datapack-26.3.x`
- `waitForCompletion` (`boolean`, optional) — wait up to 45 seconds for completion; default true. If false or the timeout is reached, poll `mcpext_generator_switch_status`

**Result fields:** final responses include `success`, `finished`, `switched`, `alreadyInPlace`, `previousGenerator`, `generator`, `setupCompleted`, `initialBaseGenerationError`, `preservedAccessTransformerLines`, `removedJavaModels`, `brokenReferenceCount`, `brokenReferenceElements`, `regeneration`, and `historyCheckpoint`; pending responses include `finished=false`, `running=true`, and polling guidance. Failure responses include `failedStage`, `error`, and recovery guidance.

**Verification:** **Test:** empty sacrificial NeoForge workspace switched to `datapack-26.3.x` and back to `neoforge-26.3` — **Result:** both directions completed successfully with `setupCompleted=true`, zero broken references, successful regeneration, correct `.mcreator` generator updates, valid setup markers, and a direct workspace Gradle build; async start returned in 0.29 seconds with accurate polling guidance, custom access-transformer user entries survived Java-generator switches, graceful workspace close requests were blocked while setup ran, a block element caused datapack switching to fail before cleanup with the original generator and element intact, and a Bedrock workspace containing both `ambient.door` and `ambient_door` was rejected before cleanup when switching to NeoForge because both generated `AMBIENT_DOOR` while the original generator and both sounds remained intact (`/tmp/pr40-final-probe.log`, `/tmp/pr40-final2-runtime.log`, `/tmp/pr40-final2-workspace-build.log`, `/tmp/pr40-reviewfix-closeprobe.log`, `/tmp/pr40-reviewfix-workspace-build.log`, `/tmp/pr41-switch-collision-final.log`)

### `mcpext_generator_switch_status`

**Description:** Read the current or most recent generator-switch operation status. This application-level read-only tool remains callable while generator setup is running, unlike workspace mutation tools that are intentionally blocked by MCreator's Gradle-setup guard.

**Parameters:** none

**Result fields:** `running`, `finished`, `workspaceFolder`, `previousGenerator`, `generator`, `stage`, nested final `result`, and `error` when present

**Verification:** **Test:** start `mcpext_switch_generator` with `waitForCompletion=false` and poll immediately — **Result:** status remained callable during Gradle synchronization, exposed `running=true` plus the active stage, then transitioned to `finished=true`, `stage=completed`, and the nested successful regeneration result (`/tmp/pr40-final-probe.log`, `/tmp/pr40-final2-runtime.log`)

### `mcpext_create_workspace`

**Description:** Create a new empty MCreator workspace on disk using typed validation and MCreator's canonical workspace model. This application-level tool does not require a selected workspace. Opening the new workspace does not override the user's explicit built-in MCP workspace selection.

**Parameters:**
- `workspaceFolder` (`string`, required) — empty or new folder where the workspace should be created
- `modid` (`string`, required) — 2–32 characters, starts with a letter, lowercase letters/numbers/underscores only
- `modName` (`string`, optional) — display name; default `modid`
- `generator` (`string`, optional) — generator ID from `mcpext_list_generators`; default recommended NeoForge generator
- `packageName` (`string`, optional) — Java package; default `net.mcreator.<modid>`
- `version` (`string`, optional) — Java module version; default `1.0.0`
- `author` / `description` (`string`, optional)
- `openWorkspace` (`boolean`, optional) — open after creation; default true

**Result fields:** `created`, `workspaceFile`, `workspaceFolder`, `modid`, `generator`, `modName`, `modElementsPackage`, `opened`, and when opened `alreadyOpen`/`workspaceSelectedForMcp`

**Verification:** **Test:** create explicit-generator and default-generator probe workspaces with `openWorkspace=false` — **Result:** both selected `neoforge-26.3`, wrote the expected `.mcreator` files, rejected one-character/uppercase mod IDs, and rejected reuse of a non-empty folder

### `mcpext_open_workspace`

**Description:** Open and focus a workspace window using MCreator's application-level workspace opener. It reports whether that workspace is the one explicitly selected for built-in MCP use; it does not override the user's MCP workspace selection.

**Parameters:**
- `workspacePath` (`string`, required) — workspace folder or `.mcreator` file

**Result fields:** `opened`, `alreadyOpen`, `workspaceFile`, `workspaceFolder`, `workspaceSelectedForMcp`

**Verification:** **Test:** open the already-open compatibility workspace by folder where folder/file names differ — **Result:** returned `opened=true`, `alreadyOpen=true`, and `workspaceSelectedForMcp=true` while ignoring the hidden `.mcreator` metadata directory

### `mcpext_export_workspace`

**Description:** Export the workspace selected for built-in MCP use as a shareable ZIP using MCreator's canonical archive exclusions.

**Parameters:**
- `outputPath` (`string`, required) — output `.zip` path outside the workspace folder
- `includeRunDir` (`boolean`, optional) — include `run`/`runs` directories; default false
- `overwrite` (`boolean`, optional) — replace an existing output ZIP; default false

**Result fields:** `exported`, `outputPath`, `sizeBytes`, `includeRunDir`, `workspaceFolder`

**Verification:** **Test:** export compatibility workspace with run files excluded and included — **Result:** exported non-empty ZIPs; the default archive contained `compat20263.mcreator` but no `.mcreator/`, `build/`, `run/`, or `runs/` entries, while `includeRunDir=true` included run files and still excluded metadata

### `mcpext_import_workspace`

**Description:** Import a workspace ZIP into a new or empty folder using MCreator's safe ZIP extraction. It requires exactly one `.mcreator` file, invalidates generator setup artifacts, and can optionally open the imported workspace without overriding MCP workspace selection.

**Parameters:**
- `zipPath` (`string`, required) — workspace ZIP path
- `targetFolder` (`string`, required) — new or empty extraction folder
- `openWorkspace` (`boolean`, optional) — open and focus after extraction; default false

**Result fields:** `imported`, `workspaceFile`, `workspaceFolder`, `targetFolder`, `opened`, and when opened `alreadyOpen`/`workspaceSelectedForMcp`

**Verification:** **Test:** import the exported compatibility archive and negative fixtures — **Result:** normal import recreated the workspace file/content; `openWorkspace=true` opened the imported copy in a separate window without changing the MCP-selected compatibility workspace; nonempty targets and multi-workspace ZIPs were rejected before extraction; a zip-slip entry was skipped and did not write outside the target

### `mcpext_export_resource_pack`

**Description:** Export the selected workspace's generated resource-pack content as a validated ZIP. Java mod workspaces render compatible resource-pack `pack.mcmeta` metadata and include only that metadata, optional `pack.png`, and `assets/`; wildcard generator-family fallbacks must also match the workspace's data-pack format range through the sibling data-pack generator, otherwise export fails closed. Pure resource-pack generators and Bedrock addon resource roots export their canonical pack roots.

**Parameters:**
- `outputPath` (`string`, required) — output `.zip` path outside the workspace folder
- `overwrite` (`boolean`, optional) — replace existing output; default false

**Result fields:** `exported`, `format`, `outputPath`, `sizeBytes`, `sha256`, `entryCount`, `sourceRoot`

**Verification:** **Test:** export the compatibility workspace to `/tmp/pr39-export-probe/resource.zip` — **Result:** the ZIP contained resource-pack-correct `pack.mcmeta` metadata (`min_format`/`max_format` 97.1 for the NeoForge 26.3 compatibility workspace) and `assets/` entries, excluded `data/` and `META-INF/`, matched the returned SHA-256, refused overwrite without `overwrite=true`, and then overwrote successfully when requested (`/tmp/pr39-reviewfix7-probe.log`)

### `mcpext_export_behavior_pack`

**Description:** Export generated behavior/data content as a validated ZIP. Bedrock addon workspaces export the canonical behavior-pack root; Java workspaces export a data-pack ZIP containing `pack.mcmeta` and `data/` resources.

**Parameters:**
- `outputPath` (`string`, required) — output `.zip` path outside the workspace folder
- `overwrite` (`boolean`, optional) — replace existing output; default false

**Result fields:** `exported`, `format`, `outputPath`, `sizeBytes`, `sha256`, `entryCount`, `sourceRoot`

**Verification:** **Test:** export the NeoForge compatibility workspace to `/tmp/pr39-export-probe/nested/behavior.zip` — **Result:** the ZIP used `java-data-pack` format, preserved data-pack metadata (`min_format`/`max_format` 121.0), contained `pack.mcmeta` and `data/` entries, excluded `assets/` and `META-INF/`, created missing output parent directories, and matched the returned SHA-256 (`/tmp/pr39-reviewfix7-probe.log`)

### `mcpext_export_bedrock_addon`

**Description:** Export a Bedrock addon workspace as a validated `.mcaddon` containing nested canonical resource-pack and behavior-pack `.mcpack` archives. The tool requires the active Bedrock addon generator, distinct canonical pack roots, strict single-document format-2 manifests, non-empty pack names, distinct UUIDs across each header/modules, required version/module metadata, script-module shape when present, and a behavior-pack dependency matching the canonical resource-pack UUID/version before writing. It writes nested packs through staging files and replaces the output atomically, cleaning temporary staging data on failure.

**Parameters:**
- `outputPath` (`string`, required) — output `.mcaddon` path outside the workspace folder
- `overwrite` (`boolean`, optional) — replace existing output; default false

**Result fields:** `exported`, `format`, `outputPath`, `sizeBytes`, `sha256`, `entryCount`, `packCount`, `sourceFileCount`, `resourcePackName`, `behaviorPackName`, `resourcePackEntry`, `behaviorPackEntry`, `resourcePackEntryCount`, `behaviorPackEntryCount`, `resourcePackUuid`, `behaviorPackUuid`

**Verification:** **Test:** export a canonical Bedrock addon workspace containing a generated function, inspect both nested archives and manifests, exercise overwrite behavior plus malformed/trailing-content/missing/unlinked/nameless/duplicate-UUID manifest negatives, and probe non-addon generators — **Result:** 26/26 core probes and 12/12 cross-generator probes passed; the `.mcaddon` contained exactly two `.mcpack` entries with root-level manifests, the behavior archive contained `functions/bedrock_addon_probe.mcfunction`, resource linkage matched UUID/version, a temporary script module/dependency probe exported `scripts/bedrock_addon_probe.js`, all invalid outputs including symbolic-link pack sources failed before writing, source files remained byte-identical, staging was cleaned, and NeoForge/datapack generators were rejected before creating output parents (`/home/ubuntu/devin-evidence/bedrock-addon-export/bedrock-addon-probes.json`, `/home/ubuntu/devin-evidence/bedrock-addon-export/cross-generator-probes.json`)


### `mcpext_create_bedrock_behavior_json`

**Description:** Create or replace a validated custom Bedrock item, block, or entity behavior JSON file in the canonical addon behavior-pack source. The tool requires the active Bedrock addon generator and canonical pack root/manifest, normalizes bare names into the workspace modid, rejects foreign namespaces/nested or unsafe identifiers, validates strict single-object components JSON with duplicate-key, namespaced-key, null-value, size, and nesting-depth checks, applies type-specific menu-category/entity-spawn rules, reads the canonical generator template `format_version`, and rejects identifiers owned by canonical Bedrock item/block/entity elements even when overwrite is requested. Existing custom files require `overwrite=true`; writes use temporary-file replacement plus byte verification and roll back created/replaced output on failure.

**Parameters:**
- `elementType` (`string`, required) — `item`, `block`, or `entity`
- `identifier` (`string`, required) — Bedrock `namespace:name`; bare lowercase names are prefixed with the workspace modid
- `componentsJson` (`string`, optional) — JSON object text containing namespaced Bedrock component definitions
- `menuCategory` (`string`, optional) — item/block creative category: `construction`, `equipment`, `items`, `nature`, or `none`. Items default to the `items` category when omitted: Bedrock Dedicated Server 1.26 empirically never registers an item whose description lacks `menu_category` — the JSON loads schema-clean yet the identifier is a syntax error in every command context (blocks and entities register fine without one)
- `spawnable` (`boolean`, optional) — entity spawn-egg flag; default true
- `summonable` (`boolean`, optional) — entity summon flag; default true
- `overwrite` (`boolean`, optional) — replace an existing custom behavior JSON file; default false

**Result fields:** `elementType`, `identifier`, `created`, `overwritten`, `path`, `workspaceRelativePath`, `sizeBytes`, `sha256`, `componentCount`, `formatVersion`, `behaviorPackRoot`

**Verification:** **Test:** create item/block/entity behavior JSON in a canonical addon workspace, overwrite the item, exercise collision/canonical-element/manifest/directory/symlink and strict-input negatives, export the workspace as `.mcaddon`, and probe non-addon generators — **Result:** 38/38 core probes and 12/12 cross-generator probes passed; generated files used canonical `items/`, `blocks/`, and `entities/` paths with generator-template format versions, custom script-hook keys were preserved, canonical-element overwrite was rejected, all invalid inputs failed before mutation, canonical regeneration preserved the custom files byte-identically, no loose `bedrock/` or temporary artifacts remained, and the exported behavior `.mcpack` contained all four custom definitions (`/home/ubuntu/devin-evidence/bedrock-behavior-json/bedrock-behavior-probes.json`, `/home/ubuntu/devin-evidence/bedrock-behavior-json/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/bedrock-behavior-json/addon-archive-inspection.json`)

### `mcpext_create_custom_fishing_mechanic`

**Description:** Create or update a high-level NeoForge 26.3 custom fishing mechanic without manually authoring Java. The tool validates the mechanic/rod/display names, target fluid or `#namespace:path` fluid tag, catch items or an existing loot table, bobber wait/approach/bite timing ranges, reel pull strength, durability, enchantability/initial enchantments, rarity, creative tab, sounds, particles, optional item textures, generator support, and output collisions before mutation. It generates managed workspace runtime Java for a custom rod and vanilla `FishingHook` behavior attachment, registers one shared mixin through `neoforge.mods.toml`, writes item definitions/models and optional catch loot, protects unmanaged Java and resources not confirmed as owned by the same mechanic, rejects rod registry collisions (including conservative same-named custom Java element conflicts) and rod renames that would orphan existing worlds, supports multiple mechanics through the shared runtime, and rolls back all writes if any mutation fails. Generated catch item entities are protected while being retrieved so lava catches can reach the player instead of burning in the fluid.

**Parameters:**
- `mechanicName` (`string`, required) — CamelCase Java-safe mechanic prefix
- `rodName` (`string`, optional) — lowercase registry name; defaults to `mechanicName` in snake_case
- `displayName` (`string`, optional) — item display name shown in inventory/creative tabs; defaults to `mechanicName` split into words
- `targetFluid` (`string`, optional) — vanilla/custom fluid reference or `#namespace:path` fluid tag; defaults to `#minecraft:lava`
- `catches` (`array`, optional) — concrete item catch entries with `item`, optional `weight` 1-1000, and optional `count` 1-99; mutually exclusive with `lootTable`
- `lootTable` (`string`, optional) — existing loot-table identifier; bare paths use the workspace modid, otherwise defaults to vanilla fishing loot
- `waitTimeMin`/`waitTimeMax` (`integer`, optional) — pre-approach tick range 1-20000; defaults 100/600
- `fishApproachMin`/`fishApproachMax` (`integer`, optional) — approach tick range 1-2000; defaults 20/80
- `biteWindowMin`/`biteWindowMax` (`integer`, optional) — bite tick range 1-2000; defaults 20/40
- `reelPullMultiplier` (`number`, optional) — hooked-entity pull multiplier 0.05-5; default 1
- `durability` (`integer`, optional) — rod durability 1-100000; default 64
- `enchantability` (`integer`, optional) — rod enchantability 0-100; vanilla fishing enchantments still affect timing/luck
- `enchantments` (`array`, optional) — initial enchantment entries with `enchantment` and optional `level` 1-255; applied once each new rod reaches a server inventory and then respected by vanilla lure/luck logic
- `fireResistant` (`boolean`, optional) — fire-resistant rod item; defaults true for lava targets. Caught item entities are permanently invulnerable when the target fluid is `minecraft:lava` or when `fireResistant` is true (the explicit opt-in covers custom lava-containing fluid tags), so hazardous-fluid catches survive the fluid they are pulled from while non-hazardous-fluid mechanics produce normal vanilla catch items
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`
- `creativeTab` (`string`, optional) — `TOOLS`, `COMBAT`, `FOOD`, `INGREDIENTS`, or `NONE`
- `castSound`, `retrieveSound`, `biteSound` (`string`, optional) — vanilla/custom sound references
- `trackingParticle`, `bubbleParticle`, `splashParticle` (`string`, optional) — vanilla/custom particle references
- `texture`, `castTexture` (`string`, optional) — existing workspace item textures; omit both to use the vanilla fishing-rod models
- `overwrite` (`boolean`, optional) — update existing generated mechanic outputs; default false

**Result fields:** `success`, `mechanicName`, `rodItem`, `displayName`, `targetFluid`, `lootTable`, `generatedCatchLootTable`, `catchCount`, `durability`, `enchantability`, `enchantmentCount`, `enchantments`, `fireResistant`, `creativeTab`, `waitTimeTicks`, `fishApproachTicks`, `biteWindowTicks`, `reelPullMultiplier`, `mixinConfig`, `writtenFiles`, `warning`

**Verification:** **Test:** generate lava and water/tag mechanics, inspect managed runtime/mixin/item/loot/JAR outputs, exercise collisions/negative validation/rollback/cross-generator rejection, build the workspace, and fish in lava in-game — **Result:** 40/40 core probes, 14/14 review-edge probes, and 15/15 cross-generator probes passed; the generated workspace built successfully; a 321.8-second 1920x1080/60 fps real-GPU recording showed the enchanted rod fishing in lava; RCON inventory evidence confirmed Lure III/Luck of the Sea II/Unbreaking II, and automated reels caught magma cream and cooked cod (`/home/ubuntu/devin-evidence/fishing-mechanic/fishing-probes-final.log`, `/home/ubuntu/devin-evidence/fishing-mechanic/fishing-review-edge-probes.log`, `/home/ubuntu/devin-evidence/fishing-mechanic/fishing-final-clicker.log`)

### `mcpext_create_boss_encounter`

**Description:** Create an atomic high-level boss encounter by orchestrating the canonical projectile, living-entity AI/boss-combat, and procedure-template pipelines. The helper validates generator projectile/living-entity/procedure support, distinct collision-free element names, entity texture/model references, projectile item references, boss/projectile numeric ranges, limited AI/boss-bar values, non-targeting Bat AI bases, existing generated projectile/living-entity/procedure outputs, and single-line command inputs before mutation. It creates a custom projectile, a ranged boss living entity using that projectile with boss bar/combat defaults, and optional projectile-hit, initial-arrival, and per-tick aura command procedures. If any step fails after mutation begins, only the exact element instances created by that orchestration call are removed, generator-owned localization keys are restored before base generation without overwriting unrelated concurrent writes, and canonical base generation is restored.

**Parameters:**
- `encounterName` (`string`, required) — CamelCase boss/encounter element name; derived projectile and procedure names use this prefix
- `texture` (`string`, required) — imported workspace entity texture, with or without `.png`
- `model` (`string`, optional) — built-in entity model or imported compatible Java model; default `Biped`
- `projectileName` (`string`, optional) — custom projectile element name; default `<encounterName>Bolt`
- `projectileItem` (`string`, optional) — concrete projectile item or item-form block reference; default `minecraft:fire_charge`
- `projectileShowParticles`, `projectileIgniteFire`, `projectileDisableGravity` (`boolean`, optional) — projectile behavior flags; particles default true, others false
- `projectilePower`, `projectileDamage` (`number`, optional) — projectile editor-range values; defaults 1 and 5
- `projectileKnockback` (`integer`, optional) — projectile editor-range value; default 1
- `aiBase` (`string`, optional) — living-entity AI base; default `Zombie`; `Bat` is rejected because bats cannot acquire attack targets
- `mobCreatureType` (`string`, optional) — `UNDEAD` default; canonical limited values are validated
- `health`, `attackStrength`, `followRange`, `trackingRange`, `xpAmount` (`integer`, optional) — boss combat values; defaults 120, 6, 32, 64, and 20
- `attackKnockback`, `movementSpeed`, `knockbackResistance`, `armorBaseValue` (`number`, optional) — boss combat values; knockback resistance and armor default 0.5 and 4
- `bossBarColor` (`string`, optional) — default `PURPLE`; canonical colors are validated
- `bossBarType` (`string`, optional) — default `NOTCHED_10`; canonical segmentation values are validated
- `rangedAttackInterval` (`integer`, optional) — default 40 ticks
- `rangedAttackRadius` (`number`, optional) — default 16 blocks
- `projectileHitCommand` (`string`, optional) — single server command run when the projectile hits an entity; omitted means no hit procedure
- `arrivalCommand` (`string`, optional) — single server command run when the boss initially spawns; defaults to a soul-fire particle burst, and an explicit empty string disables it
- `auraCommand` (`string`, optional) — single server command run every boss tick; defaults to a small flame aura, and an explicit empty string disables it

**Result fields:** `created`, `atomicRollback`, `encounterName`, `bossElementName`, `bossRegistryName`, `bossSummonCommand`, `projectileElementName`, `projectileRegistryName`, `ranged`, `bossBar`, `procedures`, `procedureCount`, `projectile`, `boss`

**Verification:** **Test:** create a configured boss encounter, inspect canonical element JSON/generated boss/projectile/procedure Java, read back event procedure attachments, exercise duplicate/name/input/command/numeric/reference/generated-output-collision/Bat negatives and optional-procedure disabling, probe supported/unsupported generators, build the workspace, and record the boss in-game — **Result:** 36/36 core probes, 6/6 targeted rollback-localization probes, 9/9 concurrent localization rollback probes, and 18/18 cross-generator probes passed; the direct workspace build succeeded; RCON summoned the generated boss, and a 307.7-second 1920x1080/60 fps real-GPU video showed the boss bar, boss entity, and flame aura (`/home/ubuntu/devin-evidence/boss-encounter/boss-encounter-probes.json`, `/home/ubuntu/devin-evidence/boss-encounter/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/boss-encounter/localization-rollback-main-probe.json`, `/home/ubuntu/devin-evidence/boss-encounter/concurrent-localization-rollback-probe.json`, `/home/ubuntu/devin-evidence/boss-encounter/feature-workspace-build.log`, `/home/ubuntu/devin-evidence/boss-encounter/verify-inworld-visual.jsonlog`)

### `mcpext_create_boss_arena`

**Description:** Create an atomic boss arena through MCreator's canonical schema-driven pipelines. This typed high-level post-migration feature is not a legacy duplicate registered into built-in MCP. The helper validates generator structure/living-entity/projectile support, distinct collision-free arena/boss/projectile/procedure names, odd arena dimensions, concrete vanilla or custom arena blocks with placeable default states, structure-resource collisions, biome and world-generation settings, boss texture/model/projectile/combat references and ranges, bounded single-line commands, and generated-output collisions before mutation. It synthesizes a gzip-compressed modern structure NBT arena with a full floor, perimeter walls, corner pillars, side lighting, and an optional persistent centered boss entity; it then creates the ranged boss encounter through the canonical boss-encounter pipeline and registers natural world generation through the canonical structure pipeline. If a composed step fails after mutation begins, only the exact element instances created by that call are rolled back in reverse dependency order.

**Parameters:**
- `arenaName` (`string`, required) — CamelCase arena structure element name; default boss name is `<arenaName>Boss`
- `texture` (`string`, required) — imported workspace entity texture, with or without `.png`
- `bossName` (`string`, optional) — custom boss element name
- `model` (`string`, optional) — built-in boss model or imported compatible Java model; default `Biped`
- `arenaSize` (`integer`, optional) — odd width/depth from 9 through 41; default 21
- `floorBlock`, `wallBlock`, `pillarBlock`, `lightBlock` (`string`, optional) — concrete arena blocks; defaults `minecraft:blackstone`, `minecraft:obsidian`, `minecraft:crying_obsidian`, and `minecraft:glowstone`
- `includeBossInStructure` (`boolean`, optional) — embed the boss at the arena center in the structure NBT; default true
- `biomes` (`array`, optional) — biome references or exactly one biome tag; default `#minecraft:is_overworld`
- `spacing`, `separation` (`integer`, optional) — structure-set spacing/separation; defaults 32 and 12
- `generationStep`, `surfaceDetectionType`, `terrainAdaptation`, `projection`, `maxDistanceFromCenter` — optional canonical worldgen-structure controls
- `projectileName` (`string`, optional) — custom projectile element name; default `<bossName>Bolt`
- `projectileItem` (`string`, optional) — concrete projectile item or item-form block reference; default `minecraft:fire_charge`
- `projectileShowParticles`, `projectileIgniteFire`, `projectileDisableGravity` (`boolean`, optional) — projectile behavior flags
- `projectilePower`, `projectileDamage`, `projectileKnockback` — projectile editor-range values
- `aiBase` (`string`, optional) — default `Zombie`; `Bat` is rejected because bats cannot acquire attack targets
- `mobCreatureType`, `health`, `attackStrength`, `attackKnockback`, `movementSpeed`, `followRange`, `bossBarColor`, `bossBarType`, `knockbackResistance`, `armorBaseValue`, `trackingRange`, `xpAmount`, `rangedAttackInterval`, `rangedAttackRadius` — optional canonical boss combat controls
- `projectileHitCommand` (`string`, optional) — single server command run when the projectile hits an entity; omitted means no hit procedure
- `arrivalCommand` (`string`, optional) — single server command run when the boss initially spawns; defaults to a soul-fire particle burst, and an explicit empty string disables it
- `auraCommand` (`string`, optional) — single server command run every boss tick; defaults to a small flame aura, and an explicit empty string disables it

**Result fields:** `created`, `atomicRollback`, `arenaElementName`, `arenaRegistryName`, `arenaPlaceCommand`, `templatePlaceCommand`, `bossElementName`, `bossRegistryName`, `bossSummonCommand`, `bossEmbeddedInStructure`, `bossEntityId`, `arenaSize`, `arenaHeight`, `arenaBlockCount`, `arenaEntityCount`, `arenaBlocks`, `encounter`, `structure`

**Verification:** **Test:** create configured/default/no-embed/custom-block/torch/player-head/zombie-head arenas, parse generated structure NBT and canonical/generated Java/worldgen JSON, exercise validation/name/reference/generated-output collisions and rollback cases, probe supported and unsupported generators, build the workspace, place the arena template, inspect embedded boss/entity and block assertions, and record the arena in-game — **Result:** 30/30 core probes and 22/22 cross-generator probes passed; NeoForge 1.21.1 generated a compatible arena structure with legacy `Name` palette keys and rejected unsupported item/block materials before mutation rather than writing air, while Java datapack and Bedrock addon generators rejected before mutation; the direct workspace build passed; RCON template placement passed floor/pillar/light/entity assertions; a five-minute 1920x1080/60 fps real-GPU recording showed the generated arena and embedded boss (`/home/ubuntu/devin-evidence/boss-arena/boss-arena-probes.json`, `/home/ubuntu/devin-evidence/boss-arena/boss-arena-probes-final377.log`, `/home/ubuntu/devin-evidence/boss-arena/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/boss-arena/cross-generator-probes-final377-clean.log`, `/home/ubuntu/devin-evidence/boss-arena/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/boss-arena/feature-workspace-build-final377.log`, `/home/ubuntu/devin-evidence/boss-arena/verify-inworld-visual.jsonlog`)

### `mcpext_create_armor_set`

**Description:** Create a complete configurable armor set through MCreator's canonical schema-driven element pipeline. This is a typed high-level post-migration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator armor/recipe support, collision-free armor and derived recipe names, concrete item-form repair/crafting materials, grouped/tag-mapped datalist-entry rejection, generator-matched vanilla armor-recipe-shadowing rejection when recipes are enabled, creative-tab and sound references, rarity values, armor-maker texture templates, colors, and saturation/lightness-lock inversion, enabled-piece selection, durability/protection/enchantability/toughness/knockback-resistance ranges, item-registry collisions, existing armor texture/repair-tag/generated outputs, and recipe output collisions before mutation. It generates layer/item textures through MCreator's armor image maker, creates one canonical armor element with selectable pieces and combat values, optionally creates standard shaped crafting recipes, semantically verifies generated outputs against canonical generation previews, and rolls back created elements/textures plus newly owned empty repair tags atomically on failure.

**Parameters:**
- `setName` (`string`, required) — CamelCase base name; creates `<setName>Armor` and derived recipe elements
- `material` (`string`, required) — concrete crafting/repair ingredient as a datalist key, vanilla `minecraft:` ID, or custom item reference
- `displayName` (`string`, optional) — human-readable base display name; defaults to a readable form of `setName`
- `textureTemplate` (`string`, optional) — `Standard`, `Chainmail`, or `Leather`; default `Standard`
- `color` (`string`, optional) — armor texture accent color as `#RRGGBB`; default `#6A5ACD`
- `lockSaturationBrightness` (`boolean`, optional) — lock saturation/brightness while colorizing; default true
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `COMBAT`
- `includeRecipes` (`boolean`, optional) — generate shaped crafting recipes for every enabled piece; default true
- `enableHelmet`, `enableBody`, `enableLeggings`, `enableBoots` (`boolean`, optional) — piece selection; at least one must remain enabled
- `maxDamage` (`integer`, optional) — armor durability multiplier stored by MCreator; default 15
- `damageValueHelmet`, `damageValueBody`, `damageValueLeggings`, `damageValueBoots` (`integer`, optional) — canonical protection values; defaults 2/6/5/2
- `enchantability` (`integer`, optional) — canonical enchantability; default 9
- `toughness`, `knockbackResistance` (`number`, optional) — canonical combat attributes within generator schema ranges
- `equipSound` (`string`, optional) — sound datalist key or `minecraft:` sound ID; omitted uses the vanilla generic armor equip sound, while an explicit empty string selects no sound
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `immuneToFire` (`boolean`, optional) — apply canonical fire immunity to all enabled pieces

**Result fields:** `created`, `atomicRollback`, `setName`, `armorElementName`, `armorRegistryName`, `textureBase`, `textureFiles`, `enabledPieces`, `pieceItemIds`, `giveCommands`, `includeRecipes`, `recipeCount`, `recipes`, `armor`

**Verification:** **Test:** create configured full, partial, no-recipe, and armor-containing-base-name sets using concrete `minecraft:emerald` repair/crafting material; inspect canonical armor/recipe JSON, generated Java/item/equipment/recipe/tag/texture/JAR outputs; exercise validation, grouped-material and generator-matched vanilla-recipe-shadow rejection, repeat/name/texture/generated-output collisions, saturation/lightness-lock pixel analysis, and forced rollback; probe supported and unsupported generators; build the workspace; give/equip armor through RCON; and record armor stands in-game — **Result:** 30/30 core probes and 19/19 cross-generator probes passed; NeoForge 1.21.1 supported copper-ingot armor recipes because that version has no vanilla copper armor while Java datapack and Bedrock addon generators rejected before mutation; direct workspace build passed; RCON gave and equipped `Aegis Probe` armor; a five-minute 1920x1080/60 fps real-GPU recording visibly showed configured blue chainmail-style armor, partial orange armor, and default purple armor on armor stands (`/home/ubuntu/devin-evidence/armor-set/armor-probes.json`, `/home/ubuntu/devin-evidence/armor-set/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/armor-set/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/armor-set/texture-lock-analysis.json`, `/home/ubuntu/devin-evidence/armor-set/feature-workspace-build-reviewfix2.log`, `/home/ubuntu/devin-evidence/armor-set/verify-inworld-smoke.jsonlog`, `/home/ubuntu/devin-evidence/armor-set/verify-inworld-visual.jsonlog`)

### `mcpext_create_armor_set_bonus`

**Description:** Create a canonical full-armor-set bonus procedure for an existing armor element. This is a typed high-level post-migration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator armor/procedure support, the exact armor element and enabled pieces, required-piece subsets, anchor-piece tick availability, procedure-name collisions, vanilla/custom potion-effect and particle references, and all effect/particle numeric ranges before mutation. It compiles Blockly that checks every required armor slot, applies a configurable potion effect and/or emits server-visible particles while the required set is worn; it upgrades weaker matching effects to the configured amplifier, refreshes continuous same-strength effects near expiry, and lets countdown-driven effects reach natural expiry before reapplication, then creates and attaches one canonical procedure to the selected armor-piece tick event, regenerates armor/procedure output, and rolls back procedure creation if attachment or validation fails. Existing armor tick procedures are never overwritten; choose an unoccupied required anchor piece or clear the existing event first.

**Parameters:**
- `armorElementName` (`string`, required) — exact existing armor element name
- `procedureName` (`string`, optional) — procedure element name; default `<armorElementName>SetBonusProcedure`
- `requiredPieces` (`array`, optional) — subset of `helmet`, `body`, `leggings`, `boots`; omitted means every piece enabled on the armor element. Duplicates, empty arrays, disabled pieces, and unknown values are rejected
- `anchorPiece` (`string`, optional) — `auto`, `helmet`, `body`, `leggings`, or `boots`; auto uses the first required piece in armor order. The anchor must be required because its armor tick event drives the bonus
- `applyPotionEffect` (`boolean`, optional) — apply a potion effect while the set is complete, upgrading weaker matching effects and either refreshing continuous effects near expiry or allowing countdown-driven effects to expire naturally; default true
- `potionEffect` (`string`, optional) — effect datalist key, `minecraft:` ID, or `CUSTOM:<potionEffectElement>`; default `minecraft:regeneration`
- `effectAmplifier` (`integer`, optional) — amplifier 0–255; default 0
- `effectDurationTicks` (`integer`, optional) — duration 1–1000000 ticks; default 60 so the effect expires shortly after the set is removed
- `effectRefreshMode` (`string`, optional) — `auto`, `continuous`, or `natural-expiry`; auto uses natural expiry for countdown-driven vanilla regeneration/poison/wither/raid-omen effects and continuous renewal for other effects. Use `natural-expiry` for custom or modded effects whose behavior depends on final countdown ticks
- `spawnParticles` (`boolean`, optional) — emit server-visible particles while the set is complete; default true
- `particle` (`string`, optional) — particle datalist key, `minecraft:` ID, or `CUSTOM:<particleElement>`; default `FLAME`
- `particleXSpread`, `particleYSpread`, `particleZSpread` (`number`, optional) — particle spread 0–1000; defaults 0.25/0.5/0.25
- `particleSpeed` (`number`, optional) — particle speed multiplier 0–1000; default 0.02
- `particleCount` (`integer`, optional) — particles per successful armor tick 1–100; default 3

**Result fields:** `created`, `atomicRollback`, `armorElementName`, `armorRegistryName`, `procedureName`, `requiredPieces`, `requiredPieceItemReferences`, `pieceItemIds`, `anchorPiece`, `eventType`, `applyPotionEffect`, `potionEffect`, `effectAmplifier`, `effectDurationTicks`, `effectRefreshMode`, `resolvedEffectRefreshMode`, `spawnParticles`, `particle`, `particleXSpread`, `particleYSpread`, `particleZSpread`, `particleSpeed`, `particleCount`, `procedureXml`, `attachment`

**Verification:** **Test:** create full, partial, explicit-subset, particle-only, and custom-anchor armor-set bonuses; inspect canonical Blockly XML and generated Java for every required armor slot, exact custom item references, server-side potion application, refresh-mode selection, and `ServerLevel.sendParticles`; exercise missing/wrong/disabled/invalid piece, empty required list, anchor mismatch, occupied anchor, procedure collision, invalid effect/particle/range/refresh mode, and no-action rejection plus repeat-call non-overwrite behavior; probe supported and unsupported generators; build the workspace; equip/remove/re-equip generated armor through RCON; and record the visible armor, particles, and effect icon in-game — **Result:** 31/31 core probes and 25/25 cross-generator probes passed, including pre-mutation rejection without workspace mutation; Java datapack and Bedrock addon generators rejected before mutation while NeoForge 1.21.1 generation succeeded atomically; generated Java checked all armor slots, upgraded weaker matching effects, omitted pre-expiry remaining-duration refresh for natural-expiry regeneration/Wither while retaining it for continuous Health Boost, applied regeneration amplifier 1 for 80 ticks server-side, and emitted flame particles server-side; direct workspace build passed; RCON verified full equipment, active regeneration, expiry after boots removal, reapplication after re-equipping, controlled healing from 10.0 to 13.0 health with natural regeneration disabled, Health Boost continuity at 24.0 health, upgrade of externally renewed amplifier-0 Speed to amplifier 1, and countdown-driven amplifier-4 Wither reaching final/countdown ticks and reducing health from 40.0 to 39.0; a 307.033-second 1920x1080/60 fps real-GPU recording visibly showed the custom armor on the player/armor stand, flame particles, and the regeneration icon (`/home/ubuntu/devin-evidence/armor-set-bonus/armor-set-bonus-probes.json`, `/home/ubuntu/devin-evidence/armor-set-bonus/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/armor-set-bonus/feature-workspace-build.log`, `/home/ubuntu/devin-evidence/armor-set-bonus/armor-set-bonus-rcon-verification.json`, `/home/ubuntu/devin-evidence/armor-set-bonus/review-edge-runtime.json`, `/home/ubuntu/devin-evidence/armor-set-bonus/review-countdown-runtime.json`, `/home/ubuntu/devin-evidence/armor-set-bonus/armor_set_bonus_5min.mp4`)

### `mcpext_create_tool`

**Description:** Create a canonical basic sword, pickaxe, axe, shovel, hoe, or multitool through MCreator's schema-driven element pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator tool support, collision-free element/registry names, existing item textures and optional GUI textures, creative-tab/rarity/harvest-tier values, durability/efficiency/enchantability/damage/attack-speed ranges, concrete or `TAG:` repair references (normalizing the wheat crop block input to harvested wheat seeds and resolving `TAG:mod:` aliases), crafting-remainder consistency, item-registry collisions, managed repair-tag ownership, literal explicit `TAG:` nested-entry preservation in shared vanilla tool tags, while unmappable raw `#` entries follow actual generator output rather than being mistaken for nested tags, and generated-output collisions before mutation. It creates one canonical Tool element through generated-JSON validation/generation, verifies generated Java, item model/item definition, localization, vanilla tool-type tags, and either the modern managed repair tag or legacy inline repair ingredient semantically, rejects unsupported datapack/Bedrock generators before mutation, and rolls back the exact created element plus owned repair-tag state atomically on failure. Specialized Shield/Shears/Fishing rod/Special behavior, recipes, custom geometry, attributes, and procedures remain composition scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new tool element
- `texture` (`string`, required) — existing workspace item texture used for the tool icon, without `.png`
- `displayName` (`string`, optional) — human-readable tool name; defaults to a readable form of `elementName`
- `guiTexture` (`string`, optional) — existing workspace item texture used for inventory/GUI rendering
- `toolType` (`string`, optional) — `Sword`, `Pickaxe`, `Axe`, `Shovel`, `Hoe`, or `MultiTool`; `Spade` is accepted as an alias for `Shovel`, default `Sword`
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `TOOLS`
- `specialInformation` (`array`, optional) — up to 20 nonblank fixed tooltip lines
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `usageCount` (`integer`, optional) — durability damage count 0–128000, default 450; zero creates an unbreakable tool
- `efficiency` (`number`, optional) — mining efficiency; type-aware defaults are used
- `attackSpeed` (`number`, optional) — attack speed; type-aware defaults are used
- `enchantability` (`integer`, optional) — canonical enchantability 1–128000, default 10
- `damageVsEntity` (`number`, optional) — melee damage value before vanilla type-specific adjustments; type-aware defaults are used
- `blockDropsTier` (`string`, optional) — `WOOD`, `STONE`, `IRON`, `DIAMOND`, `GOLD`, or `NETHERITE`; default `IRON`
- `immuneToFire` (`boolean`, optional) — make the tool fire resistant
- `repairItems` (`array`, optional) — up to 20 distinct concrete or `TAG:` item/block references supported by the active generator; the wheat crop block input is normalized to harvested wheat seeds because the crop has no direct repair item form
- `reuseEmptyRepairTag` (`boolean`, optional) — explicitly reuse a completely empty canonical repair-tag leftover; default false protects user-created empty tags, while configured or non-empty tags are never overwritten
- `stayInGridWhenCrafting` (`boolean`, optional) — keep the tool in the crafting grid
- `damageOnCrafting` (`boolean`, optional) — consume durability instead of the tool when crafting; requires `stayInGridWhenCrafting=true` and positive `usageCount`

**Result fields:** canonical creation fields plus `atomicRollback`, `toolItemId`, `giveCommand`, configured display/texture/type/tab/combat metadata, `repairItems`, `generatedOutputs`, and `validationResults`

**Verification:** **Test:** create default and fully configured tools, shared-tag swords, shovel alias, multitool, crafting-remainder axe, and unbreakable hoe fixtures; inspect canonical JSON, generated Java/model/item-definition/localization/managed tags/JAR entries; exercise texture, type, tab, rarity, tier, numeric, repair-reference, duplicate/registry/output/repair-tag collision, and crafting consistency rejection; probe supported and unsupported generators; build the workspace; mine stone with the configured pickaxe and inspect armor-stand equipment through RCON; and record visible first-person/armor-stand tools in-game — **Result:** 86/86 core probes and 26/26 cross-generator probes passed, canonical/generated/JAR inspection passed 36/36 checks, `TAG:mod:` alias, wheat crop normalization to harvested wheat seeds, unqualified explicit `TAG:` nested-tag preservation, and raw `#` nested-tag overwrite rejection verified; grouped `Blocks.STONE` and file-only shared vanilla-tag content rejected safely, NeoForge 1.21.1 generated the legacy inline repair-ingredient shape while datapack/Bedrock rejected before mutation, direct workspace build passed, RCON verified all five armor-stand tools plus pickaxe mining with durability damage 1, and a 307.084-second 1920x1080/60 real-GPU recording visibly showed the generated tools (`/home/ubuntu/devin-evidence/basic-tool/tool-probes.json`, `/home/ubuntu/devin-evidence/basic-tool/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/basic-tool/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/basic-tool/basic-tool-rcon-verification.json`, `/home/ubuntu/devin-evidence/basic-tool/basic_tool_visual_5min.mp4`)

### `mcpext_create_treasure_structure`

**Description:** Create an atomic treasure structure through MCreator's canonical schema-driven loot-table and worldgen-structure pipelines. This is a typed high-level orchestration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator structure/loot-table support, `.nbt` structure-resource support, distinct collision-free element and resource names, bounded dimensions, concrete non-air/non-tag floor/wall/roof/light blocks, cardinal chest orientation, nonempty loot pools, biome/generation settings, and structure-resource/generated-output collisions before mutation. It creates the chest loot table first, synthesizes a full-volume gzipped structure NBT with explicit interior/doorway air, floor/wall/roof/light blocks, and exactly one chest block entity referencing that loot table, then creates the worldgen structure through canonical structure generation. Modern generators use `id`/`properties` palette keys and NeoForge 1.21.1 uses legacy `Name`/`Properties` keys. Generators without modern `.nbt` structure resources, including Bedrock addon generation, are rejected before mutation, and exact created elements roll back atomically on failure.

**Parameters:**
- `treasureName` (`string`, required) — CamelCase treasure structure element name; default loot-table element name is `<treasureName>Loot`
- `lootTableName` (`string`, optional) — CamelCase chest loot-table element name; must resolve distinctly from `treasureName`
- `structure` (`string`, optional) — lowercase flat structure resource name without extension using letters, digits, `_`, `.`, or `-`; defaults to the snake_case registry name of `treasureName`
- `width`, `depth` (`integer`, optional) — structure footprint dimensions from 5 through 31 blocks; defaults 9x9
- `height` (`integer`, optional) — structure height from 4 through 12 blocks including floor and roof; default 5
- `floorBlock` (`string`, optional) — concrete floor block; default `minecraft:stone_bricks`
- `wallBlock` (`string`, optional) — concrete perimeter wall block; default `minecraft:mossy_stone_bricks`
- `roofBlock` (`string`, optional) — concrete roof block; default `minecraft:cracked_stone_bricks`
- `lightBlock` (`string`, optional) — concrete interior light block; default `minecraft:glowstone`
- `chestFacing` (`string`, optional) — `north`, `east`, `south`, or `west`; default `north`
- `lootPools` (`array`, required) — chest loot pools using the same pool/entry schema as `mcpext_create_loot_table`; at least one pool and one entry are required
- `biomes` (`array`, optional) — biome references or exactly one biome tag where the structure generates; default `#minecraft:is_overworld`
- `spacing` (`integer`, optional) — structure-set spacing 1–4096; default 24
- `separation` (`integer`, optional) — structure-set separation 0–4095, smaller than spacing; default 8
- `generationStep` (`string`, optional) — generator-supported world-generation step; default `SURFACE_STRUCTURES`
- `surfaceDetectionType` (`string`, optional) — heightmap used for surface projection; default `WORLD_SURFACE_WG`
- `terrainAdaptation` (`string`, optional) — `none`, `beard_thin`, `beard_box`, `bury`, or `encapsulate`; default `none`
- `projection` (`string`, optional) — `rigid` or `terrain_matching`; default `rigid`
- `maxDistanceFromCenter` (`integer`, optional) — maximum jigsaw distance from center 1–128, capped at 116 unless terrain adaptation is `none`

**Result fields:** `created`, `atomicRollback`, `treasureElementName`, `treasureRegistryName`, `structurePlaceCommand`, `templatePlaceCommand`, `lootTableElementName`, `lootTableResourceLocation`, `lootCommand`, `width`, `depth`, `height`, `chestPosition`, `chestFacing`, `structureBlockCount`, `chestCount`, `structureBlocks`, `lootTable`, and `structure`.

**Verification:** **Test:** create a custom-dimensioned treasure structure with emerald/gold chest loot, inspect canonical/generated loot-table JSON, full-volume structure NBT, worldgen outputs, and packaged JAR entries; place the template/registered structure in-game; verify pre-open chest `LootTable` wiring and generated loot after interaction; exercise duplicate/distinct-name, dimension, orientation, missing/tag block, empty/missing loot, invalid biome/resource, collision, and rollback rejection; probe supported and unsupported generators — **Result:** 38/38 core probes and 24/24 cross-generator probes passed through the final installed plugin, including custom `CUSTOM:CompatStone` floor support, itemless custom block support for block-only structure placement, torch lights with verified support, NeoForge 1.21.1 legacy palette output, datapack 26.3.x modern palette output, and Bedrock premutation rejection. Direct feature workspace build passed and packaged JAR inspection verified chest loot JSON, full 594-block 11x6x9 NBT volume with explicit air/doorway positions, four supported side-wall light positions, exactly one chest at `(5,1,4)`, and all worldgen outputs. RCON proof passed exact pre-open `compat20263:chests/treasure_probe_loot` wiring, chest right-click loot generation, independent loot-command inventory proof, and structure block assertions. A 307.284-second 1920x1080/60 fps real-GPU video visibly showed the complete structure, interior lights/chest, doorway, and generated loot (`/home/ubuntu/devin-evidence/treasure-structure/treasure-structure-probes.json`, `/home/ubuntu/devin-evidence/treasure-structure/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/treasure-structure/jar-inspection.json`, `/home/ubuntu/devin-evidence/treasure-structure/treasure-structure-rcon-verification.json`, `/home/ubuntu/devin-evidence/treasure-structure/treasure_structure_visual_5min.mp4`).

### `mcpext_create_damage_type`

**Description:** Create a configurable basic damage type through MCreator's canonical schema-driven element pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator damage-type coverage, collision-free element/registry names, canonical exhaustion/scaling/effects values, death-message length/control characters/placeholders/escaped literal percent signs, generator-specific death-message field exclusions, differing pre-existing death-message localization values, and generated-output collisions before mutation. It creates one canonical damage-type element, verifies generated damage-type JSON against the canonical generation preview, verifies exact death-message localization on generators that emit it, rejects ignored death-message inputs before mutation on datapack generators that exclude those fields, rejects partial generator support, and rolls back the exact created element atomically on failure. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new damage-type element
- `exhaustion` (`number`, optional) — hunger exhaustion caused by this damage type from 0 through 100; default 0.1
- `scaling` (`string`, optional) — `never`, `always`, or `when_caused_by_living_non_player`; default `never`
- `effects` (`string`, optional) — vanilla damage sound/effect variant `hurt`, `thorns`, `drowning`, `burning`, `poking`, or `freezing`; default `hurt`
- `normalDeathMessage` (`string`, optional) — death message using `<player>` and optionally `<attacker>`; default `<player> died`; rejected on generators that exclude death-message fields
- `itemDeathMessage` (`string`, optional) — death message using `<player>`, `<attacker>`, and optionally `<item>`; default `<player> was killed by <attacker> using <item>`; rejected on generators that exclude death-message fields
- `playerDeathMessage` (`string`, optional) — death message using `<player>` and optionally `<attacker>`; default `<player> died whilst trying to escape <attacker>`; rejected on generators that exclude death-message fields

**Result fields:** canonical creation fields plus `atomicRollback`, `damageTypeId`, `registryName`, configured exhaustion/scaling/effects values, `deathMessageLocalization`, `generatedOutputs`, and validation results

**Verification:** **Test:** create fully configured, default, and case-normalized damage types; inspect canonical/generated JSON, localization, and packaged JAR entries; submit invalid scaling/effects/exhaustion values, raw `%` formatting tokens, control characters, unsupported placeholders, overlong messages, element collisions, and generated-output collisions; probe NeoForge/Java-datapack/Bedrock generators including exact datapack ignored-input rejection; apply nonlethal and lethal damage through RCON; and record the exact custom death message in-game — **Result:** 25/25 core probes, 7/7 localization review-edge probes, 21/21 cross-generator probes, and 5/5 canonical/generated/JAR checks passed through the final installed plugin. RCON accepted nonlethal and lethal `/damage` commands, the exact custom death message `Dev was shattered by arcane cold` was logged and visibly rendered in a 307.467-second 1920x1080/60 fps GPU capture, and audio-regression dynamic verification passed the damage-type non-silence window (`/home/ubuntu/devin-evidence/damage-type/damage-type-probes-final.json`, `/home/ubuntu/devin-evidence/damage-type/cross-generator-probes-final.json`, `/home/ubuntu/devin-evidence/damage-type/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/damage-type/damage-type-rcon-verification.json`, `/home/ubuntu/devin-evidence/damage-type/video-validation.json`)


### `mcpext_create_game_rule`

**Description:** Create a configurable boolean or integer game rule through MCreator's canonical schema-driven element pipeline. This is a typed high-level gameplay/configuration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator game-rule coverage, collision-free element names, canonical `Logic`/`Number` types, game-rule categories, type-compatible default values, non-empty bounded display/description text, differing pre-existing localization values, exact vanilla unnamespaced legacy-name collisions such as `keepInventory`, and untracked shared generated-output collisions before mutation. It stores one canonical game-rule element, persists the canonical `logic`/`number` type metadata used by MCreator's UI, verifies the shared game-rule registration and exact display/description localization semantically, supports registry-backed namespaced rules on modern generators and unnamespaced lowercase-first-letter rules on legacy generators, and rolls back the exact created element atomically on failure. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new game-rule element
- `displayName` (`string`, optional) — display name shown in the game-rule UI; defaults to a readable form of `elementName`
- `description` (`string`, optional) — non-empty game-rule description; defaults to `displayName`
- `category` (`string`, optional) — `PLAYER`, `UPDATES`, `CHAT`, `DROPS`, `MISC`, `MOBS`, or `SPAWNING`; default `MISC`
- `type` (`string`, optional) — `Logic` or `Number`; defaults to `Number` unless exactly one matching default-value input is supplied
- `defaultValueLogic` (`boolean`, optional) — default boolean value for a `Logic` rule; cannot be combined with `defaultValueNumber`
- `defaultValueNumber` (`integer`, optional) — default integer value for a `Number` rule; cannot be combined with `defaultValueLogic`

**Result fields:** canonical creation fields plus `atomicRollback`, `gameRuleName`, `registryName`, `registryBacked`, `type`, `category`, `defaultValue`, `metadataType`, `localizationKeys`, and `generatedOutputs`.

**Verification:** **Test:** create configured Logic and Number rules, default/case-normalized rules, and type-inference fixtures; inspect canonical definitions, persisted type metadata, shared generated registration, localization, and packaged JAR entries; submit invalid type/category/default/text inputs, element collisions, differing/exact localization collisions, untracked shared-output collisions, and deletion/regeneration lifecycle checks; probe NeoForge 1.21.1 plus datapack/Bedrock rejection; query and change the generated namespaced rules through player-visible `/gamerule` commands in-game — **Result:** 27/27 core probes, 22/22 cross-generator probes, and 6/6 canonical/generated/JAR checks passed through the final installed plugin. NeoForge 1.21.1 generated the legacy unnamespaced `crossRule` registration, while Java datapack and Bedrock addon generators rejected unsupported generation before mutation. RCON verification observed initial `compat20263:game_rule_probe=true` and `compat20263:number_rule_probe=7`, accepted the player-typed change to false, and restored the fixture; a 307.45-second 1920x1080/60 fps GPU capture visibly shows all three command outputs (`/home/ubuntu/devin-evidence/game-rule/game-rule-probes.json`, `/home/ubuntu/devin-evidence/game-rule/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/game-rule/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/game-rule/game-rule-rcon-verification.json`, `/home/ubuntu/devin-evidence/game-rule/video-validation.json`)

### `mcpext_create_attribute`

**Description:** Create a configurable ranged attribute through MCreator's canonical schema-driven element pipeline. This is a typed high-level gameplay/configuration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator attribute coverage, collision-free element names, finite min/default/max ranges, canonical sentiment values, player/all-entity/specific-entity targeting combinations, concrete spawnable entity references, differing pre-existing localization values, and untracked shared generated-output collisions before mutation. It stores one canonical attribute element, verifies the shared generated attribute registration, entity attachment handler, exact translation localization, and packaged output semantically, and rolls back the exact created element atomically on failure. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new attribute element
- `displayName` (`string`, optional) — display name shown for the attribute; defaults to a readable form of `elementName`
- `minValue` (`number`, optional) — minimum attribute value; default 0
- `maxValue` (`number`, optional) — maximum attribute value; default 1
- `defaultValue` (`number`, optional) — default attribute value; default 0 and must be between `minValue` and `maxValue`
- `sentiment` (`string`, optional) — `POSITIVE`, `NEUTRAL`, or `NEGATIVE`; default `POSITIVE`
- `addToAllEntities` (`boolean`, optional) — add the attribute to every living entity type supporting attributes; default false
- `addToPlayers` (`boolean`, optional) — add the attribute to players; default false
- `entities` (`array`, optional) — vanilla or custom living entity references to receive the attribute; required when neither broader target flag is true and rejected when `addToAllEntities` is true because generated output ignores the specific list

**Result fields:** canonical creation fields plus `atomicRollback`, `attributeKey`, `registryName`, configured range/sentiment/targeting values, `entities`, `localizationKeys`, and `generatedOutputs`.

**Verification:** **Test:** create player-attached, zombie-specific, all-entity, generator-rounded decimal, and exact-localization-reuse attributes; inspect canonical definitions, shared generated registration/entity attachments, localization, and packaged JAR entries; submit missing-target, contradictory-target, invalid range/default/sentiment/entity/text, duplicate, non-living-target, collision, and untracked shared-output cases; probe NeoForge 1.21.1 plus datapack/Bedrock rejection; query and change the generated player attribute through player-visible `/attribute` commands in-game — **Result:** 27/27 core probes, 22/22 cross-generator probes, and 5/5 canonical/generated/JAR checks passed through the final installed plugin. RCON verification observed initial player base value `2.5`, zombie base value `0.25`, accepted the typed change to `4.5`, and restored the fixture; a 306.767-second 1920x1080/60 fps GPU capture visibly shows the exact `/attribute` output and successful assignment (`/home/ubuntu/devin-evidence/attribute/attribute-probes.json`, `/home/ubuntu/devin-evidence/attribute/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/attribute/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/attribute/attribute-rcon-verification.json`, `/home/ubuntu/devin-evidence/attribute/video-validation.json`)

### `mcpext_create_elemental_weapon`

**Description:** Create a canonical elemental sword composition through MCreator's schema-driven generated-JSON pipeline. This is a typed high-level gameplay feature, not a loose legacy duplicate registered into built-in MCP. The helper composes the merged basic-tool and damage-type helpers with a typed on-hit procedure, validates generator support, item/GUI textures, fire/ice/lightning affinity-conditional inputs, particle references/tuning, collision-free composed names, custom death messages, combat/tool values, vanilla damage sound/effect wiring, and canonical procedure dependencies. The generated procedure uses canonical `wait`/`queueServerWork` behavior to apply additional custom elemental damage after vanilla melee invulnerability rather than clearing or weakening normal hit protection, then ignites or freezes the target or strikes lightning and emits server-side particles. It verifies generated Java/JSON/localization semantically, rejects unsupported datapack/Bedrock generators before mutation, and rolls back all composed elements atomically on failure. Recipes, repair ingredients, custom geometry, and unrelated procedure wiring remain composition scope. Legacy endpoint behavior remains unchanged.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new sword weapon element
- `texture` (`string`, required) — existing workspace item texture used for the weapon icon, without `.png`
- `displayName` (`string`, optional) — human-readable weapon display name; defaults to a readable form of `elementName`
- `guiTexture` (`string`, optional) — existing workspace item texture used for inventory/GUI rendering, without `.png`
- `element` (`string`, optional) — `fire`, `ice`, or `lightning`; default `fire`
- `damageTypeName` (`string`, optional) — composed custom damage-type element name; default `<elementName>Damage`
- `procedureName` (`string`, optional) — composed on-hit procedure element name; default `<elementName>OnHitProcedure`
- `effectDamage` (`number`, optional) — additional custom elemental damage dealt on hit, greater than zero; default 2
- `fireSeconds` (`integer`, optional) — fire-only target ignition seconds 1–30; default 4
- `frozenTicks` (`integer`, optional) — ice-only target frozen ticks 1–600; default 100
- `visualOnlyLightning` (`boolean`, optional) — lightning-only visual-only strike flag; default true
- `spawnParticles` (`boolean`, optional) — emit elemental particles at the hit entity; default true
- `particle` (`string`, optional) — particle datalist key or `CUSTOM:<particleElement>`; defaults to `FLAME`, `SNOWFLAKE`, or `ELECTRIC_SPARK` by affinity
- `particleCount` (`integer`, optional) — particles per hit 1–100; default 12
- `particleXSpread`, `particleYSpread`, `particleZSpread` (`number`, optional) — particle spread; defaults 0.35, 0.6, 0.35
- `particleSpeed` (`number`, optional) — particle speed; default 0.03
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `TOOLS`
- `specialInformation` (`array`, optional) — fixed tooltip lines
- `usageCount` (`integer`, optional) — durability damage count; zero is unbreakable, default 450
- `damageVsEntity` (`number`, optional) — melee damage before vanilla sword adjustments; default 5
- `attackSpeed` (`number`, optional) — attack speed; vanilla swords are 1.6
- `enchantability` (`integer`, optional) — enchantability; default 10
- `immuneToFire` (`boolean`, optional) — whether the weapon item entity is immune to fire
- `normalDeathMessage`, `itemDeathMessage`, `playerDeathMessage` (`string`, optional) — custom death messages using documented `<player>`, `<attacker>`, and `<item>` placeholders

**Result fields:** `created`, `atomicRollback`, composed element/procedure names and IDs, `giveCommand`, affinity/effect values, optional particle tuning, `procedureXml`, and nested `weapon`, `damageType`, and `attachment` results.

**Verification:** **Test:** create fully configured fire, custom-name ice, visual/real lightning, custom death-message, no-particle, collision, and rollback fixtures; inspect canonical definitions, generated damage JSON/procedure Java/tool Java/localization, and packaged JAR entries; submit invalid affinity-conditional, texture, particle, numeric, rarity/tab, death-message, duplicate-name, and composition-collision cases; probe NeoForge 1.21.1 plus datapack/Bedrock rejection; attack real targets through player input and measure health/fire/durability through RCON — **Result:** 46/46 core probes, 20/20 cross-generator probes, and 6/6 canonical/generated/JAR checks passed; NeoForge 1.21.1 generated compatible delayed-damage output while datapack/Bedrock rejected before mutation; 13 RCON-observed player-input hits reduced fresh husks from 20.0 to 11.636 health with fire and durability consumption; the GPU proof is `/home/ubuntu/devin-evidence/elemental-weapon/elemental_weapon_visual_5min.mp4` (306.984s, SHA-256 `0669baccf81b3e57db8fca67bd1cae572abd6e3bcb2b201e8679ab64c51d0b93`), and the synchronized audio matrix passed 11/11 trigger windows with zero OpenAL errors (`/home/ubuntu/devin-evidence/elemental-weapon/video-validation.json`, `/home/ubuntu/devin-evidence/audio-regression/audio-verification-summary.json`).

### `mcpext_create_tool_set`

**Description:** Create a complete configurable tool/weapon equipment progression set through MCreator's canonical schema-driven element pipeline. This is a typed high-level post-migration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator tool/recipe support, collision-free tool and derived recipe names, concrete item-form repair/crafting materials, grouped/tag-mapped datalist-entry rejection, generator-matched vanilla stick-based tool-recipe-shadowing rejection when recipes are enabled, creative-tab references, rarity and harvest-tier values, enabled-tool selection, durability/efficiency/enchantability/damage/attack-speed ranges, item-registry collisions, existing procedural texture/repair-tag/generated outputs, preexisting workspace repair-tag namespace aliases, and competing shaped recipe inputs before mutation. Shaped-input comparison is translation- and horizontal-mirror-aware, conservatively treats tag or multi-item ingredients as potentially overlapping, parses single-item ingredient arrays exactly, and reads active singular flat or generated brewing-subdirectory recipe JSON for code-locked recipes because those files are what Minecraft loads. The base name may match an existing material element because only suffixed tool/recipe names are claimed. It generates distinct procedural sword/pickaxe/axe/shovel/hoe item icons, creates canonical Tool elements with per-tool combat overrides, optionally creates standard shaped crafting recipes, semantically verifies generated outputs against canonical generation previews, and rolls back created elements/textures plus owned tag/localization/base-generation state atomically on failure.

**Parameters:**
- `setName` (`string`, required) — CamelCase base name; creates `<setName>Sword/Pickaxe/Axe/Shovel/Hoe` and derived recipe elements. It may match an existing material element because the base name itself is not claimed
- `material` (`string`, required) — concrete crafting/repair ingredient as a datalist key, vanilla `minecraft:` ID, or custom item reference
- `displayName` (`string`, optional) — human-readable base display name; defaults to a readable form of `setName`
- `color` (`string`, optional) — procedural item-icon accent color as `#RRGGBB`; default `#6A5ACD`
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `TOOLS`
- `includeRecipes` (`boolean`, optional) — generate shaped crafting recipes for every enabled tool; default true
- `enableSword`, `enablePickaxe`, `enableAxe`, `enableShovel`, `enableHoe` (`boolean`, optional) — tool selection; at least one must remain enabled
- `usageCount` (`integer`, optional) — canonical tool durability; default 450
- `efficiency` (`number`, optional) — canonical mining efficiency; default 6.0
- `enchantability` (`integer`, optional) — canonical enchantability; default 10
- `blockDropsTier` (`string`, optional) — `WOOD`, `STONE`, `IRON`, `DIAMOND`, `GOLD`, or `NETHERITE`; default `IRON`
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `immuneToFire` (`boolean`, optional) — apply canonical fire immunity to all enabled tools
- `damageVsEntitySword`, `damageVsEntityPickaxe`, `damageVsEntityAxe`, `damageVsEntityShovel`, `damageVsEntityHoe` (`number`, optional) — per-tool canonical damage values; defaults 5.0/3.0/7.0/3.5/1.0
- `attackSpeedSword`, `attackSpeedPickaxe`, `attackSpeedAxe`, `attackSpeedShovel`, `attackSpeedHoe` (`number`, optional) — per-tool canonical attack speeds; defaults 1.6/1.2/0.9/1.0/2.0

**Result fields:** `created`, `atomicRollback`, `setName`, `textureFiles`, `enabledTools`, `toolItemIds`, `giveCommands`, `includeRecipes`, `toolCount`, `tools`, `recipeCount`, `recipes`

**Verification:** **Test:** create configured full, partial, no-recipe, custom-material, and material-name-matching sets; inspect canonical tool/recipe JSON, generated Java/item/model/recipe/tag/texture/JAR outputs; exercise validation, grouped-material and generator-matched vanilla-recipe-shadow rejection, repeat/name/texture/repair-tag/generated-output collisions, preexisting workspace repair-tag aliases, same-material, mirrored-orientation, tag-ingredient, nested code-locked generated-JSON, inactive plural-copy, and shaped recipe-input collision cases, and forced rollback including regeneration resurrection checks; probe supported and unsupported generators; build the workspace; assert generated tools on armor stands through RCON; and use the existing five-armor-stand GPU recording because the review fixes do not alter successful generated gameplay assets — **Result:** 45/45 core probes, 9/9 recipe-collision review-edge probes, and 19/19 cross-generator probes passed; NeoForge 1.21.1 supported copper-ingot tool recipes because that version has no vanilla copper tools while Java datapack and Bedrock addon generators rejected before mutation; direct workspace build passed; five equipment-NBT assertions returned `Test passed. Count: 1`; the existing five-minute 1920x1080/60 fps real-GPU recording visibly showed distinct green sword, pickaxe, axe, shovel, and hoe icons in the hotbar, in the player's hand, and on armor stands (`/home/ubuntu/devin-evidence/tool-set/tool-probes-reviewfix5.json`, `/home/ubuntu/devin-evidence/tool-set/recipe-collision-probes-reviewfix5.json`, `/home/ubuntu/devin-evidence/tool-set/cross-generator-probes-reviewfix5.json`, `/home/ubuntu/devin-evidence/tool-set/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/tool-set/feature-build-reviewfix5.log`, `/home/ubuntu/devin-evidence/tool-set/verify-rcon-reviewfix5.jsonlog`, `/home/ubuntu/devin-evidence/tool-set/verify-inworld-visual.jsonlog`)

### `mcpext_create_fluid`

**Description:** Create a complete configurable custom fluid through MCreator's canonical schema-driven element pipeline. This is a typed high-level post-migration feature, not a loose legacy duplicate registered into built-in MCP. The helper validates generator fluid support, collision-free element and runtime fluid/block/bucket registry names, WATER/LAVA behavior-family values, existing texture references, generated texture-target collisions, procedural colors, fog/tint/particle/sound/creative-tab/rarity/map-color references, physics and visual numeric editor ranges, fog fixed-value/procedure exclusivity, typed procedure return/dependency contracts, bucket-settings consistency, registry-aware collision checks that compare fluid source/flowing IDs only with fluid registrations, block IDs only with block-providing entries, and generated bucket IDs only with item-providing entries, plus existing generated outputs before mutation. When textures are omitted it generates animated vertical-strip still/flowing textures with `.png.mcmeta` metadata and a procedural bucket icon. It creates one canonical fluid element through canonical generated-JSON validation/generation, semantically verifies generated Java/JSON outputs against canonical generation previews, and rolls back the exact created element plus owned textures atomically on failure. Generated custom fluids can be referenced by the merged custom fishing-mechanic helper without manually authoring Java; custom-fluid target references prefer exact CUSTOM keys or lowercase runtime IDs before case-insensitive fallback and fail closed when no unique match remains.

**Parameters:**
- `elementName` (`string`, required) — CamelCase name for the new fluid element; runtime IDs use `<modid>:<registry_name>`, `<modid>:flowing_<registry_name>`, and optionally `<modid>:<registry_name>_bucket`
- `displayName` (`string`, optional) — human-readable fluid name; defaults to a readable form of `elementName`, maximum 256 characters
- `bucketDisplayName` (`string`, optional) — human-readable bucket item name; default `<displayName> Bucket`, maximum 256 characters
- `fluidType` (`string`, optional) — `WATER` or `LAVA`; default `WATER`
- `color` (`string`, optional) — procedural fluid/bucket accent color as `#RRGGBB`; defaults to blue for `WATER` or orange for `LAVA`
- `stillTexture`, `flowingTexture` (`string`, optional) — existing workspace block textures without `.png`; omitted textures are generated procedurally
- `bucketTexture` (`string`, optional) — existing workspace item texture without `.png`; omitted when bucket generation is enabled produces a procedural bucket icon
- `renderOverlayTexture` (`string`, optional) — existing workspace misc/overlay texture shown while submerged
- `generateBucket` (`boolean`, optional) — generate the placeable bucket item; default true
- `creativeTab` (`string`, optional) — creative-tab datalist key for the bucket; default `TOOLS`
- `emptySound` (`string`, optional) — sound datalist key or `minecraft:` sound ID for bucket emptying
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `specialInformation` (`array`, optional) — up to 20 nonblank fixed bucket tooltip lines, each at most 256 characters
- `tintType` (`string`, optional) — one of MCreator's fluid tint choices; default `No tint`
- `hasFog` (`boolean`, optional) — enable custom submerged fog; required before fog colors/distances/procedures may be supplied
- `fogColor` (`string`, optional) — fog color as `#RRGGBB`; defaults to `color` when fog is enabled
- `fogStartDistance`, `fogEndDistance` (`number`, optional) — fixed fog distances; each is mutually exclusive with its corresponding fog procedure
- `fogStartProcedure`, `fogEndProcedure` (`string`, optional) — number-returning procedures using the supported fog dependency set
- `canMultiply` (`boolean`, optional) — canonical fluid multiplication behavior flag
- `flowRate` (`integer`, optional) — canonical flow rate from 1 to 100000; default 5
- `levelDecrease` (`integer`, optional) — canonical level decrease from 1 to 8; default 1
- `slopeFindDistance` (`integer`, optional) — canonical slope search distance from 1 to 16; default 4
- `flowStrength` (`number`, optional) — finite canonical entity push strength from -25 to 25; default 1
- `spawnParticles` (`boolean`, optional) — enable configured drip particles
- `dripParticle` (`string`, optional) — particle datalist key or `minecraft:` particle ID; defaults to `DRIP_WATER` or `DRIP_LAVA` according to `fluidType`
- `luminosity` (`integer`, optional) — canonical fluid-type luminosity from 0 to 100
- `density`, `viscosity`, `temperature` (`integer`, optional) — canonical fluid-type physics values within generator schema ranges; defaults 1000/1000/300
- `resistance` (`number`, optional) — finite block resistance within the canonical editor range; default 100
- `luminance`, `lightOpacity` (`integer`, optional) — canonical light emission/opacity values from 0 to 15; defaults 0/1
- `emissiveRendering` (`boolean`, optional) — canonical emissive block-rendering flag
- `tickRate` (`integer`, optional) — canonical scheduled tick rate within the generator schema range; default 10
- `ignitedByLava` (`boolean`, optional) — canonical fire ignition flag
- `flammability`, `fireSpreadSpeed` (`integer`, optional) — canonical fire behavior values from 0 to 1024
- `mapColor` (`string`, optional) — map-color datalist key; omitted uses the generator/fluid-type default
- `onBlockAdded`, `onNeighbourChanges`, `onTickUpdate`, `onEntityCollides`, `onRandomUpdateEvent`, `onDestroyedByExplosion`, `beforeReplacingBlock` (`string`, optional) — void procedure hooks validated against their canonical dependency sets
- `flowCondition` (`string`, optional) — logic-returning procedure controlling whether the fluid may flow, validated against the canonical flow dependency set

**Result fields:** `created`, `atomicRollback`, `elementName`, `elementType`, `fluidType`, `displayName`, `generatedBucket`, `bucketDisplayName`, `textures`, `textureFiles`, `physics`, `visuals`, `generatedOutputs`, `fluidId`, `flowingFluidId`, `blockId`, `bucketItemId`, `setblockCommand`, `giveBucketCommand`, `fishingTargetHint`

**Verification:** **Test:** create configured lava, no-bucket water, existing-texture, and procedure-hook fluids; inspect canonical fluid JSON, generated Java/blockstate/model/item-definition/JAR outputs, animated texture dimensions/metadata, runtime IDs, repeat-element rejection, registry collisions, validation negatives, procedure return-type validation, correct-return typed procedure hooks, reverse fluid-ID collision rejection, cross-registry flowing-item coexistence, exact bucket-item collision rejection, and fishing exact-key/runtime-ID priority and loose-reference ambiguity rejection including mixed key/registry lookalikes, existing-texture preservation, texture collisions, and generated-output rollback; probe supported and unsupported generators; build the workspace; place both fluids and give both buckets through RCON; and record both visible fluids plus the bucket in-game — **Result:** 48/48 core probes, 25/25 typed-procedure/collision edge probes, 5/5 procedure-hook compile probes, and 19/19 cross-generator probes passed; NeoForge 1.21.1 supported creation while Java datapack and Bedrock addon generators rejected before mutation; direct workspace build passed; real-GPU visual proof recorded both animated fluids for 307.583333 seconds (`/home/ubuntu/devin-evidence/fluid-helper/fluid-probes.json`, `/home/ubuntu/devin-evidence/fluid-helper/fluid-review-edge-probes.json`, `/home/ubuntu/devin-evidence/fluid-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/fluid-helper/fluid-procedure-compile-probe.json`, `/home/ubuntu/devin-evidence/fluid-helper/feature-workspace-build.log`, `/home/ubuntu/devin-evidence/fluid-helper/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/fluid-helper/video-format.txt`)

### `mcpext_create_projectile_wand`

**Description:** Create a complete projectile-ability wand through MCreator's canonical schema-driven element pipeline. This is a typed high-level post-migration feature, not a legacy duplicate registered into built-in MCP. The helper validates generator projectile/item/procedure support, collision-free wand/projectile/procedure names, existing item textures, creative-tab and item-use-animation datalist references, rarity values, stack/durability/enchantability/use-duration ranges, incompatible constant-shot versus charged-shot modes and charged use durations too short to reach minimum projectile power, concrete projectile item and sound references, projectile numeric ranges, item registry collisions, bounded single-line commands, and preexisting generated outputs before mutation. It atomically creates a canonical projectile, a ranged item that uses MCreator-generated ranged behavior rather than hand-authored Java, and optional cast/impact/trail command procedures; non-discarding projectile trail commands are guarded so they do not continue after the projectile embeds in a block, with optional leading slashes normalized when commands are nested inside that guard. Generated Java and JSON outputs are semantically verified against canonical generation previews, and failure removes only the exact element instances created by that call while restoring owned localization and base-generation state.

**Parameters:**
- `wandName` (`string`, required) — CamelCase name for the new ranged wand item element
- `displayName` (`string`, optional) — human-readable item name; default `wandName`, maximum 256 characters
- `wandTexture` (`string`, required) — existing simple workspace item texture, with or without `.png`
- `projectileName` (`string`, optional) — CamelCase projectile element name; default `<wandName>Bolt`
- `creativeTab` (`string`, optional) — creative-tab datalist key; default `TOOLS`
- `rarity` (`string`, optional) — `COMMON`, `UNCOMMON`, `RARE`, or `EPIC`; default `COMMON`
- `stackSize` (`integer`, optional) — 1 to 99, default 1; durable wands must remain unstackable
- `damageCount` (`integer`, optional) — durability from 0 to 128000; zero means not damageable
- `enchantability` (`integer`, optional) — 0 to 128000, default 0
- `immuneToFire` (`boolean`, optional) — canonical fire-immunity item flag, default false
- `useAnimation` (`string`, optional) — item-use-animation datalist key; default `bow`
- `useDuration` (`integer`, optional) — positive use duration in ticks; default 20, or 72000 for charged shots; charged shots require at least 4 ticks
- `shootConstantly` (`boolean`, optional) — shoot once immediately when use starts; default true and cannot be combined with `rangedItemChargesPower`
- `rangedItemChargesPower` (`boolean`, optional) — charge the shot like a bow; default false
- `projectileDisableAmmoCheck` (`boolean`, optional) — bypass ammunition inventory checks; default true so the wand is self-contained
- `projectileItem` (`string`, optional) — concrete projectile item or item-form block reference; default `minecraft:fire_charge`
- `projectileShowParticles`, `projectileIgniteFire`, `projectileDisableGravity`, `projectileDisableDiscarding` (`boolean`, optional) — canonical projectile behavior flags
- `projectileActionSound` (`string`, optional) — sound datalist key or `minecraft:` sound ID; omitted uses `entity.arrow.shoot`, while an explicit empty string selects no sound
- `projectilePower`, `projectileDamage` (`number`, optional) — finite canonical projectile editor-range values; defaults 1 and 5
- `projectileKnockback` (`integer`, optional) — canonical projectile editor-range value; default 1
- `castCommand` (`string`, optional) — single server command run when the wand fires; omitted means no cast procedure and an explicit empty string disables it
- `impactCommand` (`string`, optional) — single server command run when the projectile hits a block or entity; default is a compact flame impact particle command, and an explicit empty string disables it
- `flyingCommand` (`string`, optional) — single server command run every projectile flying tick; default is a one-particle end-rod trail command, an explicit empty string disables it, and non-discarding projectiles receive an embedded-projectile guard

**Result fields:** `created`, `atomicRollback`, `wandElementName`, `wandRegistryName`, `wandGiveCommand`, `projectileElementName`, `projectileRegistryName`, `ranged`, `shootConstantly`, `procedures`, `procedureCount`, `projectile`, `wand`

**Verification:** **Test:** create default-style and charged durable wands, inspect canonical item/projectile JSON, generated Java/model/localization/JAR outputs, generated ranged-use hooks, charge/durability hooks, impact/trail procedure hooks, exercise texture/reference/range/command/name/generated-output collisions and late rollback cases, verify charged-duration defaults/bounds, response hook reporting, and slash-prefixed nested trail commands, probe supported and unsupported generators, build the workspace, verify guarded non-discarding projectile trails in a live server, equip the wand in-game, and record repeated right-click shots — **Result:** 44/44 core probes and 18/18 cross-generator probes passed; NeoForge 1.21.1 was supported while datapack/addon generators rejected before mutation; the direct workspace build passed; the generated item Java started ranged use and fired the custom projectile without hand-authored Java; a live RCON probe confirmed slash-prefixed trail execution for a flying non-discarding projectile and no trail placement after an embedded projectile reached `inGround=1b`; a 307.916667-second 1920x1080/60 fps real-GPU recording showed the selected wand, visible projectile trail/impact particles, and repeated RCON projectile confirmations (`/home/ubuntu/devin-evidence/projectile-ability/projectile-wand-probes.json`, `/home/ubuntu/devin-evidence/projectile-ability/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/projectile-ability/canonical-generated-jar-inspection.json`, `/home/ubuntu/devin-evidence/projectile-ability/feature-workspace-build.log`, `/home/ubuntu/devin-evidence/projectile-ability/verify-trail-guard-inworld.jsonlog`, `/home/ubuntu/devin-evidence/projectile-ability/projectile-wand-clicker.log`, `/home/ubuntu/devin-evidence/projectile-ability/verify-inworld-visual.jsonlog`)

### `mcpext_export_modrinth`

**Description:** Export the latest built mod JAR as a Modrinth-compatible `.mrpack` with validated metadata, correct Modrinth loader dependency keys/versions, Minecraft dependencies, output replacement protection, and checksums.

**Parameters:**
- `outputPath` (`string`, required) — output `.mrpack` path outside the workspace folder
- `summary` (`string`, optional) — modpack summary, at most 256 characters and no control characters
- `overwrite` (`boolean`, optional) — replace existing output; default false

**Result fields:** `exported`, `format`, `outputPath`, `sizeBytes`, `sha256`, `entryCount`, `jarName`, `jarSizeBytes`, `jarSha256`, optional `loader`, `minecraftVersion`

**Verification:** **Test:** build the compatibility workspace with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle ./gradlew build`, then export `/tmp/pr39-export-probe/mod.mrpack` — **Result:** export failed closed before a JAR existed, the built workspace exported successfully, `modrinth.index.json` contained `game=minecraft`, the requested summary, empty `files`, and `minecraft=26.3` and `neoforge=26.3.0.99` dependencies, the mod JAR appeared under `overrides/mods/`, the output SHA-256 matched, and invalid suffix/control-character/existing-output probes were rejected (`/tmp/pr39-reviewfix7-probe.log`, `/tmp/pr39-workspace-build.log`)

### `mcpext_clone_element`

**Description:** Clone a generated mod element using MCreator's canonical duplicate-element behavior, including namespaced registry renaming, registry-collision validation, localization copying, and locked-code copying with generated Java identifier and generated resource-location retargeting while preserving unrelated/vanilla identifiers.

**Parameters:**
- `sourceElementName` (`string`, required) — existing element name
- `newElementName` (`string`, required) — CamelCase clone name

**Result fields:** `cloned`, `sourceElementName`, `elementName`, `elementType`, `folderPath`, `codeLocked`

**Verification:** **Test:** clone `CompatStone` to `CloneStone` — **Result:** generated `CloneStoneBlock.java`, upstream `mod_element_definition` readback used `clone_stone`, and a locked-source clone copied a manual-code marker, retargeted its Java class/constructor identifiers and generated resource locations, preserved an unrelated vanilla `Blocks.STONE` reference, copied manual JSON edits, compiled successfully, cloned distinct regular/splash potion labels correctly, and returned `codeLocked=true`

### `mcpext_rename_element`

**Description:** Safely rename an unreferenced generated mod element by canonical clone-then-remove orchestration. Annotated references, unannotated custom serialized references, resource-location references, and locked-code references are rejected instead of being silently broken; element translations migrate to the new registry keys, and shared base files are regenerated after source removal so global generated outputs do not retain the old registry name.

**Parameters:**
- `elementName` (`string`, required) — existing element name
- `newName` (`string`, required) — new CamelCase name

**Result fields:** `renamed`, `oldElementName`, `elementName`, `elementType`, `folderPath`, `codeLocked`, `referencesChecked`

**Verification:** **Test:** rename `CloneStone` to `RenamedStone` — **Result:** the old source file was removed, `RenamedStoneBlock.java` was generated, upstream readback found only the new name, custom translations moved to the renamed registry key, shared base outputs regenerated after source removal, hidden drop/locked-code references were rejected, and the compatibility workspace was restored afterward

### `mcpext_export_element`

**Description:** Export one unlocked generated mod element as canonical MCreator generatable-element JSON. Code-locked elements are rejected because portable JSON cannot represent manual code edits.

**Parameters:**
- `elementName` (`string`, required) — element to export
- `outputPath` (`string`, required) — output `.json` path
- `overwrite` (`boolean`, optional) — replace existing output; default false

**Result fields:** `exported`, `elementName`, `elementType`, `outputPath`, `sizeBytes`, `format`, `codeLocked`

**Verification:** **Test:** export `CompatStone` — **Result:** non-empty JSON contained canonical `_fv`, `_type`, and `definition` fields with `_type=block`; existing output was rejected without `overwrite=true`; locked-code exports fail closed

### `mcpext_import_element`

**Description:** Import one canonical MCreator element JSON export into the workspace selected for MCP use. The element is deserialized through MCreator's canonical validator, normalized through its element UI pipeline, generated, and duplicate names are rejected.

**Parameters:**
- `inputPath` (`string`, required) — canonical element JSON path
- `newName` (`string`, optional) — CamelCase import name; defaults to the definition/file name

**Result fields:** `imported`, `elementName`, `elementType`, `inputPath`, `validationResults`, optional `jsonValidationNotes`

**Verification:** **Test:** import the exported `CompatStone` definition as `ImportStone` — **Result:** validation passed, `ImportStoneBlock.java` was generated, upstream readback used `import_stone`, duplicate imports and malformed JSON were rejected, and cleanup restored one compatibility element

### `mcpext_clone_elements`

**Description:** Atomically clone multiple generated mod elements using the same canonical duplicate-element behavior as `mcpext_clone_element`. Batch target names and same-type registry names are prevalidated; if execution fails, completed clones are rolled back where possible and the error reports rollback failures honestly.

**Parameters:**
- `mappings` (`array[object]`, required) — each item requires `sourceElementName` and `newElementName`

**Result fields:** `cloned`, `atomic`, `cloneCount`, and per-mapping `operations` with single-clone details

**Verification:** **Test:** clone `CompatStone` to `BatchOne` and `BatchTwo` through built-in MCP, then submit two mappings with the same `BatchInvalid` target — **Result:** positive batch returned `cloneCount=2` and both clones were readable through upstream `mod_element_definition`; duplicate-target input failed before mutation and `BatchInvalid` remained absent

### `mcpext_rename_elements`

**Description:** Atomically rename multiple unreferenced generated mod elements using canonical clone-localize-remove behavior. References are prevalidated across the batch, duplicate targets/registry collisions are rejected, and completed renames are rolled back where possible if execution fails. Chained renames into names still occupied by other batch sources are intentionally rejected. This tool is marked destructive.

**Parameters:**
- `mappings` (`array[object]`, required) — each item requires `elementName` and `newName`

**Result fields:** `renamed`, `atomic`, `renameCount`, `alreadyNamedCount`, and per-mapping `operations`

**Verification:** **Test:** rename `BatchOne`/`BatchTwo` to `BatchOneRenamed`/`BatchTwoRenamed`, then attempt to rename a `DeleteTarget` referenced by `DeleteConsumer` through an unannotated `customDrop` field — **Result:** positive batch returned `renameCount=2` with correct upstream readback; referenced rename failed before mutation and named the consumer

### `mcpext_delete_elements`

**Description:** Delete multiple mod elements after validating that no remaining workspace element references them. The checker includes upstream annotated references plus conservative serialized custom references, resource-location strings, and locked-code scans. References contained entirely inside the delete batch do not block deletion because those referencing elements are removed too. This tool is marked destructive.

**Parameters:**
- `elementNames` (`array[string]`, required) — exact element names; duplicates and missing elements are rejected before mutation

**Result fields:** `deleted`, `deleteCount`, `elementNames`, `referencesChecked`

**Verification:** **Test:** patch `DeleteConsumer` with `customDrop=CUSTOM:DeleteTarget`, attempt to delete only `DeleteTarget`, then delete both together — **Result:** single deletion failed before mutation and named `DeleteConsumer`; batch deletion returned `deleteCount=2` and both upstream readbacks reported not found

### `mcpext_search_and_replace`

**Description:** Safely search and replace text in generatable element definition string values, optionally including localization values. Unlike the legacy raw-JSON replacement, this tool uses canonical MCreator deserialization, element-UI normalization, validation, generation, and per-element rollback. It protects identity fields (`name`), XML-serialized Blockly fields, locked elements, and unsupported custom/code elements. This tool is marked destructive.

**Parameters:**
- `search` (`string`, required) — literal text or Java regex; must not be empty
- `replacement` (`string`, required) — replacement text; may be empty; regex mode supports Java `Matcher` group references such as `$1`
- `useRegex` (`boolean`, optional) — interpret `search` as a regex; default false
- `localizations` (`boolean`, optional) — also replace matches in localization values without changing localization keys; default false
- `elementNames` (`array[string]`, optional) — exact elements to scan; omit for all generatable elements
- `dryRun` (`boolean`, optional) — count/report matches without mutation; default false

**Result fields:** `success`, `dryRun`, `elementsScanned`, `elementsMatched`, `elementsChanged`, `replacementCount`, `operations`, `skippedLockedElements`, `skippedUnsupportedElements`, `protectedStringFieldsSkipped`, `localizationsEnabled`, `localizationEntriesChanged`, `localizationLanguagesChanged`, and per-element `errors`

**Verification:** **Test:** dry-run and apply `pickaxe` → `axe` on a cloned block, restore it, replace a localization value, and run regex `pick(axe)` → `$1` — **Result:** dry run matched one replacement without mutation; canonical readback changed `destroyTool` to `axe` and restored `pickaxe`; localization value changed without changing its key; regex group replacement produced valid canonical output; invalid regex replacement syntax fails closed in unit tests

---

## Workspace Management

### `createWorkspace`

**Description:** Create a new MCreator workspace and optionally open it

**Parameters:**
- `workspacePath` (`string`, required) — Folder where the workspace should be created
- `modid` (`string`, required) — Mod ID (lowercase letters, numbers, and underscores)
- `modName` (`string`, optional) — Display name (defaults to modid)
- `generator` (`string`, optional) — Generator name (default: newest NeoForge generator available in the running MCreator install)
- `packageName` (`string`, optional) — Java package (default net.mcreator.<modid>)
- `version` (`string`, optional) — Mod version (default 1.0.0)
- `author` (`string`, optional) — Author name
- `description` (`string`, optional) — Mod description
- `openWorkspace` (`string`, optional) — Open the workspace after creation (true/false, default true)

**Verification:** **Test:** `/home/ubuntu/MCreatorWorkspaces/mcp_showcase`, `modid=mcp_showcase` — **Result:** workspace created, opened, and generator setup completed
### `buildWorkspace`

**Description:** Build the current MCreator workspace

**Parameters:**
No parameters.

**Verification:** **Test:** `OK` — **Result:** completed successfully

### `getWorkspaceInfo`

**Description:** Get detailed workspace information

**Parameters:**
No parameters.

**Verification:** **Test:** `OK` — **Result:** returned workspace metadata and element count

### `getWorkspaceSettings`

**Description:** Get all workspace settings

**Parameters:**
No parameters.

**Verification:** **Test:** `OK` — **Result:** returned `modName`, `version`, `author`, `generator`, etc.

### `updateWorkspaceSettings`

**Description:** Update workspace settings

**Parameters:**
- `settings` (`object`, required) — Map of setting names to values

**Verification:** **Test:** `modid' and 'modElementsPackage` — **Result:** both fields updated (reflection for `modid`, setter for `modElementsPackage`)

### `regenerateCode`

**Description:** Regenerate code without building

**Parameters:**
No parameters.

**Verification:** **Test:** `OK` — **Result:** triggered Gradle `build` and generated Java + JSON

### `createModWithTemplate`

**Description:** Create a complete mod from a template

**Parameters:**
- `modId` (`string`, required) — Mod ID
- `modName` (`string`, required) — Mod display name
- `templateName` (`string`, required) — Template: basic_item, ore_set, armor_set, full_biome, dimension_mod, techmod_base
- `author` (`string`, optional) — Author
- `properties` (`object`, optional) —
- `version` (`string`, optional) — Version

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `compareElementVersions`

**Description:** Compare an element across two workspace backups

**Parameters:**
- `elementName` (`string`, required) — Element name
- `version1` (`string`, optional) — First version/backup name (or 'current')
- `version2` (`string`, optional) — Second version/backup name (or 'latest')

**Verification:** **Test:** `TestItem', current vs current` — **Result:** returned identical element JSON and empty diff

### `createBackup`

**Description:** Create a workspace backup (local history checkpoint)

**Parameters:**
- `backupName` (`string`, optional) — Backup name/label

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listBackups`

**Description:** List workspace backups from local history

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `restoreBackup`

**Description:** Restore the workspace to a previous backup

**Parameters:**
- `backupName` (`string`, required) — Backup name, hash, or 'latest'

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listElementFolders`

**Description:** List workspace folder tree for organizing elements

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned workspace folder tree (root `~` plus newly created `TestFolder`)

### `createElementFolder`

**Description:** Create a workspace folder for elements

**Parameters:**
- `folderName` (`string`, required) — New folder name
- `parentPath` (`string`, optional) — Parent folder path, empty for root

**Verification:** **Test:** `folderName=TestFolder` — **Result:** created `~/TestFolder` in the workspace

### `moveElementsToFolder`

**Description:** Move multiple elements to a workspace folder

**Parameters:**
- `elementNames` (`object`, required) — List of element names
- `folderPath` (`string`, required) — Target folder path, empty for root

**Verification:** **Test:** `elementNames=[TestItem, TestBlock]', 'folderPath=~/TestFolder` — **Result:** moved both elements to the folder

### `exportWorkspace`

**Description:** Export the current workspace to a shareable .zip file

**Parameters:**
- `outputPath` (`string`, required) — Output .zip file path
- `includeRunDir` (`string`, optional) — Include the run directory (true/false, default: false)

**Verification:** **Test:** `outputPath=/tmp/mcptest7_workspace.zip` — **Result:** produced shareable 814 KB workspace ZIP

### `importWorkspace`

**Description:** Import a workspace from a .zip file (extract only; open it manually or restart MCreator)

**Parameters:**
- `zipPath` (`string`, required) — Path to the workspace .zip
- `targetFolder` (`string`, optional) — Optional folder to extract to

**Verification:** **Test:** `zipPath=/tmp/mcptest7_workspace.zip', 'targetFolder=/tmp/mcptest7_imported` — **Result:** extracted workspace files; `.mcreator` present and directory structure intact

### `listRecentWorkspaces`

**Description:** List recently opened MCreator workspaces

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned `MCPTtest7` recent entry with path/version

### `openWorkspace`

**Description:** Open an MCreator workspace, or rebind the MCP server to that workspace if it is already open

**Parameters:**
- `workspacePath` (`string`, required) — Path to the workspace folder or `.mcreator` file

**Verification:** **Test:** reopening an already-open regression workspace — **Result:** returned `Rebound MCP server to already-open workspace` and did not create a duplicate MCreator window

### `listInstalledPlugins`

**Description:** List installed MCreator plugins

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned built-in plugins including `mcreator_mcp_plugin`, `generator-1.21.1`, etc.

### `listModAPIs`

**Description:** List MCreator API plugins/addons available for the current generator

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned `mcreator_link` API available for `neoforge-1.21.1`

### `enableModAPI`

**Description:** Enable an API plugin/addon for the workspace

**Parameters:**
- `apiId` (`string`, required) — API ID (e.g. geckolib)

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `disableModAPI`

**Description:** Disable an API plugin/addon for the workspace

**Parameters:**
- `apiId` (`string`, required) — API ID (e.g. geckolib)

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.


## Element Discovery & Search

### `listModElements`

**Description:** List mod elements with optional filtering

**Parameters:**
- `elementType` (`string`, required) — Filter by element type

**Verification:** **Test:** `OK` — **Result:** listed all mod elements with type/name filters

### `listModElementTypes`

**Description:** List all available element types

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `getElementProperties`

**Description:** Get all properties of a mod element as JSON

**Parameters:**
- `elementName` (`string`, required) — Name of the element

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `searchElements`

**Description:** Search mod elements by name or type

**Parameters:**
- `query` (`string`, required) — Search string

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `deleteElement`

**Description:** Delete mod element

**Parameters:**
- `elementName` (`string`, required) — Name of element to delete

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `validateElement`

**Description:** Validate a mod element for missing textures or references

**Parameters:**
- `elementName` (`string`, required) — Name of element to validate

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; custom sound validation now matches built-in behavior by resolving `CUSTOM:<sound>` against workspace sound events while preserving missing-sound errors (`/home/ubuntu/devin-evidence/sound-validation/final-validation-diagnostics.json`).

### `validateWorkspace`

**Description:** Validate the entire workspace

**Parameters:**
No parameters.

**Verification:** **Test:** `OK` — **Result:** reported invalid references from earlier test elements; new elements normalized correctly. Current custom-sound proof: valid fixture sounds pass workspace validation and `CUSTOM:definitely_missing_sound` is still reported (`/home/ubuntu/devin-evidence/sound-validation/negative-probe.json`)


## Generic Element Creation

### `createElement`

**Description:** Create a customized mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new element
- `elementType` (`string`, required) — Type of element to create
- `properties` (`object`, optional) — Element-specific customization properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.


### `createHudOverlay`

**Description:** Create a visible in-game HUD overlay with simple labels and screen images

**Parameters:**
- `elementName` (`string`, required) — Name of the new overlay element
- `text` (`string`, optional) — Convenience text for one centered HUD label
- `x` (`integer`, optional) — Label X position in MCreator's 427x240 design grid
- `y` (`integer`, optional) — Label Y position in MCreator's 427x240 design grid
- `anchor` (`string`, optional) — Anchor point such as `TOP_LEFT`, `TOP_CENTER`, `CENTER`, or `BOTTOM_RIGHT`
- `color` (`string`, optional) — Label color as `#RRGGBB`, `0xRRGGBB`, or a decimal RGB integer
- `shadow` (`boolean`, optional) — Draw the convenience label with a shadow
- `labels` (`array`, optional) — List of label objects: `text`, `x`, `y`, `anchor`, `color`, `shadow`, `center`, optional `condition`/`name`
- `images` (`array`, optional) — List of image objects: `texture`, `x`, `y`, `anchor`, `use1Xscale`, `center`, optional `condition`
- `baseTexture` (`string`, optional) — Optional fullscreen screen texture for the overlay
- `priority` (`string`, optional) — Overlay render priority (default `NORMAL`)
- `overlayTarget` (`string`, optional) — Overlay target screen (default `Ingame`)
- `displayCondition` (`string`, optional) — Optional procedure element controlling whether the whole overlay renders

**Verification:** **Test:** `elementName=VoidHud` in `/home/ubuntu/MCreatorWorkspaces/hud_showcase` with two centered labels and two `void_hud_orb` screen images — **Result:** generated `VoidHudOverlay.java`, localization entries, and a compiling mod; in-world GPU verification evidence is recorded in `TEST_RESULTS.md`

### `createInteractiveGui`

**Description:** Create an interactive container GUI with labels, images, buttons, slots, text fields, and checkboxes

**Parameters:**
- `elementName` (`string`, required) — Name of the new GUI element
- `text` (`string`, optional) — Convenience title text for one centered GUI label
- `x` / `y` (`integer`, optional) — Convenience title position in MCreator's 427x240 design grid
- `color` (`string`, optional) — Convenience title color as `#RRGGBB`, `0xRRGGBB`, or a decimal RGB integer
- `shadow` (`boolean`, optional) — Draw the convenience title with a shadow
- `width` / `height` (`integer`, optional) — Generated GUI dimensions in screen pixels (defaults 176x166)
- `inventory` (`boolean`, optional) — Use an inventory/container GUI type; defaults to true when slots are supplied
- `type` (`integer`, optional) — Advanced MCreator GUI type override (`0` without player inventory, `1` with inventory)
- `renderBgLayer` (`boolean`, optional) — Render the generated GUI background texture
- `doesPauseGame` (`boolean`, optional) — Pause single-player game while this GUI is open
- `inventoryOffsetX` / `inventoryOffsetY` (`integer`, optional) — Player inventory offsets
- `labels` (`array`, optional) — Label objects: `text`, `x`, `y`, `anchor`, `color`, `shadow`, `center`, optional `condition`/`name`
- `images` (`array`, optional) — Image objects: `texture`, `x`, `y`, `anchor`, `use1Xscale`, `center`, optional `condition`
- `buttons` (`array`, optional) — Button objects: `text`, `x`, `y`, `width`, `height`, `onClick` procedure, optional `name`/`displayCondition`
- `imageButtons` (`array`, optional) — Image-button objects: `texture`, `hoveredTexture`, `x`, `y`, `onClick` procedure, optional `name`/`displayCondition`
- `inputSlots` (`array`, optional) — Input slot objects: optional `id`, `x`, `y`, `color`, `inputLimit` item, and slot event procedure names
- `outputSlots` (`array`, optional) — Output slot objects: optional `id`, `x`, `y`, `color`, and slot event procedure names
- `textFields` (`array`, optional) — Text field objects: `name`, `x`, `y`, `width`, `height`, `placeholder`
- `checkboxes` (`array`, optional) — Checkbox objects: `text`, `x`, `y`, optional `name` and `checked` logic-procedure element name
- `onOpen` / `onTick` / `onClosed` (`string`, optional) — Procedure elements for GUI lifecycle events

**Verification:** **Test:** `elementName=VoidForgeGui` in `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase` with labels, an image, a procedure-backed button, limited input/output slots, a text field, and a checkbox — **Result:** generated a compiling container screen/menu; in-game interaction placed `guishowcase:void_crystal` in slot 0 and the button displayed `Void Forge energized!`; full evidence is recorded in `TEST_RESULTS.md`

## Typed Element Creation — Java Edition

### `createAchievement`

**Description:** Create a Advancement mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Advancement
- `properties` (`object`, optional) — Customization properties for the Advancement

**Verification:** **Test:** `elementName=McpAdvancement` — **Result:** created after adding `triggerxml` default

### `createArmor`

**Description:** Create a Armor mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Armor
- `properties` (`object`, optional) — Customization properties for the Armor

**Verification:** **Test:** `elementName=McpEmeraldArmor', 'armorTextureType=emerald` — **Result:** created and generated armor class

### `createArmortrim`

**Description:** Create a Armor trim mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Armor trim
- `properties` (`object`, optional) — Customization properties for the Armor trim

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createAttribute`

**Description:** Create a Attribute mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Attribute
- `properties` (`object`, optional) — Customization properties for the Attribute

**Verification:** **Test:** `elementName=McpAttribute` — **Result:** created `Attribute` element

### `createBannerpattern`

**Description:** Create a Banner pattern mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Banner pattern
- `properties` (`object`, optional) — Customization properties for the Banner pattern

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBiome`

**Description:** Create a Biome mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Biome
- `properties` (`object`, optional) — Customization properties for the Biome

**Verification:** **Test:** `elementName=McpBiome` — **Result:** created and loaded

### `createBlock`

**Description:** Create a Block mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Block
- `properties` (`object`, optional) — Customization properties for the Block

**Verification:** **Test:** `elementName=TopazOre', 'texture=topaz', 'hardness=3` — **Result:** created and generated block class **Test:** `elementName=AdvPropBlock', 'rotation=y_axis', 'render=cutout', 'transparencyType=CUTOUT', 'tint=Grass', 'toolClass=picka...` — **Result:** created block with `rotationMode`, `renderType`, `transparencyType`, `tintType`, `destroyTool`, and `vanillaToolTier` mapped; built successfully

### `createCommand`

**Description:** Create a Command mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Command
- `properties` (`object`, optional) — Customization properties for the Command

**Verification:** **Test:** `elementName=McpNewCommand', 'argsxml' with 'args_start` — **Result:** created and generated `Command` element; server loads

### `createDamagetype`

**Description:** Create a Damage type mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Damage type
- `properties` (`object`, optional) — Customization properties for the Damage type

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createDimension`

**Description:** Create a Dimension mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Dimension
- `properties` (`object`, optional) — Customization properties for the Dimension

**Verification:** **Test:** `VoidRealm` in `boss_showcase` — **Result:** friendly values (`worldGenType=end`, `skyType=end`, `defaultEffects=end`, `biomes=[minecraft:the_end]`) normalized correctly; aliases `fillerBlock`/`frameBlock` resolved `VoidStone` to `CUSTOM:VoidStone`; generated dimension/dimension-type JSON compiled into the mod JAR; RCON verified `forceload`, `fill`, `setblock`, and boss summon commands inside `boss_showcase:void_realm`

Additional dimension behavior:
- Missing dimension values now receive safe MCreator UI-style defaults (`Normal world gen`, plains biome, stone filler/frame, water fluid, igniter name, skylight/raid/bed defaults).
- Dimension aliases include `biomes`, `fillerBlock`, `frameBlock`, `igniter`, and `fogColor`.
- Biome references accept raw data-list names, `minecraft:`-prefixed vanilla names, `CUSTOM:` names, or workspace biome element names. Modern vanilla registry IDs are reverse-mapped to MCreator biome keys when needed (for example `minecraft:snowy_plains` -> `snowy_tundra`).
- Dimension filler/fluid/frame references that use wildcard block datalist entries are converted to the concrete subtype whose generator mapping matches the wildcard's primary block mapping, so generated terrain does not fall back to air and variant blocks keep their intended base block (for example `minecraft:quartz_block` -> `Blocks.QUARTZ_BLOCK#3`, `Blocks.STONE_SLAB` -> `Blocks.STONE_SLAB#3`).

### `createCode`

**Description:** Create a Custom element mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Custom element
- `properties` (`object`, optional) — Customization properties for the Custom element

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createEnchantment`

**Description:** Create a Enchantment mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Enchantment
- `properties` (`object`, optional) — Customization properties for the Enchantment

**Verification:** **Test:** `elementName=McpMojo` — **Result:** created and loaded

### `createFeature`

**Description:** Create a Feature mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Feature
- `properties` (`object`, optional) — Customization properties for the Feature

**Verification:** **Test:** `elementName=McpFeatureFix', 'featurexml' with 'feature_container` — **Result:** created and generated `Feature` element; code compiles

### `createFluid`

**Description:** Create a Fluid mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Fluid
- `properties` (`object`, optional) — Customization properties for the Fluid

**Verification:** **Test:** `elementName=McpOil` — **Result:** created after adding `type=water` default

### `createFunction`

**Description:** Create a Function mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Function
- `properties` (`object`, optional) — Customization properties for the Function

**Verification:** **Test:** `elementName=McpFunction` — **Result:** created and loaded

### `createGamerule`

**Description:** Create a Game rule mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Game rule
- `properties` (`object`, optional) — Customization properties for the Game rule

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createGui`

**Description:** Create a GUI mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new GUI
- `properties` (`object`, optional) — Customization properties for the GUI

**Verification:** **Test:** `elementName=TestGui', 'width=256', 'height=200', 'components' with 'label' and 'button` — **Result:** created GUI element with serialized `GUIComponent` list; code regenerated and built successfully

### `createItem`

**Description:** Create a Item mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Item
- `properties` (`object`, optional) — Customization properties for the Item

**Verification:** **Test:** `elementName=McpRuby', basic properties` — **Result:** created and loaded

### `createItemextension`

**Description:** Create a Item extension mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Item extension
- `properties` (`object`, optional) — Customization properties for the Item extension

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createKeybind`

**Description:** Create a Key binding mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Key binding
- `properties` (`object`, optional) — Customization properties for the Key binding

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createLivingentity`

**Description:** Create a Living entity mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Living entity
- `properties` (`object`, optional) — Customization properties for the Living entity

**Verification:** **Test:** `elementName=ModelMob', 'model=Default', 'texture=model_mob_texture', 'animations=[{animation:walk}]` — **Result:** `mobModelName`, `mobModelTexture`, `modelLayers`, `aixml`, and `animations` defaulted/persisted; generated renderer class compiled

### `createLoottable`

**Description:** Create a Loot table mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Loot table
- `properties` (`object`, optional) — Customization properties for the Loot table

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createOverlay`

**Description:** Create a Overlay mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Overlay
- `properties` (`object`, optional) — Customization properties for the Overlay

**Verification:** **Test:** `elementName=TestOverlay', 'components' with 'image' and 'label', 'baseTexture` — **Result:** created Overlay element; generated code compiled cleanly

### `createPainting`

**Description:** Create a Painting mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Painting
- `properties` (`object`, optional) — Customization properties for the Painting

**Verification:** **Test:** `elementName=McpPainting` — **Result:** created `Painting` element

### `createParticle`

**Description:** Create a Particle mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Particle
- `properties` (`object`, optional) — Customization properties for the Particle

**Verification:** **Test:** `elementName=VoidEmber` in `boss_showcase` — **Result:** created particle element, corrected visible scale default, and rendered a purple ember aura in the final 1080p60 GPU boss video

### `createPlant`

**Description:** Create a Plant mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Plant
- `properties` (`object`, optional) — Customization properties for the Plant

**Verification:** **Test:** `elementName=McpBerry` — **Result:** created `Plant` element with default block/plant textures

### `createPotion`

**Description:** Create a Potion item mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Potion item
- `properties` (`object`, optional) — Customization properties for the Potion item

**Verification:** **Test:** `elementName=McpPotion` — **Result:** created and loaded

### `createPotioneffect`

**Description:** Create a Potion effect mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Potion effect
- `properties` (`object`, optional) — Customization properties for the Potion effect

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createProjectile`

**Description:** Create a Projectile mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Projectile
- `properties` (`object`, optional) — Customization properties for the Projectile

**Verification:** **Test:** `elementName=VoidBolt` with `projectileItem=CUSTOM:VoidShard`, `entityModel=VoidBoltModel`, `customModelTexture=void_bolt_texture`, particle trail and lightning impact procedures — **Result:** generated compilable projectile/entity/renderer code, normalized the texture reference to `void_bolt_texture.png`, and fired the custom projectile from `VoidTyrant` in-game

### `createRecipe`

**Description:** Create a Recipe mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Recipe
- `properties` (`object`, optional) — Customization properties for the Recipe

**Verification:** **Test:** `elementName=McpRubyRecipe', 'output=mcptest8:mcp_ruby` — **Result:** created (older build had unnormalized reference; current normalization maps custom refs to `CUSTOM:McpRuby`)

### `createSpecialentity`

**Description:** Create a Special entity mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Special entity
- `properties` (`object`, optional) — Customization properties for the Special entity

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createStructure`

**Description:** Create a Structure mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Structure
- `properties` (`object`, optional) — Customization properties for the Structure

**Verification:** **Test:** `elementName=McpTower` — **Result:** created `Structure` element with `SURFACE_STRUCTURES` generation step **Test:** `elementName=McpTower', 'structureFile=/tmp/test_structure.nbt` — **Result:** NBT file copied to `src/main/resources/data/mcptest7/structure/test_structure.nbt`; `structure` field set to `test_structure`

### `createTab`

**Description:** Create a Creative tab mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Creative tab
- `properties` (`object`, optional) — Customization properties for the Creative tab

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createTool`

**Description:** Create a Tool mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Tool
- `properties` (`object`, optional) — Customization properties for the Tool

**Verification:** **Test:** `elementName=McpPickaxe', 'toolType=Pickaxe', 'material=DIAMOND` — **Result:** created and generated tool class

### `createVillagerprofession`

**Description:** Create a Villager profession mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Villager profession
- `properties` (`object`, optional) — Customization properties for the Villager profession

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createVillagertrade`

**Description:** Create a Villager trade mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Villager trade
- `properties` (`object`, optional) — Customization properties for the Villager trade

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `registerLootTable`

**Description:** Create a loot table element

**Parameters:**
- `elementName` (`string`, required) — Name of the loot table
- `properties` (`object`, optional) — Loot table properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `registerAdvancement`

**Description:** Create an advancement element

**Parameters:**
- `elementName` (`string`, required) — Name of the advancement
- `properties` (`object`, optional) — Advancement properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `registerFunction`

**Description:** Create a function element

**Parameters:**
- `elementName` (`string`, required) — Name of the function
- `properties` (`object`, optional) — Function properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createVariable`

**Description:** Create a workspace variable

**Parameters:**
- `scope` (`string`, required) — Variable scope
- `variableName` (`string`, required) — Variable name
- `variableType` (`string`, required) — Variable type
- `defaultValue` (`object`, optional) — Default value

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createProcedureAndAttach`

**Description:** Create a procedure and immediately attach it to an element event

**Parameters:**
- `elementName` (`string`, required) — Element name to attach to
- `eventType` (`string`, required) — Event field name, e.g. onRightClicked
- `procedureName` (`string`, required) — New procedure name
- `xml` (`string`, optional) — Blockly XML (optional)

**Verification:** **Test:** `VoidTyrantArrival` on `onInitialSpawn` and `VoidTyrantAura` on `onMobTickUpdate` — **Result:** procedures linked to the boss, generated dependency-correct calls, compiled, spawned lightning/minions/sound/explosion, and emitted the visible ember aura in-game

### `createTag`

**Description:** Create a data/resource tag (BLOCKS, ITEMS, ENTITIES, etc.)

**Parameters:**
- `tagName` (`string`, required) — Tag name/path (e.g. my_ores or minecraft:my_ores)
- `tagType` (`string`, required) — Tag type: BLOCKS, ITEMS, ENTITIES, FUNCTIONS, BIOMES, etc.
- `entries` (`object`, optional) —

**Verification:** **Test:** `gems', 'ITEMS', entries '[minecraft:diamond, minecraft:emerald, CUSTOM:TestItem]` — **Result:** created tag; `gems.json` generated with `mcptest7:test_item`

### `createCreativeTab`

**Description:** Create a custom creative inventory tab

**Parameters:**
- `tabName` (`string`, required) — Element/registry name for the tab
- `displayName` (`string`, optional) — Display name
- `icon` (`string`, optional) — Icon item/block reference (e.g. Items.STONE or minecraft:stone)
- `showSearch` (`object`, optional) —

**Verification:** **Test:** `RubyTab', icon 'Items.DIAMOND` — **Result:** created `Tab` element; generated `Mcptest7ModTabs.java`


## Bedrock Edition Element Aliases

### `createBeblock`

**Description:** Create a Block mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Block
- `properties` (`object`, optional) — Customization properties for the Block

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBebiome`

**Description:** Create a Biome mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Biome
- `properties` (`object`, optional) — Customization properties for the Biome

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBeentity`

**Description:** Create a Entity mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Entity
- `properties` (`object`, optional) — Customization properties for the Entity

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBeitem`

**Description:** Create a Item mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Item
- `properties` (`object`, optional) — Customization properties for the Item

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBescript`

**Description:** Create a Script mod element

**Parameters:**
- `elementName` (`string`, required) — Name of the new Script
- `properties` (`object`, optional) — Customization properties for the Script

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBedrockItem`

**Description:** Create a Bedrock item

**Parameters:**
- `elementName` (`string`, required) — Name of the Bedrock item
- `properties` (`object`, optional) — Customization properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBedrockBlock`

**Description:** Create a Bedrock block

**Parameters:**
- `elementName` (`string`, required) — Name of the Bedrock block
- `properties` (`object`, optional) — Customization properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBedrockEntity`

**Description:** Create a Bedrock entity

**Parameters:**
- `elementName` (`string`, required) — Name of the Bedrock entity
- `properties` (`object`, optional) — Customization properties

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.


## Bedrock Pack Tools

### `createBedrockTexturePack`

**Description:** Create a Bedrock texture/resource pack folder with manifest

**Parameters:**
- `description` (`string`, required) — Description
- `packName` (`string`, required) — Pack name
- `version` (`string`, required) — Version

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBedrockResourcePack`

**Description:** Create a Bedrock resource pack folder with manifest

**Parameters:**
- `description` (`string`, required) — Description
- `packName` (`string`, required) — Pack name
- `version` (`string`, required) — Version
- `properties` (`object`, optional) —

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `createBedrockBehaviorPack`

**Description:** Create a Bedrock behavior pack folder with manifest

**Parameters:**
- `description` (`string`, required) — Description
- `packName` (`string`, required) — Pack name
- `version` (`string`, required) — Version
- `properties` (`object`, optional) —

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `buildBedrockProject`

**Description:** Package Bedrock resource and behavior packs into .mcpack files

**Parameters:**
- `packName` (`string`, optional) — Pack name prefix

**Verification:** **Test:** `packName=mcp_test` — **Result:** packaged `.mcpack` files for resource and behavior packs

### `exportBedrockAddon`

**Description:** Package Bedrock resource and behavior packs into a combined .mcaddon file

**Parameters:**
- `outputPath` (`string`, optional) — Output .mcaddon file path (optional)
- `packName` (`string`, optional) — Pack name prefix (optional)

**Verification:** **Test:** `packName=mcp_test', 'outputPath=/tmp/mcp_test.mcaddon` — **Result:** produced combined `.mcaddon` containing `mcp_test_rp` resource pack and `mcp_test_bp_behavior` behavior pack

### `createBedrockBehaviorJson`

**Description:** Write a Bedrock behavior pack definition JSON file

**Parameters:**
- `elementName` (`string`, required) — Element file name
- `packName` (`string`, required) — Bedrock behavior pack name
- `elementType` (`string`, optional) — Element type: item, block, entity (default item)
- `properties` (`object`, optional) — Bedrock component/properties object

**Verification:** **Test:** `packName=mcp_bedrock', 'elementType=item', 'elementName=test_item` — **Result:** wrote valid Bedrock behavior pack JSON under the workspace


## Compound Element Workflows

### `createTextureSet`

**Description:** Create multiple textures at once with optional animation metadata

**Parameters:**
- `setName` (`string`, required) — Set name prefix
- `textureDefinitions` (`object`, required) —
- `outputFormat` (`string`, optional) — PNG or MCMeta

**Verification:** **Test:** `ruby_set' (file-based PNG + animation)` — **Result:** created block/item textures and `.mcmeta` file

### `createRecipeChain`

**Description:** Create multiple linked recipes

**Parameters:**
- `recipeName` (`string`, required) — Prefix for recipe element names
- `recipes` (`object`, required) —
- `outputFormat` (`string`, optional) — Ignored

**Verification:** **Test:** `smelt + craft chain` — **Result:** created two linked recipe elements (note: test inputs used non-existent items, so server reported recipe parse errors)

### `createModelFromDefinition`

**Description:** Generate a JSON block/item model

**Parameters:**
- `modelDefinition` (`object`, required) —
- `modelName` (`string`, required) — Model name
- `modelType` (`string`, required) — block or item

**Verification:** **Test:** `ruby_block_model' (cube_all)` — **Result:** wrote JSON model to assets

### `createSoundEvent`

**Description:** Register a new sound event

**Parameters:**
- `audioFile` (`string`, required) — Source audio file path or base64 data URI
- `category` (`string`, required) — Sound category: master, block, entity, etc.
- `soundName` (`string`, required) — Sound name
- `subtitleKey` (`string`, optional) — Subtitle localization key (optional)

**Verification:** **Test:** `mcp_beep' OGG, category 'master` — **Result:** registered sound, copied `.ogg`, generated `sounds.json`

### `createParticleEffect`

**Description:** Create a particle effect

**Parameters:**
- `particleName` (`string`, required) — Particle name
- `animationDef` (`object`, optional) —
- `physics` (`object`, optional) —
- `texture` (`string`, optional) — Texture name

**Verification:** **Test:** `SparkParticle', placeholder texture` — **Result:** created and generated particle classes


## Element Lifecycle & Editing

### `updateElementProperties`

**Description:** Update properties of an existing mod element

**Parameters:**
- `elementName` (`string`, required) — Element name
- `properties` (`object`, required) —

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `updateProcedure`

**Description:** Replace the Blockly XML of an existing procedure

**Parameters:**
- `elementName` (`string`, required) — Procedure element name
- `xml` (`string`, required) — Full Blockly XML

**Verification:** **Test:** `replace 'ProcRightClick' Blockly XML` — **Result:** XML persisted and procedure regenerated

### `deleteProcedure`

**Description:** Delete a procedure element

**Parameters:**
- `elementName` (`string`, required) — Procedure element name

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `cloneElement`

**Description:** Clone an existing mod element

**Parameters:**
- `newElementName` (`string`, required) — Name for the cloned element
- `sourceElementName` (`string`, required) — Name of the element to clone
- `properties` (`object`, optional) — Optional property overrides

**Verification:** **Test:** `sourceElementName=TestBlock', 'newElementName=ClonedBlock` — **Result:** cloned element JSON persisted

### `renameElement`

**Description:** Rename an existing mod element

**Parameters:**
- `elementName` (`string`, required) — Current element name
- `newName` (`string`, required) — New element name

**Verification:** **Test:** `elementName=ClonedBlock', 'newName=RenamedBlock` — **Result:** renamed and workspace consistent

### `moveElement`

**Description:** Move an element to a workspace folder

**Parameters:**
- `elementName` (`string`, required) — Element name
- `folderPath` (`string`, required) — Target folder path (e.g. "blocks")

**Verification:** **Test:** `elementName=RenamedBlock', 'folderPath=""` — **Result:** moved to workspace root

### `editRecipe`

**Description:** Edit an existing recipe element

**Parameters:**
- `elementName` (`string`, required) — Name of the recipe element
- `properties` (`object`, optional) — Recipe properties (recipeType, inputs, output, etc.)

**Verification:** **Test:** `McpRubyRecipe' with 'output', 'outputCount', inputs` — **Result:** recipe regenerated cleanly

### `editAdvancement`

**Description:** Edit an existing advancement element

**Parameters:**
- `elementName` (`string`, required) — Name of the advancement element
- `properties` (`object`, optional) — Advancement properties (displayName, description, triggerxml, rewards, etc.)

**Verification:** **Test:** `McpAdvance' displayName/description/rewardXP` — **Result:** updated and regenerated cleanly

### `editLootTable`

**Description:** Edit an existing loot table element

**Parameters:**
- `elementName` (`string`, required) — Name of the loot table element
- `properties` (`object`, optional) — Loot table properties (type, pools, etc.)

**Verification:** **Test:** `McpSapphireLoot' with pools/entries/item` — **Result:** entries normalized to `CUSTOM:TestItem`; regenerated cleanly

### `exportElement`

**Description:** Export a mod element as JSON to a file

**Parameters:**
- `elementName` (`string`, required) — Element name
- `outputPath` (`string`, optional) — Output JSON file path (optional)

**Verification:** **Test:** `elementName=TestItem', 'outputPath=/tmp/testitem.mcelement.json` — **Result:** exported `_fv`, `_type`, `definition` JSON; `_type` field used by import

### `importElement`

**Description:** Import a mod element from a JSON file

**Parameters:**
- `inputPath` (`string`, required) — Input JSON file path
- `newName` (`string`, optional) — Optional new element name
- `properties` (`object`, optional) — Optional property overrides

**Verification:** **Test:** `inputPath=/tmp/testitem.mcelement.json', 'newName=ImportedItemTest` — **Result:** created element `ImportedItemTest` from exported JSON

### `cloneElements`

**Description:** Clone multiple mod elements

**Parameters:**
- `mappings` (`object`, required) — Object mapping source element names to new names
- `properties` (`object`, optional) — Optional property overrides applied to all clones

**Verification:** **Test:** `mappings={TestItem:ClonedItemTest}` — **Result:** duplicated element; workspace consistent

### `renameElements`

**Description:** Rename multiple mod elements

**Parameters:**
- `mappings` (`object`, required) — Object mapping current names to new names

**Verification:** **Test:** `mappings={ClonedItemTest:RenamedItemTest}` — **Result:** renamed element; references updated

### `deleteElements`

**Description:** Delete multiple mod elements

**Parameters:**
- `elementNames` (`object`, required) — List of element names to delete

**Verification:** **Test:** `elementNames=[ImportedItemTest,RenamedItemTest]` — **Result:** deleted both elements

### `searchAndReplace`

**Description:** Search and replace text across element properties and localizations

**Parameters:**
- `replace` (`string`, required) — Replacement string
- `search` (`string`, required) — Search string or regex
- `elementNames` (`object`, optional) — Optional list of element names to limit scope
- `localizations` (`string`, optional) — Also replace in localization entries (true/false, default false)
- `useRegex` (`string`, optional) — Treat search as regex (true/false, default false)

**Verification:** **Test:** `search=OldTestName', 'replace=NewTestName', 'localizations=true` — **Result:** no matches in this workspace; tool executed


## Procedure & Event Tools

### `createProcedure`

**Description:** Legacy loose-endpoint helper that creates a Procedure mod element. Prefer built-in `mcpext_create_procedure_and_attach` or `mcpext_update_event_procedure` for canonical validation/generation in new automation.

**Parameters:**
- `elementName` (`string`, required) — Name of the new Procedure
- `properties` (`object`, optional) — Customization properties for the Procedure

**Verification:** **Test:** `elementName=ProcRightClick', valid Blockly XML` — **Result:** created; generated `ProcRightClickProcedure.class`

### `createProcedure`

**Description:** Legacy loose-endpoint helper that creates a reusable procedure with Blockly XML. Prefer built-in `mcpext_create_procedure_and_attach` or `mcpext_update_event_procedure` for canonical validation/generation in new automation.

**Parameters:**
- `elementName` (`string`, required) — Procedure name
- `xml` (`string`, optional) — Blockly XML (optional)

**Verification:** **Test:** `elementName=ProcRightClick', valid Blockly XML` — **Result:** created; generated `ProcRightClickProcedure.class`

### `getEventProcedures`

**Description:** Legacy loose-endpoint helper that lists event/procedure hooks. Prefer built-in `mcpext_get_event_procedures` in new automation.

**Parameters:**
- `elementName` (`string`, required) — Element name

**Verification:** **Test:** `elementName=EventSword` — **Result:** returned all event hooks with field types and linked XML

### `updateEventProcedure`

**Description:** Legacy loose-endpoint helper that attaches or updates an event procedure without the built-in helper's full canonical rollback/dependency preflight. Prefer built-in `mcpext_update_event_procedure` in new automation.

**Parameters:**
- `elementName` (`string`, required) — Element name
- `eventType` (`string`, required) — Event field name, e.g. onRightClicked
- `procedureName` (`string`, optional) — Procedure element name (optional)
- `xml` (`string`, optional) — Blockly XML for the procedure (optional)

**Verification:** **Test:** `EventSword.onRightClickedInAir -> ProcRightClick` — **Result:** linked; XML persisted

### `registerEventListener`

**Description:** Alias for updateEventProcedure using actionDefinition object

**Parameters:**
- `elementName` (`string`, required) — Element name
- `eventType` (`string`, required) — Event field name
- `actionDefinition` (`object`, optional) —

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listProcedureTemplates`

**Description:** Legacy loose-endpoint helper that lists procedure templates. Prefer built-in `mcpext_list_procedure_templates` in new automation.

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned 7 templates (`empty`, `give_item`, `send_message`, `execute_command`, `set_block`, `spawn_entity`, `apply_potion`) with default values **Test:** `no args` — **Result:** returned all 15 templates with default values

### `applyProcedureTemplate`

**Description:** Legacy loose-endpoint helper that creates a procedure from a named template and attaches it to an element event. Prefer built-in `mcpext_apply_procedure_template` for canonical validation/generation in new automation.

**Parameters:**
- `elementName` (`string`, required) — Element name to attach to
- `eventType` (`string`, required) — Event field name, e.g. onRightClicked
- `templateName` (`string`, required) — Template name (empty, give_item, send_message, message, execute_command, set_block, spawn_entity, apply_potion, if_then, if_else, repeat, set_variable, math_operation, kill_entity, explode, play_sound)
- `procedureName` (`string`, optional) — Optional custom procedure name
- `values` (`object`, optional) — Template values (item, message, command, entity, potion, block, amount, x, y, z)

**Verification:** **Test:** `templateName=give_item', 'elementName=TestItem', 'eventType=onRightClickedInAir', 'values={item:minecraft:emerald, amoun...` — **Result:** created and linked procedure `TestItemOnRightClickedInAirGiveItem`; generated code compiled and loaded

### `listProcedures`

**Description:** List all procedure elements and their XML size

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned `TestItemOnRightClickedInAir` and `ProcRightClick` XML lengths


## Advanced Mob AI & Code

### `createAIBehavior`

**Description:** Legacy loose-endpoint helper that creates a LivingEntity element pre-configured with AI behavior. Prefer built-in `mcpext_create_ai_behavior` for canonical typed validation/generation in new automation; this legacy tool remains for compatibility and is not registered into built-in MCP.

**Parameters:**
- `elementName` (`string`, required) — New mob element name
- `aiBase` (`string`, optional) — AI base, e.g. Zombie, Skeleton, Spider, Creeper
- `attackKnockback` (`string`, optional) — Attack knockback
- `attackStrength` (`string`, optional) — Melee attack damage
- `followRange` (`string`, optional) — Follow range
- `health` (`string`, optional) — Max health
- `mobBehaviourType` (`string`, optional) — Creature/Mob/WaterCreature/Ambient
- `mobCreatureType` (`string`, optional) — CREATURE/MONSTER/AMBIENT/WATER_CREATURE/UNDEFINED
- `model` (`string`, optional) — Model name, e.g. Default
- `movementSpeed` (`string`, optional) — Movement speed
- `ranged` (`string`, optional) — Use ranged attacks (true/false)
- `rangedAttackInterval` (`string`, optional) — Ticks between ranged attacks
- `rangedAttackItem` (`string`, optional) — Ranged attack item, e.g. minecraft:arrow
- `rangedAttackRadius` (`string`, optional) — Ranged attack radius
- `rangedItemType` (`string`, optional) — Custom projectile element name, or `Default item`
- `aiTasksXml` (`string`, optional) — Blockly AI task XML used for target and movement goals
- `texture` (`string`, optional) — Texture name

**Verification:** **Test:** `elementName=VoidTyrant` in `boss_showcase` — **Result:** boss was configured with `rangedItemType=VoidBolt`, custom target XML, compiled generated `RangedAttackGoal`/`VoidBoltEntity.shoot` code, and fired visible projectiles in GPU verification

### `addAIGoal`

**Description:** Legacy loose-endpoint helper that updates an existing LivingEntity's AI base, combat stats, and ranged settings. Prefer built-in `mcpext_update_ai_behavior` for canonical typed validation/generation in new automation; this legacy tool remains for compatibility and is not registered into built-in MCP.

**Parameters:**
- `elementName` (`string`, required) — Existing mob element name
- `aiBase` (`string`, optional) — AI base, e.g. Zombie, Skeleton, Spider
- `attackKnockback` (`string`, optional) — Attack knockback
- `attackStrength` (`string`, optional) — Melee attack damage
- `followRange` (`string`, optional) — Follow range
- `movementSpeed` (`string`, optional) — Movement speed
- `ranged` (`string`, optional) — Use ranged attacks (true/false)
- `rangedAttackInterval` (`string`, optional) — Ticks between ranged attacks
- `rangedAttackItem` (`string`, optional) — Ranged attack item
- `rangedAttackRadius` (`string`, optional) — Ranged attack radius
- `rangedItemType` (`string`, optional) — Custom projectile element name, or `Default item`
- `aiTasksXml` (`string`, optional) — Blockly AI task XML used for target and movement goals

**Verification:** **Test:** `elementName=VoidTyrant`, `ranged=true`, `rangedItemType=VoidBolt`, `rangedAttackInterval=20`, `rangedAttackRadius=18`, custom armor-stand targeting XML — **Result:** persisted ranged AI properties, regenerated `RangedAttackGoal` targeting armor stands/players, and generated `VoidBoltEntity.shoot(this, target)`

### `createCustomJava`

**Description:** Create a custom Java class (CustomElement) and write its source file

**Parameters:**
- `className` (`string`, required) — Java class name
- `code` (`string`, optional) — Full Java source code (optional; writes a stub if omitted)
- `isMixin` (`string`, optional) — Create as a Mixin in the mixin subpackage (true/false, default false)
- `packageSubPath` (`string`, optional) — Sub-package under the mod package, e.g. mixins or event

**Verification:** **Test:** `className=TestCustomCode', 'code=package net.mcptest7; public class TestCustomCode { ... }` — **Result:** created `CustomElement` and wrote root-package Java file

### `editCustomJava`

**Description:** Edit an existing custom Java source file managed by a CustomElement

**Parameters:**
- `className` (`string`, required) — Java class name
- `code` (`string`, required) — Full Java source code

**Verification:** **Test:** `className=TestCustomCode', 'code=...` — **Result:** overwrote the source file with `@EventBusSubscriber` stub

### `addMixinStub`

**Description:** Add a Mixin dependency line and generate a Mixin class stub

**Parameters:**
- `className` (`string`, required) — Mixin class name
- `targetClass` (`string`, required) — Fully-qualified target class
- `code` (`string`, optional) — Optional method body source

**Verification:** **Test:** `className=TestMixin', 'targetClass=net.minecraft.world.entity.player.Player` — **Result:** wrote Mixin stub under `mixin` subpackage


## Build-System Hooks

### `addGradleDependency`

**Description:** Add or update a Gradle dependency in build.gradle

**Parameters:**
- `configuration` (`string`, required) — Gradle configuration, e.g. implementation or modCompileOnly
- `dependency` (`string`, required) — Dependency string, e.g. com.example:lib:1.0
- `mcreatorDependency` (`string`, optional) — Set as MCreator API dependency as well (true/false, default false)

**Verification:** **Test:** `configuration=implementation', 'dependency=com.google.code.gson:gson:2.10.1` — **Result:** inserted dependency into `build.gradle`

### `editAccessTransformer`

**Description:** Append or replace access transformer entries in src/main/resources/META-INF/accesstransformer.cfg

**Parameters:**
- `entries` (`object`, required) — List of access transformer lines to add
- `replace` (`string`, optional) — Replace the entire file (true/false, default false)

**Verification:** **Test:** `entries=[public net.minecraft.world.level.block.Block f_49791_ # dropResources]` — **Result:** wrote `META-INF/accesstransformer.cfg`

### `editServerProperties`

**Description:** Read or write server.properties for runServer

**Parameters:**
- `properties` (`object`, optional) — Map of server.properties keys to values
- `replace` (`string`, optional) — Replace the entire file (true/false, default false)

**Verification:** **Test:** `properties={max-players:10, online-mode:false, spawn-monsters:true}` — **Result:** wrote `run/server.properties`


## Texture, Model & Asset Tools

### `listTexturesByType`

**Description:** List textures in the workspace

**Parameters:**
- `type` (`string`, optional) — Texture type: BLOCK, ITEM, ENTITY, etc.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `importTexture`

**Description:** Import a texture into the workspace

**Parameters:**
- `sourcePath` (`string`, required) — Source file path or base64 data URI
- `textureName` (`string`, required) — Name for the texture
- `textureType` (`string`, required) — Texture type: BLOCK, ITEM, ENTITY, etc.
- `animation` (`string`, optional) — Generate .mcmeta animation file (true/false)
- `frameTime` (`string`, optional) — Animation frame time in ticks
- `height` (`string`, optional) — Optional target height
- `width` (`string`, optional) — Optional target width

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `deleteTexture`

**Description:** Delete a texture from the workspace

**Parameters:**
- `textureName` (`string`, required) — Texture name
- `textureType` (`string`, required) — Texture type: BLOCK, ITEM, ENTITY, etc.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listModels`

**Description:** List custom models in the workspace, including generator-keyed Java model subdirectories while excluding animation resources.

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listAnimations`

**Description:** List Java model animations in the workspace, including parsed subanimation fields

**Parameters:**
No parameters.

**Verification:** Exercised in the boss showcase workspace after importing `VoidTyrantAnimations`; returned the `VOID_CHANNEL` subanimation.

### `importAnimation`

**Description:** Import and normalize a Java model animation source file into the workspace `models/animations` directory for use by living-entity animation entries

**Parameters:**
- `sourcePath` (`string`, required) — Source `.java` animation file containing `AnimationDefinition` and `AnimationChannel`
- `overwrite` (`boolean`, optional) — Replace an existing animation with the same class name; defaults to `false`

**Verification:** Imported `/tmp/VoidTyrantAnimations.java` into `/home/ubuntu/MCreatorWorkspaces/boss_showcase/models/animations/VoidTyrantAnimations.java`; generated animation source compiled into the boss mod JAR. A repeated import without `overwrite` correctly failed, while `overwrite=true` succeeded.

### `deleteAnimation`

**Description:** Delete a Java model animation from the workspace

**Parameters:**
- `animationName` (`string`, required) — Animation class/file name, with or without `.java`

**Verification:** Registered for matrix probing; deletion is not used in the final boss workspace because the animation is required by `VoidTyrant`.

### `importModel`

**Description:** Import a model into the workspace. `.java` entity models are stored under the active generator's Java model key (for example `models/mojmap-26.1.x/`) so they can be referenced by living entities.

**Parameters:**
- `modelName` (`string`, required) — Name for the model, including `.java` for Java entity models
- `sourcePath` (`string`, required) — Source file path

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `deleteModel`

**Description:** Delete a model from the workspace. `.java` entity models are resolved from the active generator's Java model key.

**Parameters:**
- `modelName` (`string`, required) — Model name, including `.java` for Java entity models

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `getAssetMetadata`

**Description:** Get metadata for an asset

**Parameters:**
- `assetName` (`string`, required) — Asset name
- `assetType` (`string`, required) — Asset type: texture, model

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `validateModel`

**Description:** Validate a model file (JSON or OBJ) and report issues

**Parameters:**
- `sourcePath` (`string`, required) — Path to .json or .obj model file

**Verification:** **Test:** `ruby_block_model.json` — **Result:** validated JSON model has textures and parent

### `convertModel`

**Description:** Convert an OBJ model to a simple Minecraft block JSON (single cuboid only)

**Parameters:**
- `modelName` (`string`, required) — Output model name (without .json)
- `sourcePath` (`string`, required) — Path to .obj file
- `texture` (`string`, optional) — Texture reference (e.g. #all or block/all)

**Verification:** **Test:** `ruby_block_model.json' -> 'block/ruby_block_model` — **Result:** no-op for already-JSON; OBJ parsing implemented

### `processTexture`

**Description:** Process a workspace texture (resize, pad, recolor, etc.)

**Parameters:**
- `operations` (`object`, required) — Operations to apply (resize, pad, recolor)
- `textureName` (`string`, required) — Texture name
- `textureType` (`string`, required) — Texture type: BLOCK, ITEM, ENTITY, etc.

**Verification:** **Test:** `test_item' resize + recolor + pad` — **Result:** produced 32x32 recolored texture in assets folder

### `generateMcmeta`

**Description:** Generate or update a .mcmeta animation file

**Parameters:**
- `textureName` (`string`, required) — Texture name
- `textureType` (`string`, required) — Texture type
- `frameTime` (`string`, optional) — Ticks per frame
- `frames` (`string`, optional) — Optional frame indices (JSON array)
- `height` (`string`, optional) — Optional frame height
- `interpolate` (`string`, optional) — Enable interpolation (true/false)
- `width` (`string`, optional) — Optional frame width

**Verification:** **Test:** `test_item' frameTime=2, interpolate` — **Result:** wrote `.mcmeta` with `animation.interpolate=true`

### `convertBlockbenchModel`

**Description:** Convert a Blockbench JSON model to a Minecraft JSON model

**Parameters:**
- `modelName` (`string`, required) — Output model name
- `sourcePath` (`string`, required) — Path to the Blockbench JSON file

**Verification:** **Test:** `/tmp/test_blockbench.json' -> 'test_converted` — **Result:** wrote Minecraft JSON block model

### `bindCustomModel`

**Description:** Bind an imported/generated JSON/OBJ/Java model to a block or item

**Parameters:**
- `elementName` (`string`, required) — Block or item element name
- `modelName` (`string`, required) — Model name (filename without extension)
- `modelType` (`string`, required) — Model type: json, obj, java
- `modelDefinition` (`object`, optional) — Optional JSON model definition object (used if sourcePath is not given)
- `sourcePath` (`string`, optional) — Optional source model file path to import
- `texture` (`string`, optional) — Optional texture name to set as the main texture

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `generateTextureFromPrompt`

**Description:** Generate a texture from a text prompt. Uses an external image URL if provided, otherwise a configured image-gen API, otherwise falls back to a placeholder.

**Parameters:**
- `prompt` (`string`, required) — Text prompt describing the desired texture
- `textureName` (`string`, required) — Output texture name
- `textureType` (`string`, required) — Texture type: BLOCK, ITEM, ENTITY, etc.
- `apiKey` (`string`, optional) — API key for the selected provider (optional; falls back to env vars)
- `apiProvider` (`string`, optional) — Image-gen API provider: url, pollinations, huggingface (default url/placeholder)
- `height` (`string`, optional) — Height in pixels (default 64)
- `imageUrl` (`string`, optional) — Direct image URL to download instead of generating (optional)
- `seed` (`string`, optional) — Seed for deterministic generation (optional)
- `uvTemplatePath` (`string`, optional) — Path to a UV template PNG to overlay/scale onto (optional)
- `width` (`string`, optional) — Width in pixels (default 64)

**Verification:** **Test:** `prompt='A glowing red crystal ore block'', 'textureName=crystal_ore', 'textureType=BLOCK', 'width=64', 'height=64` — **Result:** generated `crystal_ore.png` plus `crystal_ore.prompt.txt` sidecar in `assets/mcptest7/textures/block`


## Workspace Variables & Localization

### `listWorkspaceVariables`

**Description:** List all mod variables in the workspace

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `updateVariable`

**Description:** Update an existing workspace variable

**Parameters:**
- `variableName` (`string`, required) — Variable name
- `defaultValue` (`object`, optional) — Default value
- `scope` (`string`, optional) — Variable scope
- `variableType` (`string`, optional) — Variable type

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `deleteVariable`

**Description:** Delete a workspace variable

**Parameters:**
- `variableName` (`string`, required) — Variable name

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `getLocalizations`

**Description:** Get localization strings for a language

**Parameters:**
- `language` (`string`, optional) — Language code

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `setLocalization`

**Description:** Set a localization string

**Parameters:**
- `key` (`string`, required) — Localization key
- `language` (`string`, required) — Language code
- `value` (`string`, required) — Localized value

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `addLanguage`

**Description:** Add a new language to the workspace

**Parameters:**
- `languageCode` (`string`, required) — Language code

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.


## Tags, Creative Tabs & Generators

### `updateTag`

**Description:** Update the entries of an existing tag

**Parameters:**
- `tagName` (`string`, required) — Tag name/path
- `tagType` (`string`, required) — Tag type
- `entries` (`object`, optional) —

**Verification:** **Test:** `add 'CUSTOM:TestItem' to 'gems` — **Result:** updated; custom references normalized through `NameMapper` reverse-lookup

### `deleteTag`

**Description:** Delete a tag

**Parameters:**
- `tagName` (`string`, required) — Tag name/path
- `tagType` (`string`, required) — Tag type

**Verification:** **Test:** `gems2' / 'gems3' / 'Gems` — **Result:** deleted workspace tags and stale generated JSON files

### `listTags`

**Description:** List all tags and their entries

**Parameters:**
- `tagType` (`string`, optional) — Optional tag type filter

**Verification:** **Test:** `no args` — **Result:** returned `ruby_ores` (BLOCKS) and `gems` (ITEMS) with managed/unmanaged entry info

### `listCreativeTabs`

**Description:** List custom creative tabs and tab ordering

**Parameters:**
No parameters.

**Verification:** **Test:** `no args` — **Result:** returned tab elements and tab order

### `updateCreativeTabs`

**Description:** Set the order of mod elements inside a creative tab

**Parameters:**
- `elementNames` (`object`, required) —
- `tabName` (`string`, required) — Tab name (registry name)

**Verification:** **Test:** `RubyTab' -> '[TestItem, SapphireBlock, TestBlock]` — **Result:** items/blocks linked via `CUSTOM:RubyTab` and rendered in tab

### `switchGenerator`

**Description:** Switch the workspace generator (e.g. neoforge-1.21.1, datapack-1.21.1)

**Parameters:**
- `generatorName` (`string`, required) — Generator ID (folder name from listGenerators)

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `listGenerators`

**Description:** List installed MCreator generator plugins

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.


## Build, Export, Deploy & CI

### `buildForJavaEdition`

**Description:** Build the workspace for Java Edition

**Parameters:**
- `includeClient` (`object`, optional) — Build client artifacts
- `includeServer` (`object`, optional) — Build server artifacts

**Verification:** **Test:** `OK` — **Result:** produced `/home/ubuntu/MCreatorWorkspaces/MCPTtest7/build/libs/modid-1.0.jar` (server reached `Done!` after a manual build) **Test:** `no args` — **Result:** produced `modid-1.0.jar` **Test:** `no args` — **Result:** returned path to `modid-1.0.jar`

### `exportResourcePack`

**Description:** Export the generated resources as a resource pack

**Parameters:**
- `outputPath` (`string`, required) — Output directory path

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `exportBehaviorPack`

**Description:** Export behavior pack data

**Parameters:**
- `outputPath` (`string`, required) — Output directory path

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `deployToGameFolder`

**Description:** Deploy the mod to the Minecraft game folder

**Parameters:**
- `editionType` (`string`, required) — java or bedrock
- `gameFolderPath` (`string`, required) — Target game folder path

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `runGradleTask`

**Description:** Run an arbitrary Gradle task in the workspace

**Parameters:**
- `taskName` (`string`, required) — Gradle task name

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `exportModrinth`

**Description:** Export the built mod as a Modrinth-compatible .mrpack

**Parameters:**
- `outputPath` (`string`, required) — Output .mrpack file path
- `summary` (`string`, optional) — Optional modpack summary

**Verification:** **Test:** `output '/tmp/mcptest7.mrpack` — **Result:** produced `.mrpack` containing built JAR **Test:** `outputPath=/tmp/mcptest7.mrpack` — **Result:** produced `.mrpack` with `modrinth.index.json` and `overrides/mods/modid-1.0.jar`

### `runCIBuild`

**Description:** Run a full CI build: regenerate, build, and verify server loads

**Parameters:**
- `timeoutSeconds` (`string`, optional) — Server verification timeout (default: 180)

**Verification:** **Test:** `timeout 300s` — **Result:** regenerated code, built JAR, started server, command executed


## Testing & In-Game Verification

### `runClient`

**Description:** Start Minecraft client

**Parameters:**
No parameters.

**Verification:** Registered and exercised as part of the `MCPTtest7` workspace build/regenerate/runServer cycle; no isolated table entry recorded.

### `runServer`

**Description:** Start Minecraft server

**Parameters:**
No parameters.

**Verification:** **Test:** `via MCP tool` — **Result:** returned immediately; server log reached `Done (1.291s)!`

### `generateTestReport`

**Description:** Generate an in-game test report from client/server logs

**Parameters:**
- `logPath` (`string`, optional) — Optional path to latest.log

**Verification:** **Test:** default `run/logs/latest.log` in `boss_showcase` — **Result:** parsed latest server log, summarized errors/warnings, and detected the generator-default `modid-1.0.jar` artifact with `jarExists=true`, `jarName=modid-1.0.jar`, and `errors=0`

### `verifyServerLoads`

**Description:** Start the Minecraft server and verify it reaches Done

**Parameters:**
- `elementName` (`string`, optional) — Optional element name to search for in the log
- `timeoutSeconds` (`object`, optional) —

**Verification:** **Test:** `timeoutSeconds=120` — **Result:** server reached `Done (...)`; no `[ERROR]` lines in `latest.log` **Test:** `no args` — **Result:** server reached `Done`; `errorCount:10` from pre-existing villager POI/advancement conflicts, no datapack errors from new JSON

### `verifyClientLoads`

**Description:** Start the Minecraft client and verify it loads

**Parameters:**
- `elementName` (`string`, optional) — Optional element name to search for in the log
- `timeoutSeconds` (`object`, optional) —

**Verification:** **Test:** `timeoutSeconds=120` — **Result:** client created texture atlas; only OpenAL/SoundSystem error (headless/no audio device)

### `executeServerCommand`

**Description:** Send a command to a running Minecraft server via RCON

**Parameters:**
- `command` (`string`, required) — Command to send (without leading /)
- `rconPassword` (`string`, optional) — RCON password (default: mcp12345)
- `rconPort` (`string`, optional) — RCON port (default: 25575)
- `timeoutSeconds` (`string`, optional) — Connection timeout

**Verification:** **Test:** `say MCreatorMCP RCON works` — **Result:** RCON command sent; server logged message

### `runTestScenario`

**Description:** Run an automated in-game test scenario (server + commands + log check)

**Parameters:**
- `commands` (`object`, required) — Array of commands to execute via RCON
- `scenarioName` (`string`, required) — Scenario name
- `timeoutSeconds` (`string`, optional) — Timeout in seconds (default: 180)

**Verification:** **Test:** `phase4-logs' with 'say' command` — **Result:** server started, command executed, stopped, errors counted **Test:** `summon minecraft:cow', 'say Final in-game verification passed` — **Result:** server started, RCON connected, entity spawned, message broadcasted **Test:** `place-break-inspect': 'setblock 0 70 0 mcptest7:adv_prop_block', 'data get entity', 'setblock 0 70 0 air` — **Result:** server reached `Done`, RCON connected, custom block placed/broken, `ModelMob` summoned and Health inspected **Test:** `scenarioName=datapack_load', commands executed in custom dimension` — **Result:** server loaded with no datapack registry errors from new biome/dimension/carver/function JSON

### `verifyInWorld`

**Description:** Run an in-world verification: start a server, execute place/break/inspect commands via RCON, and optionally capture client screenshot/video evidence on the configured GPU display

**Parameters:**
- `commands` (`object`, required) — List of in-game commands to run via RCON before the client joins
- `postJoinCommands` (`object`, optional) — Optional list of in-game commands to run once the client has joined; when recording, they run just after the 10-second trimmed warmup so their effects remain inside the proof
- `includeClientScreenshot` (`string`, optional) — Also launch the client and capture a screenshot (true/false, default false)
- `joinServer` (`string`, optional) — Use QuickPlay to join the verification server automatically (true/false, default true)
- `recordVideo` (`string`, optional) — Capture 1080p60 MP4 evidence with ffmpeg after the client joins (true/false, default true)
- `recordAudio` (`string`, optional) — Record synchronized stereo PulseAudio monitor audio in the video proof; capture fails closed when no monitor source exists and validation requires a synchronized non-silent audio track (true/false, default false)
- `captureSeconds` (`string`, optional) — In-world video proof duration after the client joins, excluding the recorder's deterministic 10-second startup/chunk-upload warmup; when recording is disabled, externally orchestrated scene lifetime (default 10). When invoked through the launcher on `:5176`, the launcher forwarding timeout scales with this duration so captures of 300 seconds or more can complete.
- `videoPath` (`string`, optional) — MP4 output path (default run/logs/evidence/<scenario>_<timestamp>.mp4)
- `scenarioName` (`string`, optional) — Evidence file name prefix (default verify_in_world)
- `serverPort` (`string`, optional) — Minecraft server port (default read from server.properties)
- `outputPath` (`string`, optional) — Client screenshot output path (default /tmp/mcp_inworld_screenshot.png)
- `rconPassword` (`string`, optional) — RCON password (default: random per verification run)
- `timeoutSeconds` (`string`, optional) — Timeout in seconds (default 180)

**Verification:** **Test:** `five_minute_skill_timeout` through launcher `:5176` on display `:0` — **Result:** arena setup commands and post-join boss summon/damage commands succeeded, `clientJoinedServer=true`, launcher forwarding remained open for the full capture, and 1920x1080 60 fps MP4 evidence recorded for 302.566 seconds showing the arena, boss bar, custom Void Tyrant, particles, and minion behavior

### `verifyClientInGame`

**Description:** Launch the Minecraft client on the configured GPU display and capture screenshot/video evidence

**Parameters:**
- `commands` (`object`, optional) —
- `recordVideo` (`string`, optional) — Capture smoothness-validated 1080p60 MP4 evidence after the client loads (true/false, default true)
- `videoPath` (`string`, optional) — MP4 output path (default run/logs/evidence/verify_client_<timestamp>.mp4)
- `minimumVideoSeconds` (`string`, optional) — Minimum post-warmup video proof seconds to capture and validate (default 5). When invoked through launcher `:5176`, forwarding timeout scales with this duration plus warmup/startup/validation reserve so five-minute proofs can return results.
- `outputPath` (`string`, optional) — Screenshot output path (default /tmp/mcp_client_screenshot.png)
- `timeoutSeconds` (`string`, optional) — Timeout in seconds (default 180)

**Verification:** **Test:** GPU display `:0` with ffmpeg x11grab — **Result:** h264 1920x1080 60 fps video evidence recorded; NVENC is preferred when a real probe succeeds with deterministic zero-latency libx264 fallback. Passthrough timestamps, input queues, trimmed startup warmup, exact ffmpeg/frame-timestamp validation, and every-frame central-crop visual-motion validation using passthrough frame decoding prevent material duplicate/drop capture loss, synthetic validation frames, or frozen capture from being reported as smooth proof. Recording closes before the root-window screenshot so screenshot readback cannot stall realtime capture.


## Publishing

### `publishToModrinth`

**Description:** Publish the built mod JAR to Modrinth

**Parameters:**
- `apiToken` (`string`, required) — Modrinth personal access token
- `projectId` (`string`, required) — Modrinth project ID
- `versionNumber` (`string`, required) — Version number (e.g. 1.0.0)
- `changelog` (`string`, optional) — Changelog text
- `filePath` (`string`, optional) — Optional path to JAR file
- `gameVersions` (`object`, optional) —
- `loaders` (`object`, optional) —
- `releaseType` (`string`, optional) — release, beta, alpha (default release)
- `versionName` (`string`, optional) — Human-readable version name (defaults to versionNumber)

**Verification:** **Test:** `dummy token` — **Result:** reached Modrinth API and returned `401 unauthorized` (HTTP code captured in output)

### `publishToCurseForge`

**Description:** Publish the built mod JAR to CurseForge

**Parameters:**
- `apiToken` (`string`, required) — CurseForge API token
- `displayName` (`string`, required) — Display name for the file
- `projectId` (`string`, required) — CurseForge project ID
- `changelog` (`string`, optional) — Changelog text
- `filePath` (`string`, optional) — Optional path to JAR file
- `gameVersionIds` (`object`, optional) —
- `releaseType` (`string`, optional) — release, beta, alpha (default release)

**Verification:** **Test:** `dummy token` — **Result:** reached CurseForge API and returned `404 Not Found` (HTTP code captured in output)


## Datapack-Only Worldgen

### `createDatapackFeature`

**Description:** Write a datapack configured+placed feature JSON pair

**Parameters:**
- `featureName` (`string`, required) — Feature name
- `count` (`string`, optional) — Placement count (default 10)
- `featureType` (`string`, optional) — Feature type: ore, simple_block, block_column (default simple_block)
- `state` (`string`, optional) — Block state to place (e.g. minecraft:diamond_ore)
- `target` (`string`, optional) — Target block tag or block (e.g. minecraft:stone)

**Verification:** **Test:** `featureName="Ruby Ore Cluster"', 'featureType="ore"', 'target="minecraft:stone_ore_replaceables"', 'state="minecraft:red...` — **Result:** wrote `configured_feature/ruby_ore_cluster.json` and `placed_feature/ruby_ore_cluster.json`; server loaded without datapack registry errors **Test:** `featureName=SimplePlant', 'featureType=simple_block', 'state=minecraft:short_grass` — **Result:** wrote valid configured/placed feature pair

### `createDatapackStructure`

**Description:** Write a datapack structure set JSON for a custom structure

**Parameters:**
- `structureName` (`string`, required) — Structure name
- `biomeTag` (`string`, optional) — Biome tag to place in (e.g. minecraft:is_overworld)
- `nbtName` (`string`, optional) — NBT file name without .nbt extension
- `salt` (`string`, optional) — Placement salt (default 0)
- `separation` (`string`, optional) — Minimum distance between structures (default 10)
- `spacing` (`string`, optional) — Average distance between structures (default 20)

**Verification:** **Test:** `structureName=TestTower', 'nbtName=test_tower', 'biomeTag=minecraft:is_forest` — **Result:** wrote `mcptest7:worldgen/structure/testtower.json`, `template_pool/testtower.json`, `structure_set/testtower.json` with valid jigsaw fields; server loaded without datapack registry errors

### `createDatapackOre`

**Description:** Write a datapack configured ore + placed feature pair

**Parameters:**
- `oreName` (`string`, required) — Ore feature name
- `blockState` (`string`, optional) — Block to place (e.g. minecraft:iron_ore)
- `count` (`string`, optional) — Placement count per chunk (default 10)
- `discardChance` (`string`, optional) — Discard chance on air exposure (default 0.0)
- `heightRange` (`string`, optional) — Height range object {min,max} (default {above_bottom:0,below_top:0})
- `replaceableTag` (`string`, optional) — Replaceable block tag (default minecraft:stone_ore_replaceables)
- `veinSize` (`string`, optional) — Vein size (default 9)

**Verification:** **Test:** `oreName=TestSapphireOre', 'blockState=mcptest7:sapphire_block', 'replaceableTag=minecraft:stone_ore_replaceables` — **Result:** wrote `configured_feature/testsapphireore.json` and `placed_feature/testsapphireore.json`; server loaded cleanly

### `createDatapackBiome`

**Description:** Write a datapack biome JSON file directly into the workspace data folder

**Parameters:**
- `biomeName` (`string`, required) — Biome name
- `carvers` (`object`, optional) — Carver object or list (default overworld cave/canyon)
- `downfall` (`string`, optional) — Downfall (default 0.4)
- `features` (`object`, optional) — Feature step array (default empty steps)
- `fogColor` (`string`, optional) — Fog color decimal (default 12638463)
- `hasPrecipitation` (`string`, optional) — Has precipitation (true/false, default true)
- `skyColor` (`string`, optional) — Sky color decimal (default 7907327)
- `spawners` (`object`, optional) — Spawner map (default empty)
- `temperature` (`string`, optional) — Temperature (default 0.8)
- `waterColor` (`string`, optional) — Water color decimal (default 4159204)
- `waterFogColor` (`string`, optional) — Water fog color decimal (default 329011)

**Verification:** **Test:** `biomeName=McpTestBiome` — **Result:** wrote `worldgen/biome/mcptestbiome.json` with valid 1.21.1 biome schema

### `createDatapackDimension`

**Description:** Write a datapack dimension JSON file directly into the workspace data folder

**Parameters:**
- `dimensionName` (`string`, required) — Dimension name
- `biomeSource` (`object`, optional) — Biome source object (default fixed plains)
- `dimensionType` (`string`, optional) — Dimension type ID (default minecraft:overworld)
- `flatLayers` (`object`, optional) — Flat world layers array for flat generator
- `generatorType` (`string`, optional) — Generator type: noise, flat, debug (default noise)
- `noiseSettings` (`string`, optional) — Noise settings ID for noise generator (default minecraft:overworld)

**Verification:** **Test:** `dimensionName=mcp_test_dim', 'dimensionType=mcptest7:mcp_test_type` — **Result:** wrote `dimension/mcp_test_dim.json` with noise generator and fixed plains biome source

### `createDatapackDimensionType`

**Description:** Write a datapack dimension_type JSON file directly into the workspace data folder

**Parameters:**
- `dimensionTypeName` (`string`, required) — Dimension type name
- `ambientLight` (`string`, optional) — Ambient light (default 0.0)
- `bedWorks` (`string`, optional) — Bed works (true/false, default true)
- `coordinateScale` (`string`, optional) — Coordinate scale (default 1.0)
- `effects` (`string`, optional) — Effects dimension ID (default minecraft:overworld)
- `hasCeiling` (`string`, optional) — Has ceiling (true/false, default false)
- `hasRaids` (`string`, optional) — Has raids (true/false, default true)
- `hasSkylight` (`string`, optional) — Has skylight (true/false, default true)
- `height` (`string`, optional) — Height (default 384)
- `infiniburn` (`string`, optional) — Infiniburn tag (default #minecraft:infiniburn_overworld)
- `logicalHeight` (`string`, optional) — Logical height (default 384)
- `minY` (`string`, optional) — Minimum Y (default -64)
- `monsterSpawnLightLevel` (`object`, optional) — Monster spawn light level object or int
- `natural` (`string`, optional) — Natural (true/false, default true)
- `piglinSafe` (`string`, optional) — Piglin safe (true/false, default false)
- `respawnAnchorWorks` (`string`, optional) — Respawn anchor works (true/false, default false)
- `ultrawarm` (`string`, optional) — Ultrawarm (true/false, default false)

**Verification:** **Test:** `dimensionTypeName=mcp_test_type` — **Result:** wrote `dimension_type/mcp_test_type.json` with valid fields

### `createDatapackCarver`

**Description:** Write a datapack configured_carver JSON file directly into the workspace data folder

**Parameters:**
- `carverName` (`string`, required) — Carver name
- `carverType` (`string`, optional) — Carver type: cave, canyon, nether_cave (default cave)
- `lavaLevel` (`string`, optional) — Lava level above bottom (default 8)
- `probability` (`string`, optional) — Probability (default 0.15)
- `replaceableTag` (`string`, optional) — Replaceable block tag (default minecraft:overworld_carver_replaceables)
- `yMax` (`string`, optional) — Maximum Y absolute (default 180)
- `yMin` (`string`, optional) — Minimum Y absolute (default 10)

**Verification:** **Test:** `carverName=mcp_test_carver` — **Result:** wrote `worldgen/configured_carver/mcp_test_carver.json`; initial `replaceable` tag missing `#` and nested `y` anchors were fixed and re-tested

### `createMcfunction`

**Description:** Write a datapack .mcfunction file directly into the workspace data folder

**Parameters:**
- `commands` (`object`, required) — List of commands (without leading /)
- `functionName` (`string`, required) — Function file name without extension

**Verification:** **Test:** `functionName=test_hello', 'commands=[say Hello from MCP, give @a minecraft:dirt 1]` — **Result:** wrote `function/test_hello.mcfunction` with two commands


## Log Streaming & Build Diagnostics

### `getLatestLog`

**Description:** Tail the workspace run/logs/latest.log file

**Parameters:**
- `lines` (`string`, optional) — Number of lines to return (default 50)
- `logName` (`string`, optional) — Log name: latest, debug (default latest)

**Verification:** **Test:** `lines=20` — **Result:** returned the latest server `latest.log` tail

### `getGradleLog`

**Description:** Tail the gradle runserver log

**Parameters:**
- `lines` (`string`, optional) — Number of lines to return (default 50)

**Verification:** **Test:** `lines=50` — **Result:** returned the Gradle runserver/build log tail

### `getBuildProgress`

**Description:** Get the current Gradle console status and tail of the output

**Parameters:**
- `maxChars` (`string`, optional) — Maximum characters to return (default 4000)

**Verification:** **Test:** `maxChars=4000` — **Result:** returned `READY`/console tail after build completed

### `diagnoseBuildErrors`

**Description:** Parse build/server logs and return categorized errors with suggested fixes

**Parameters:**
- `lines` (`string`, optional) — Lines to tail (default 200)
- `logName` (`string`, optional) — Log name: latest, gradle, debug, client (default latest)

**Verification:** **Test:** `logName=latest', 'lines=200` — **Result:** parsed `latest.log`, categorized `Skipping villager profession` / advancement / tag errors and returned structured `errorCount` + suggestions

