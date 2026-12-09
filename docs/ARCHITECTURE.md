# MCreatorMCP Architecture for New Contributors

## Big picture

MCreatorMCP embeds a Model Context Protocol (MCP) server in MCreator. MCP is a JSON-RPC protocol: clients ask for `tools/list`, then invoke operations with `tools/call`. The plugin turns those calls into direct MCreator API operations.

```text
AI/editor client
  -> launcher/mcp_launcher.py on :5176 (optional cold-start proxy)
  -> plugin MCP endpoint on :5175/mcp
  -> McpServer JSON-RPC routing
  -> one of the Mcp*ToolsService implementations
  -> MCreator Workspace / ModElement / GeneratableElement APIs
  -> generator output, Gradle build, Minecraft server/client verification
```

The launcher is optional. Use it when MCreator is not already running; once the plugin is healthy it forwards ordinary MCP calls to `:5175`. Both launcher and plugin HTTP endpoints are local automation interfaces: they bind to loopback by default, omit wildcard CORS permission headers, and reject non-local browser `Origin` values so a hostile website cannot drive the unauthenticated local API through a browser.

The long-term migration direction is to register only non-duplicate extension capabilities into MCreator's built-in MCP server. The built-in bridge is active: `MCreatorMCP` listens for upstream `MCreatorMcpLoadedEvent` and registers `mcpext_extension_info`, validation/diagnostics tools, headless code regeneration, element-folder organization tools, backup/history tools, localization tools, workspace settings/mod-API tools, variable/tag/creative-tab metadata tools, application metadata tools, generator/workspace lifecycle and generator-switching tools, canonical HUD/GUI creation helpers, project/runtime configuration tools, and export packaging tools into the built-in server. Generator switching follows MCreator's canonical cleanup/setup/regeneration sequence but runs long Gradle finalization outside the single-threaded MCP executor with pollable status. Export packaging renders compatible resource-pack metadata for Java mod workspaces, validates wildcard generator-family fallbacks against sibling data-pack format ranges using direct top-level pack fields with Minecraft integer-codec numeric semantics and array-form minor bounds, and writes correct Modrinth loader dependency keys/versions. Extension tools use the `mcpext_` prefix, while legacy camelCase duplicates are not registered into built-in MCP. The per-tool baseline is generated in `docs/mcp-tool-disposition.json` and summarized in `docs/MCP_TOOL_DISPOSITION.md`.

## Core Java components

| Component | Responsibility |
|---|---|
| `MCreatorMCP` | MCreator plugin entry point. Starts/stops transports at application/workspace lifecycle events, keeps workspace-opening calls available before a workspace exists, and registers extension tools when upstream raises `MCreatorMcpLoadedEvent`. |
| `bridge/ExtensionInfoTool` | Typed read-only proof-of-bridge tool exposed as `mcpext_extension_info` through MCreator's built-in MCP endpoint. |
| `bridge/ValidateWorkspaceTool` / `bridge/ValidateElementTool` | Typed workspace and single-element validation tools exposed as `mcpext_validate_workspace` and `mcpext_validate_element`; they combine MCreator validation corrections, texture/reference reflection checks, and provenance-aware broken-reference discovery that distinguishes Blockly selector fields from literal text and detects malformed Blockly XML, so they are honestly marked as mutating rather than read-only. |
| `bridge/RegenerateCodeTool` / `bridge/BridgeWorkspaceMaintenance` | Typed destructive workspace-maintenance tool exposed as `mcpext_regenerate_code`; it adapts MCreator's canonical regeneration sequence for headless MCP use, preflights element definitions so unreadable elements fail closed before generated files are removed, regenerates base files once without imports and once with final import organization, removes managed tags only when their owners are not code-locked, avoids overwriting editor-saved definitions changed concurrently, checkpoints local history, intentionally does not start a Gradle build, and preserves API update files because no following build would re-download them. |
| `bridge/DiagnoseBuildErrorsTool` | Typed read-only log diagnostics tool exposed as `mcpext_diagnose_build_errors`; it returns categorized log errors and suggestions for the selected workspace. |
| `bridge/ListElementFoldersTool` | Typed read-only folder-tree query exposed as `mcpext_list_element_folders`. |
| `bridge/CreateElementFolderTool` / `bridge/MoveElementsToFolderTool` | Typed folder organization tools exposed as `mcpext_create_element_folder` and `mcpext_move_elements_to_folder`; moves prevalidate all element names before mutation, and mutations run on the Swing event thread. |
| `bridge/CreateBackupTool` / `bridge/ListBackupsTool` / `bridge/RestoreBackupTool` / `bridge/CompareElementVersionsTool` | Typed backup/history tools exposed as `mcpext_create_backup`, `mcpext_list_backups`, `mcpext_restore_backup`, and `mcpext_compare_element_versions`; restore follows upstream pre-revert/revert checkpoint safety flow and is marked destructive, no-change backup attempts are reported honestly, and comparison reads both workspace metadata and stored element definitions from local-history checkpoints. |
| `bridge/GetLocalizationsTool` / `bridge/AddLanguageTool` / `bridge/SetLocalizationTool` | Typed localization metadata tools exposed as `mcpext_get_localizations`, `mcpext_add_language`, and `mcpext_set_localization`; mutations run on the Swing event thread, locale creation follows MCreator's copy-from-existing-language flow, normalized input resolves legacy stored locale variants without duplicating them, and default localization writes use MCreator's canonical propagation behavior. |
| `bridge/UpdateWorkspaceSettingsTool` / `bridge/ListModAPIsTool` / `bridge/EnableModAPITool` / `bridge/DisableModAPITool` | Typed workspace settings and mod-API tools exposed as `mcpext_update_workspace_settings`, `mcpext_list_mod_apis`, `mcpext_enable_mod_api`, and `mcpext_disable_mod_api`; mutations copy workspace settings, validate typed input, reject unsafe nested package moves and code-locked refactoring states, preserve unrelated raw mod-API dependency IDs and casing, and use MCreator's canonical `WorkspaceSettingsAction.refactorWorkspace` flow, while unsupported mod ID/generator mutation is intentionally omitted. |
| `bridge/UpdateVariableTool` / `bridge/DeleteTagTool` / `bridge/ListCreativeTabsTool` / `bridge/UpdateCreativeTabOrderTool` | Workspace metadata mutation/query tools exposed as `mcpext_update_variable`, `mcpext_delete_tag`, `mcpext_list_creative_tabs`, and `mcpext_update_creative_tab_order`; variable mutation uses upstream-equivalent type/scope/initial-value validation, tag deletion delegates to canonical `Workspace.removeTagElement` so generated tag files are removed while protecting generator-managed entries, exact legacy namespace keys, and unsupported-generator state, and creative-tab ordering uses canonical `CreativeTabsOrder` semantics while requiring membership to be edited first through the canonical mod element definition editor and rejecting incomplete nonempty overrides that would hide assigned items. |
| `bridge/CreateHudOverlayTool` / `bridge/CreateInteractiveGuiTool` / `bridge/BridgeGuiCreation` | Typed canonical visual-element helpers exposed as `mcpext_create_hud_overlay` and `mcpext_create_interactive_gui`; they construct real MCreator overlay/GUI component objects, enforce typed bounds/name/texture/procedure validation including logic-returning display and checkbox procedures, reserve generated slot component names before user names, protect preexisting same-name GUI background textures from generator overwrite, resolve vanilla slot item IDs through generator registry mappings, reject blocks without item forms as slot filters, reject input filters hidden by placement procedures, validate exact custom item/block `MCItem` entries including multi-item suffixes, reject bare multi-item custom aliases instead of falling back to same-named vanilla items, serialize through MCreator's canonical generatable-element JSON validation/generation path, regenerate base files again after element code exists so imports resolve, and roll back new elements when canonical validation or generation fails. |
| `bridge/AddGradleDependencyTool` / `bridge/EditAccessTransformerTool` / `bridge/EditServerPropertiesTool` / `bridge/AddMixinStubTool` / `bridge/BridgeProjectConfiguration` | Project/runtime configuration tools exposed as `mcpext_add_gradle_dependency`, `mcpext_edit_access_transformer`, `mcpext_edit_server_properties`, and `mcpext_add_mixin_stub`; they add/update validated Maven coordinates across project dependencies blocks outside `buildscript` with comment-aware scanning, inline-block preservation, comment-prefix preservation, constraint-aware fail-closed complex-notation handling, no Groovy string injection, and no cross-configuration false duplicates; edit access transformers only inside MCreator's regeneration-safe custom ATs user block while preserving generated entries, merge/replace server properties with logical continuation handling that excludes standalone comments, secret-safe metadata, and Java-properties escaping, and create rollback-protected Mixin stubs registered through a generator-independent mixin config that follows the active generator template defaults plus the `neoforge.mods.toml` custom mixins user block. |
| `bridge/ListInstalledPluginsTool` / `bridge/ListRecentWorkspacesTool` | Application-level read-only metadata tools exposed as `mcpext_list_installed_plugins` and `mcpext_list_recent_workspaces`; unlike workspace-scoped tools they use the base MCP tool type so they do not require a selected workspace. |
| `bridge/ListGeneratorsTool` / `bridge/CreateWorkspaceTool` / `bridge/OpenWorkspaceTool` | Application-level generator metadata and workspace lifecycle tools exposed as `mcpext_list_generators`, `mcpext_create_workspace`, and `mcpext_open_workspace`; creation uses typed canonical validation and `Workspace.createWorkspace`, opening uses `MCreatorApplication.openWorkspaceInMCreator`, and results honestly report whether the opened workspace is the user-selected built-in MCP workspace instead of overriding that selection. |
| `bridge/SwitchGeneratorTool` / `bridge/GeneratorSwitchStatusTool` / `bridge/BridgeGeneratorSwitching` | Canonical generator-switching tools exposed as `mcpext_switch_generator` and `mcpext_generator_switch_status`; switching preflights target-generator API/mod-element/variable compatibility before destructive cleanup, then performs upstream-equivalent cleanup, generator replacement, workspace-base setup, direct Gradle Tooling API synchronization, cache reload, base generation, setup completion, full regeneration, and broken-reference scanning. Long post-switch setup continues on a background finalizer with synchronized pollable status so the built-in single-threaded MCP executor is not blocked indefinitely; the operation marks the Gradle console as running setup so graceful workspace-close requests are blocked, and custom access-transformer user-code entries are captured before cleanup and restored before synchronization so generator regeneration can preserve them. The read-only status tool intentionally uses the base MCP tool type so it remains callable during setup. |
| `bridge/ExportWorkspaceTool` / `bridge/ImportWorkspaceTool` | Workspace archive tools exposed as `mcpext_export_workspace` and `mcpext_import_workspace`; export saves the selected workspace and uses MCreator's canonical shareable-ZIP exclusions, while import uses upstream `ZipIO` extraction with zip-slip protection, requires exactly one workspace file, extracts only into a new/empty target, invalidates generator setup artifacts, and can optionally open the imported workspace without overriding MCP selection. |
| `bridge/CloneElementTool` / `bridge/RenameElementTool` / `bridge/ExportElementTool` / `bridge/ImportElementTool` | Canonical element lifecycle tools exposed as `mcpext_clone_element`, `mcpext_rename_element`, `mcpext_export_element`, and `mcpext_import_element`; cloning follows MCreator's duplicate-element flow including namespaced registry correction, localization copying, collision validation, and locked-code copying with atomic generated Java identifier, definition-owned registry-constant, and resource-location retargeting that preserves unrelated or vanilla identifiers; renaming rejects annotated, serialized, resource-location, and locked-code references instead of breaking them and migrates element translations; export writes canonical generatable-element JSON for unlocked elements; import deserializes through MCreator's validator plus element-UI normalization before generation. |
| `bridge/CloneElementsTool` / `bridge/RenameElementsTool` / `bridge/DeleteElementsTool` / `bridge/SearchAndReplaceTool` | Batch element lifecycle and safe text-maintenance tools exposed as `mcpext_clone_elements`, `mcpext_rename_elements`, `mcpext_delete_elements`, and `mcpext_search_and_replace`; clone/rename batches prevalidate collisions/references and roll back completed operations on failure; delete batches reject external references while allowing references contained entirely in the delete set; search-and-replace edits only generatable-definition string values through canonical UI validation/generation with per-element rollback, protects identity/XML fields and locked/custom elements, and can optionally update localization values or run as a dry-run preview. |
| `mcp/McpServer` | Minimal MCP protocol implementation: initialize handshake, `tools/list`, `tools/call`, resources, errors, and tool registry. |
| `mcp/McpHttpTransport` / `McpStdioTransport` | Network/stdio transport adapters. They deliver JSON-RPC messages but do not implement workspace behavior. |
| `MCPToolsService` | Central workspace, element, texture/model import, build, and regeneration tools. Creates the specialized service instances. |
| `McpAdvancedToolsService` | Higher-level workflows: procedures/templates, compound mod creation, particle/projectile/AI helpers, custom Java, Bedrock helpers. |
| `McpLifecycleToolsService` | Element lifecycle/editing, asset processing, bulk operations, Gradle/CI helpers, RCON, server scenarios, and `verifyInWorld`. |
| `McpPublishingAndVerificationService` | Logs, diagnostics, publishing helpers, datapack JSON helpers, and `verifyClientInGame`. |
| `McpExtraToolsService` | Tags, creative tabs, backups, generator switching, procedure files, load verification, and model conversion. |
| `McpDisplayHelper` | Isolates display/video details. Visual checks use the real Xorg/NVIDIA display selected by `MCP_DISPLAY`/`DISPLAY` (normally `:0`); Xvfb exists only as an explicit compatibility fallback. |
| `mcp/McpElementPropertyApplier` | Reflection bridge from user JSON property names/types to exact MCreator `GeneratableElement` fields and generator data-list values. |

## Terms that appear in comments and tool output

- **Workspace**: one MCreator mod project on disk and in memory.
- **Mod element**: one named object in that workspace, such as a block, dimension, procedure, entity, or projectile.
- **GeneratableElement**: the Java data object behind a mod element. MCreator generator templates consume this object.
- **Generator**: MCreator's target-specific code/data generator (for example NeoForge for a Minecraft version).
- **Generator mapping**: a mapping from MCreator data-list keys to runtime registry IDs. Some legacy keys differ from modern Minecraft names; `snowy_tundra` can map to `snowy_plains`.
- **Datalist**: MCreator's canonical list of blocks, items, biomes, sounds, etc. Wildcard entries such as `Blocks.STONE_SLAB` represent variants; `#N` entries are concrete blockstate subtypes.
- **EDT**: Swing Event Dispatch Thread. MCreator UI and some workspace operations must run there to avoid races.
- **RCON**: Minecraft server's remote console protocol. Verification uses it as the primary machine-checkable oracle for summon/place/inspect commands.
- **QuickPlay**: Minecraft client launch path that joins a server directly, used so recorded evidence shows in-world gameplay rather than menus.

## Central flows

### Create or update an element (for example a dimension)

1. `tools/call` reaches `McpServer.handleToolCall`.
2. The handler registered in `MCPToolsService` or a specialized service runs.
3. Creation happens on the Swing EDT. The service constructs `ModElement`, instantiates its `GeneratableElement`, applies safe defaults, then calls `McpElementPropertyApplier`.
4. The applier resolves aliases case-insensitively, handles special structured properties, converts values by target field type, and performs post-processing. HUD helpers such as `createHudOverlay` are converted here into ordinary MCreator `Label`/`Image` components using the 427x240 editor coordinate grid.
5. Post-processing fills generator-required defaults and normalizes generator-specific references. For dimensions, wildcard block datalist entries become the concrete subtype matching the wildcard's primary generator mapping, and modern biome IDs are reverse-mapped to legacy MCreator keys when necessary.
6. `regenerateCode`/`buildWorkspace` invokes MCreator generator templates and Gradle. Generated Java/JSON should be treated as output, not hand-edited source of truth.

### Import a Java model or animation

1. `importModel`/`importAnimation` validates the source file and class name.
2. Files are copied into workspace resource locations. Java entity models are generator-keyed (for example under `models/mojmap-26.1.x`) because MCreator supports multiple generator model formats.
3. Binding or entity properties reference the imported model. Regeneration wraps the model in the mod package/renderer code.
4. In-game verification is needed because compile success does not prove the model is visible or animated correctly.

### Run client/server verification

1. `runTestScenario` or `verifyInWorld` writes server settings, starts the workspace server process, waits for readiness, and uses RCON for commands.
2. If client evidence is requested, the client is launched on the display resolved by `McpDisplayHelper` and QuickPlay joins the verification server.
3. Video recording starts after the join when possible, so artifacts show gameplay. `captureSeconds` controls in-world recording duration; long proofs should use at least 300 seconds.
4. `diagnoseBuildErrors` and `generateTestReport` inspect logs/build output. Headless OpenAL audio errors are environmental in the GPU VM, not automatically mod defects.

## Invariants for contributors

- Do not bypass the EDT serialization around workspace/UI mutation.
- Do not hard-code modern Minecraft IDs when a generator mapping exists; use the mapping because MCreator retains legacy keys.
- Do not treat wildcard datalist blocks as concrete blocks. Convert them only where the generator requires a concrete blockstate.
- Keep secrets and generated evidence out of git.
- Add comments where they explain architecture, threading, compatibility, or non-obvious generator behavior; avoid narrating obvious Java statements.
