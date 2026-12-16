# MCreatorMCP Expanded Server — Test Results

Workspace used: `MCPTtest7` (Neoforge 1.21.1 generator, mod id `mcptest7`). `MCPTtest8` was used for earlier Phase 1 tests.

## Environment
- MCreator: bundled install `/home/ubuntu/repos/MCreator20262`
- JDK: bundled OpenJDK 25 (`/home/ubuntu/repos/MCreator20262/jdk`)
- Plugin artifact: `/home/ubuntu/repos/MCreatorMCP/build/libs/MCreatorMCP.zip`
- MCP endpoint: `http://localhost:5175/mcp`
- Health endpoint: `http://localhost:5175/health`


> **Current-state note (documentation audit, 2026-12-05; count refreshed for the mcfunction bridge):** entries in this file are historical phase records. Tool counts and display behavior in older phases reflect the implementation at that time. The current legacy endpoint exposes 184 tools and the built-in MCP bridge exposes 70 extension tools; current visual verification uses the real configured Xorg/NVIDIA display (normally `:0`) rather than routine Xvfb verification, and client evidence requirements are documented in `README.md` and `docs/ARCHITECTURE.md`. Historical results below are preserved as evidence of what was tested then, not edited retroactively.

## Tool Count
`tools/list` returned **178 tools** after Phase 9 (Phase 8 features plus `exportElement`/`importElement`, `cloneElements`/`renameElements`/`deleteElements`/`searchAndReplace`, `addGradleDependency`/`editAccessTransformer`/`editServerProperties`, real `generateTextureFromPrompt`, advanced mob AI, full Code element editing, and the expanded procedure-template library).

## Core Workspace Tools

| Tool | Result | Notes |
|------|--------|-------|
| `getWorkspaceInfo` | OK | returned workspace metadata and element count |
| `getWorkspaceSettings` | OK | returned `modName`, `version`, `author`, `generator`, etc. |
| `listModElements` | OK | listed all mod elements with type/name filters |
| `validateWorkspace` | OK | reported invalid references from earlier test elements; new elements normalized correctly |
| `regenerateCode` | OK | triggered Gradle `build` and generated Java + JSON |
| `buildWorkspace` | OK | completed successfully |
| `buildForJavaEdition` | OK | produced `/home/ubuntu/MCreatorWorkspaces/MCPTtest7/build/libs/modid-1.0.jar` (server reached `Done!` after a manual build) |

## Element Creation Tests

### Java Edition elements

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createItem` | `elementName=McpRuby`, basic properties | created and loaded |
| `createBlock` | `elementName=TopazOre`, `texture=topaz`, `hardness=3` | created and generated block class |
| `createTool` | `elementName=McpPickaxe`, `toolType=Pickaxe`, `material=DIAMOND` | created and generated tool class |
| `createArmor` | `elementName=McpEmeraldArmor`, `armorTextureType=emerald` | created and generated armor class |
| `createRecipe` | `elementName=McpRubyRecipe`, `output=mcptest8:mcp_ruby` | created (older build had unnormalized reference; current normalization maps custom refs to `CUSTOM:McpRuby`) |
| `createEnchantment` | `elementName=McpMojo` | created and loaded |
| `createPotion` | `elementName=McpPotion` | created and loaded |
| `createFluid` | `elementName=McpOil` | created after adding `type=water` default |
| `createBiome` | `elementName=McpBiome` | created and loaded |
| `createDimension` | `elementName=McpDimension` | created and loaded |
| `createAchievement` | `elementName=McpAdvancement` | created after adding `triggerxml` default |
| `createLootTable` | `elementName=McpLootTable` | created and loaded |
| `createFunction` | `elementName=McpFunction` | created and loaded |

### Property mapping verification
- `getElementProperties("TestDrops")` returned full `GeneratableElement` JSON with `customDrop: "Items.DIAMOND"` showing that `minecraft:diamond` was normalized through the `blocksitems` datalist fallback.

## Asset / Variable / Localization / Validation Tools

| Tool | Result |
|------|--------|
| `importTexture` | imported placeholder textures into correct asset folder |
| `listTexturesByType` | returned textures filtered by `BLOCK` / `ITEM` |
| `createVariable` | created workspace variables |
| `listWorkspaceVariables` | listed variables |
| `setLocalization` / `getLocalizations` / `addLanguage` | worked for English (`en_us`) and new languages |
| `validateElement` | reported issues for elements with missing textures |
| `validateWorkspace` | found 4 invalid references from pre-normalization test elements and passed cleanly for new elements |
| `exportResourcePack` | copied resources to `/tmp/mcptest8_resource_pack` |
| `deployToGameFolder` | copied `modid-1.0.jar` to `/tmp/mcptest8_deploy/mods/` |

## Known Issues / Notes
1. **Pre-existing test element references** — `SapphireOre`, `TopazOre`, `McpPickaxe`, and the first `McpRubyRecipe` (in `MCPTtest8`) were created before the item/block normalization fallback was complete. `validateWorkspace` flags them as invalid references. New elements created after the fix normalize `minecraft:diamond`, `minecraft:iron_ingot`, and custom items correctly.
2. **Block `itemTexture`** — The first block tests set `itemTexture` to the same block texture name, causing missing texture warnings in the client. This has been fixed: `applyBlockSingleTexture` no longer copies the block texture to `itemTexture`, and `applyGeneratableElementDefaults` no longer adds a placeholder `itemTexture` for blocks.
3. **Bedrock/resource-pack tools** are registered as MCP tools that write the corresponding pack JSON/manifest files into the workspace. Full Bedrock generation depends on the MCreator generator for the active workspace; the tools provide the programmatic bridge to create those assets.
4. **Recipe chains** — `createRecipeChain` validates that each recipe's output appears in the next recipe's inputs, but it does not verify that referenced items/blocks exist. Agents should create ingredient items/blocks before the chain, or use `minecraft:*` references.

## Advanced Tools & Workflow Tests (MCPTtest7)

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createProcedure` | `elementName=ProcRightClick`, valid Blockly XML | created; generated `ProcRightClickProcedure.class` |
| `updateEventProcedure` | `EventSword.onRightClickedInAir -> ProcRightClick` | linked; XML persisted |
| `getEventProcedures` | `elementName=EventSword` | returned all event hooks with field types and linked XML |
| `createTextureSet` | `ruby_set` (file-based PNG + animation) | created block/item textures and `.mcmeta` file |
| `createModelFromDefinition` | `ruby_block_model` (cube_all) | wrote JSON model to assets |
| `createRecipeChain` | smelt + craft chain | created two linked recipe elements (note: test inputs used non-existent items, so server reported recipe parse errors) |
| `createParticleEffect` | `SparkParticle`, placeholder texture | created and generated particle classes |
| `createSoundEvent` | `mcp_beep` OGG, category `master` | registered sound, copied `.ogg`, generated `sounds.json` |
| `createBedrockResourcePack` / `createBedrockBehaviorPack` | `mcp_test_rp` / `mcp_test_bp`, v1.0.0 | created folders with `manifest.json` |
| `buildBedrockProject` | `packName=mcp_test` | packaged `.mcpack` files for resource and behavior packs |
| `compareElementVersions` | `TestItem`, current vs current | returned identical element JSON and empty diff |
| `generateTestReport` | default `run/logs/latest.log` | parsed log and summarized errors/warnings |
| `runServer` | via MCP tool | returned immediately; server log reached `Done (1.291s)!` |
| `updateWorkspaceSettings` | `modid` and `modElementsPackage` | both fields updated (reflection for `modid`, setter for `modElementsPackage`) |

## In-Game Verification (MCPTtest7)
- `runClient()` launched Minecraft 1.21.1 with NeoForge 21.1.232 and loaded the mod classes.
- `runServer()` (launched both manually and via MCP tool) reached `Done (1.291s)!`.
- Server log confirmed the mod loaded; only expected recipe warnings were present from the test chain (non-existent `RubyIngot` and empty crafting slots mapped to `minecraft:air`).

## Build Artifacts
- Plugin ZIP: `/home/ubuntu/repos/MCreatorMCP/build/libs/MCreatorMCP.zip`
- Test mod JAR: `/home/ubuntu/MCreatorWorkspaces/MCPTtest7/build/libs/modid-1.0.jar`

## Phase 3 Tests — Tags, Creative Tabs, Backups, Generators, Procedures, In-Game Verification

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createTag` | `gems`, `ITEMS`, entries `[minecraft:diamond, minecraft:emerald, CUSTOM:TestItem]` | created tag; `gems.json` generated with `mcptest7:test_item` |
| `updateTag` | add `CUSTOM:TestItem` to `gems` | updated; custom references normalized through `NameMapper` reverse-lookup |
| `deleteTag` | `gems2` / `gems3` / `Gems` | deleted workspace tags and stale generated JSON files |
| `listTags` | no args | returned `ruby_ores` (BLOCKS) and `gems` (ITEMS) with managed/unmanaged entry info |
| `createCreativeTab` | `RubyTab`, icon `Items.DIAMOND` | created `Tab` element; generated `Mcptest7ModTabs.java` |
| `updateCreativeTabs` | `RubyTab` -> `[TestItem, SapphireBlock, TestBlock]` | items/blocks linked via `CUSTOM:RubyTab` and rendered in tab |
| `listCreativeTabs` | no args | returned tab elements and tab order |
| `createBackup` / `listBackups` / `restoreBackup` | partial name match | checkpoint created, listed, restored |
| `listProcedures` | no args | returned `TestItemOnRightClickedInAir` and `ProcRightClick` XML lengths |
| `updateProcedure` | replace `ProcRightClick` Blockly XML | XML persisted and procedure regenerated |
| `switchGenerator` / `listGenerators` | list only | current generator `neoforge-1.21.1`; datapack/Bedrock add-on generators listed |
| `validateModel` | `ruby_block_model.json` | validated JSON model has textures and parent |
| `convertModel` | `ruby_block_model.json` -> `block/ruby_block_model` | no-op for already-JSON; OBJ parsing implemented |
| `verifyServerLoads` | `timeoutSeconds=120` | server reached `Done (...)`; no `[ERROR]` lines in `latest.log` |
| `verifyClientLoads` | `timeoutSeconds=120` | client created texture atlas; only OpenAL/SoundSystem error (headless/no audio device) |
| `buildForJavaEdition` | no args | produced `modid-1.0.jar` |

### Phase 3 Fixes Verified
- `regenerateCode`/`buildWorkspace` now call `Generator.generateBase(true)`, iterate all `ModElement`s with `Generator.generateElement(..., true, true)`, and `runResourceSetupTasks()`.
- Custom tag references (`CUSTOM:TestItem`) now map to `<modid>:test_item` in generated tag JSON.
- Tag resource paths are lowercased by `normalizeTagName` to avoid `Invalid path in pack` warnings.
- `deleteTag` removes stale generated tag JSONs from `src/main/resources` and `build/resources/main`.
- `TabEntry` custom names keep original case (`CUSTOM:RubyTab`) so the generator registers the correct creative tab.
- `createSoundEvent` removes an existing `SoundElement` before re-adding, and uses `subtitles.<soundName>` consistently for `sounds.json` and localization.
- `verifyServerLoads` checks `[Server thread/INFO] ... Done (` and `verifyClientLoads` checks `[Render thread/INFO] ... Created: ... blocks.png-atlas` across the full tail of the log.

## Known Issues / Notes (Post-Phase 3)
1. Headless client verification reports a single OpenAL `SoundSystem` error because the VM has no audio device. This is environmental and does not affect mod functionality.
2. Old pre-normalization test elements from `MCPTtest8` (and early `MCPTtest7` elements) may still be flagged if they are loaded in a workspace; fresh elements validate cleanly.
3. `verifyServerLoads`/`verifyClientLoads` error counts may include stale `/ERROR` lines from previous runs when logs are not rotated. The status field is the reliable pass/fail signal.
4. Bedrock pack tools write manifest and element JSON files into the workspace; full Bedrock build output depends on selecting the Bedrock add-on generator and running `buildBedrockProject`.

## Phase 4 Tests — Lifecycle, Fine-Grained Editing, Asset Pipeline, In-Game Verification, CI Automation

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createCommand` | `elementName=McpNewCommand`, `argsxml` with `args_start` | created and generated `Command` element; server loads |
| `createFeature` | `elementName=McpFeatureFix`, `featurexml` with `feature_container` | created and generated `Feature` element; code compiles |
| `createStructure` | `elementName=McpTower` | created `Structure` element with `SURFACE_STRUCTURES` generation step |
| `createPlant` | `elementName=McpBerry` | created `Plant` element with default block/plant textures |
| `createProjectile` | `elementName=McpFireball` | created `Projectile` element and generated entity class |
| `createVillagerProfession` | `elementName=McpVillagerFix` | created with `Blocks.CRAFTING_TABLE` POI and default sound |
| `createVillagerTrade` | `elementName=McpVillagertrade` | created `VillagerTrade` element |
| `createPotionEffect` | `elementName=McpPotioneffect` | created with default particle/sound/color; no FreeMarker errors |
| `createAttribute` | `elementName=McpAttribute` | created `Attribute` element |
| `createKeyBinding` | `elementName=McpKeybind` | created `KeyBinding` element |
| `createDamageType` | `elementName=McpDamagetype` | created `DamageType` element |
| `createPainting` | `elementName=McpPainting` | created `Painting` element |
| `createBannerPattern` | `elementName=McpBannerpattern` | created `BannerPattern` element |
| `cloneElement` | `sourceElementName=TestBlock`, `newElementName=ClonedBlock` | cloned element JSON persisted |
| `renameElement` | `elementName=ClonedBlock`, `newName=RenamedBlock` | renamed and workspace consistent |
| `moveElement` | `elementName=RenamedBlock`, `folderPath=""` | moved to workspace root |
| `editRecipe` | `McpRubyRecipe` with `output`, `outputCount`, inputs | recipe regenerated cleanly |
| `editAdvancement` | `McpAdvance` displayName/description/rewardXP | updated and regenerated cleanly |
| `editLootTable` | `McpSapphireLoot` with pools/entries/item | entries normalized to `CUSTOM:TestItem`; regenerated cleanly |
| `processTexture` | `test_item` resize + recolor + pad | produced 32x32 recolored texture in assets folder |
| `generateMcmeta` | `test_item` frameTime=2, interpolate | wrote `.mcmeta` with `animation.interpolate=true` |
| `convertBlockbenchModel` | `/tmp/test_blockbench.json` -> `test_converted` | wrote Minecraft JSON block model |
| `executeServerCommand` | `say MCreatorMCP RCON works` | RCON command sent; server logged message |
| `runTestScenario` | `phase4-logs` with `say` command | server started, command executed, stopped, errors counted |
| `runCIBuild` | timeout 300s | regenerated code, built JAR, started server, command executed |
| `exportModrinth` | output `/tmp/mcptest7.mrpack` | produced `.mrpack` containing built JAR |
| `buildForJavaEdition` | no args | returned path to `modid-1.0.jar` |
| `generateTestReport` | default `run/logs/latest.log` | parsed latest server log, summarized errors/warnings |

### Phase 4 Fixes Verified
- `McpElementPropertyApplier` now aliases `potioneffect`/`achievement`/`villagerprofession` keys and re-applies safe defaults after `GEValidator` resets.
- `Feature` `featurexml` defaults to a valid `feature_container` block and `generationStep` is restored to `UNDERGROUND_ORES` after validation.
- `Command` `argsxml` defaults to a valid `args_start` block.
- `PotionEffect` `onAddedSound` and `particle` defaults use empty-value checks so `setDefaultMappableElement` placeholders are overridden.
- `VillagerProfession` defaults `pointOfInterest` to `Blocks.CRAFTING_TABLE` and `actionSound` to `entity.villager.work_librarian`.
- `LootTable` pool editing normalizes `name`/`item` and `rolls` into `LootTable.Pool`/`Entry` objects.
- `RConClient` was rewritten to use raw `ByteBuffer`/`InputStream`/`OutputStream` because `DataInputStream`/`DataOutputStream` caused `EOFException` with the Minecraft RCON server.
- `runTestScenario` now clears stale `latest.log`/`debug.log` files and waits for both `Done (` and `RCON running on` before connecting.
- `patchInitImports` adds wildcard imports for `block`, `item`, `potion`, `entity`, `client.particle`, `world.features`, and `potion` subpackages so generated init classes compile.

### Known Issues / Notes (Post-Phase 4)
1. The test workspace contains multiple villager professions that all point to `minecraft:crafting_table`, so the server logs `Skipping villager profession ... POI block already in use` and related tag/advancement errors. These are test-data conflicts, not code defects.
2. `runClient` still reports a single OpenAL `SoundSystem` error in the headless VM; this is environmental and expected.
3. `executeServerCommand` requires an already-running server (use `runServer` or `runTestScenario` first).

## Phase 5 Tests — GUI/Overlay/Code/Bedrock/Datapack/Publishing/Client Verification

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createGui` / `createOverlay` / `createGamerule` / `createItemextension` / `createArmortrim` / `createCode` | minimal properties | created and generated code; server loaded without FreeMarker/NullPointer errors |
| `createDatapackFeature` | `featureName="Ruby Ore Cluster"`, `featureType="ore"`, `target="minecraft:stone_ore_replaceables"`, `state="minecraft:redstone_ore"`, `count=6` | wrote `configured_feature/ruby_ore_cluster.json` and `placed_feature/ruby_ore_cluster.json`; server loaded without datapack registry errors |
| `createBedrockBehaviorJson` | `packName=mcp_bedrock`, `elementType=item`, `elementName=test_item` | wrote valid Bedrock behavior pack JSON under the workspace |
| `getLatestLog` | `lines=20` | returned the latest server `latest.log` tail |
| `getGradleLog` | `lines=50` | returned the Gradle runserver/build log tail |
| `getBuildProgress` | `maxChars=4000` | returned `READY`/console tail after build completed |
| `publishToModrinth` | dummy token | reached Modrinth API and returned `401 unauthorized` (HTTP code captured in output) |
| `publishToCurseForge` | dummy token | reached CurseForge API and returned `404 Not Found` (HTTP code captured in output) |
| `verifyClientInGame` | `timeoutSeconds=120`, `outputPath=/tmp/mcp_screenshot2.png` | launched Minecraft client under Xvfb, captured a PNG of the main menu |
| `runTestScenario` | `summon minecraft:cow`, `say Final in-game verification passed` | server started, RCON connected, entity spawned, message broadcasted |

### Phase 5 Fixes Verified
- `McpPublishingAndVerificationService` registers `getLatestLog`, `getGradleLog`, `getBuildProgress`, `publishToModrinth`, `publishToCurseForge`, `createDatapackFeature`, `createBedrockBehaviorJson`, and `verifyClientInGame`.
- `McpElementPropertyApplier` and `MCPToolsService` now alias and default `gui`, `overlay`, `gamerule`, `itemextension`, `armortrim`, and `code`/`customelement` so their generated code compiles and loads.
- `createDatapackFeature` sanitizes file names to lowercase/underscore, outputs a string `feature` reference, and adds the required `discard_chance_on_air_exposure` field for `minecraft:ore` configs.
- `publishToModrinth` sends the required `dependencies`/`featured`/`file_parts` fields and appends the HTTP response code to the tool output.
- `verifyClientInGame` uses a virtual display, waits for the title screen, and captures the in-game screenshot via `import`/xdotool.

### Phase 6 Tests — GUI/Overlay/Structure, Model/Animation, Advanced Block Properties, In-World Verification, Workspace/API Integration

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `createGui` | `elementName=TestGui`, `width=256`, `height=200`, `components` with `label` and `button` | created GUI element with serialized `GUIComponent` list; code regenerated and built successfully |
| `createOverlay` | `elementName=TestOverlay`, `components` with `image` and `label`, `baseTexture` | created Overlay element; generated code compiled cleanly |
| `createStructure` | `elementName=McpTower`, `structureFile=/tmp/test_structure.nbt` | NBT file copied to `src/main/resources/data/mcptest7/structure/test_structure.nbt`; `structure` field set to `test_structure` |
| `createLivingentity` | `elementName=ModelMob`, `model=Default`, `texture=model_mob_texture`, `animations=[{animation:walk}]` | `mobModelName`, `mobModelTexture`, `modelLayers`, `aixml`, and `animations` defaulted/persisted; generated renderer class compiled |
| `createBlock` | `elementName=AdvPropBlock`, `rotation=y_axis`, `render=cutout`, `transparencyType=CUTOUT`, `tint=Grass`, `toolClass=pickaxe`, `toolLevel=2`, `customModelName=cube_all` | created block with `rotationMode`, `renderType`, `transparencyType`, `tintType`, `destroyTool`, and `vanillaToolTier` mapped; built successfully |
| `runTestScenario` | `place-break-inspect`: `setblock 0 70 0 mcptest7:adv_prop_block`, `data get entity`, `setblock 0 70 0 air` | server reached `Done`, RCON connected, custom block placed/broken, `ModelMob` summoned and Health inspected |
| `exportWorkspace` | `outputPath=/tmp/mcptest7_workspace.zip` | produced shareable 814 KB workspace ZIP |
| `importWorkspace` | `zipPath=/tmp/mcptest7_workspace.zip`, `targetFolder=/tmp/mcptest7_imported` | extracted workspace files; `.mcreator` present and directory structure intact |
| `listRecentWorkspaces` | no args | returned `MCPTtest7` recent entry with path/version |
| `listInstalledPlugins` | no args | returned built-in plugins including `mcreator_mcp_plugin`, `generator-1.21.1`, etc. |
| `listModAPIs` | no args | returned `mcreator_link` API available for `neoforge-1.21.1` |
| `enableModAPI` / `disableModAPI` | `apiId=mcreator_link` | enabled API dependency, regenerated code, built JAR with `Loaded APIs: mcreator_link`; disabled cleanly |
| `exportModrinth` | `outputPath=/tmp/mcptest7.mrpack` | produced `.mrpack` with `modrinth.index.json` and `overrides/mods/modid-1.0.jar` |

### Phase 6 Fixes Verified
- `McpElementPropertyApplier` now parses `GUIComponent`/`Overlay` `components` and `gridSettings` through the official `GSONAdapter`, supports `Structure` NBT import via `WorkspaceFolderManager.getStructuresDir()`, and applies `LivingEntity` `mobModelName`/`mobModelTexture`/`modelLayers`/`animations` defaults including `XML_BASE` for `aixml`.
- Added Block property aliases (`rotationmode`, `rendertype`, `transparent`, `transparencytype`, `tinttype`, `custommodel`, `itemtexture`, `particle`) and string-to-int parsers for `renderType` (`solid/cutout/translucent/cutout_mipped`) and `rotationMode` (`none/y_axis/all_axis/block_y_axis/block_all_axis/log`).
- `McpLifecycleToolsService` adds workspace import/export, recent-workspace listing, installed plugin listing, and mod API enable/disable helpers.
- `GameRule` displayName and `LivingEntity` mobName/label/behaviour/creatureType/aiBase/aixml are now defaulted in `postProcess` to prevent `GEValidator` load failures.

### Phase 7 Tests — Custom Model Binding, Directional/Multi-Texture Blocks, Procedure-First Creation, Datapack-Only JSON Writers, Build-Error Diagnostics

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `bindCustomModel` (block, JSON) | `elementName=JsonModelBlock`, `modelName=test_model`, `modelType=json`, `texture=ruby_block_texture`, `modelDefinition={parent:block/cube_all,...}` | wrote `test_model.json` + `test_model.json.textures` to `models/`; bound `customModelName` and `renderType`; `regenerateCode` and `buildForJavaEdition` succeeded; server reached `Done!` |
| `createBlock` (multi-face) | `elementName=MultiFaceBlock`, `textures={top:ruby_block_texture, bottom:ruby_ore, side:ruby_block_texture}` | created block with per-face textures; `regenerateCode` / `buildForJavaEdition` succeeded; server loaded the mod |
| `createProcedureAndAttach` | `procedureName=ClickableItem_RightAir`, `elementName=ClickableItem`, `eventType=onRightClickedInAir` | created procedure and linked it to item event in one call; generated `ClickableItem_RightAirProcedure.class` and `ClickableItem_OnRightClickedInAirProcedure.class` |
| `createDatapackStructure` | `structureName=TestTower`, `nbtName=test_tower`, `biomeTag=minecraft:is_forest` | wrote `mcptest7:worldgen/structure/testtower.json`, `template_pool/testtower.json`, `structure_set/testtower.json` with valid jigsaw fields; server loaded without datapack registry errors |
| `createDatapackOre` | `oreName=TestSapphireOre`, `blockState=mcptest7:sapphire_block`, `replaceableTag=minecraft:stone_ore_replaceables` | wrote `configured_feature/testsapphireore.json` and `placed_feature/testsapphireore.json`; server loaded cleanly |
| `createDatapackFeature` | `featureName=SimplePlant`, `featureType=simple_block`, `state=minecraft:short_grass` | wrote valid configured/placed feature pair |
| `diagnoseBuildErrors` | `logName=latest`, `lines=200` | parsed `latest.log`, categorized `Skipping villager profession` / advancement / tag errors and returned structured `errorCount` + suggestions |

### Phase 7 Fixes Verified
- `McpLifecycleToolsService` registers and implements `bindCustomModel` for JSON/OBJ/Java models. For JSON it writes the companion `.json.textures` mapping file that `net.mcreator.workspace.resources.TexturedModel.getTextureMappingsForModel` requires, sets `renderType` correctly for blocks and items, and applies the model through `McpElementPropertyApplier`.
- `McpElementPropertyApplier` now defaults `Block.customModelName` to `elementName` for custom render types and `Normal` for built-in renders, initializes `Block.boundingBoxes` to a full-cube box, and adds an `Item` post-processing branch with `customModelName` and `specialInformation` defaults. `applyBlockTextureMap` now supports per-face `top`/`bottom`/`side`/`front`/`back`/`left`/`right` texture keys.
- `McpAdvancedToolsService` registers `createProcedureAndAttach`, which calls `createProcedure` and then `doUpdateEventProcedure` in one step.
- `McpPublishingAndVerificationService` registers `createDatapackStructure`, `createDatapackOre`, and `diagnoseBuildErrors`. Datapack writers use `workspace.getWorkspaceSettings().getModID()` as the namespace, generate valid jigsaw/template_pool/structure_set/placed_feature JSON, and prefix biome tags with `#`.
- `diagnoseBuildErrors` scans the selected log, categorizes FreeMarker, missing-reference, validation, missing-texture, recipe, network, and generic errors, and returns a JSON report with per-line suggestions.

### Known Issues / Notes (Post-Phase 7)
1. `executeServerCommand` still requires an RCON-enabled server; use `runTestScenario()` for automated command chains.
2. `publishToModrinth`/`publishToCurseForge` are end-to-end wired but return 401/404 when using dummy credentials; a real API token/project ID is required for actual uploads.
3. The test workspace contains overlapping villager-profession POI blocks and an advancement with a missing item, which produce non-fatal server log errors.
4. `importWorkspace` extracts the workspace `.zip` but cannot automatically open it in the running MCreator window; open the extracted `.mcreator` file manually or restart MCreator with that path.
5. Multi-workspace/no-workspace mode and safe generator migration are not exposed as tools because MCreator's active `MCreator` instance is bound to a single workspace window; these remain documented limitations.

## Phase 8 Tests — Final Expansion: Procedure Templates, Datapack-Only JSON, Bedrock Packaging, Folders, Prompt Textures, In-World Verification

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `listProcedureTemplates` | no args | returned 7 templates (`empty`, `give_item`, `send_message`, `execute_command`, `set_block`, `spawn_entity`, `apply_potion`) with default values |
| `applyProcedureTemplate` | `templateName=give_item`, `elementName=TestItem`, `eventType=onRightClickedInAir`, `values={item:minecraft:emerald, amount:3}` | created and linked procedure `TestItemOnRightClickedInAirGiveItem`; generated code compiled and loaded |
| `createDatapackBiome` | `biomeName=McpTestBiome` | wrote `worldgen/biome/mcptestbiome.json` with valid 1.21.1 biome schema |
| `createDatapackDimensionType` | `dimensionTypeName=mcp_test_type` | wrote `dimension_type/mcp_test_type.json` with valid fields |
| `createDatapackDimension` | `dimensionName=mcp_test_dim`, `dimensionType=mcptest7:mcp_test_type` | wrote `dimension/mcp_test_dim.json` with noise generator and fixed plains biome source |
| `createDatapackCarver` | `carverName=mcp_test_carver` | wrote `worldgen/configured_carver/mcp_test_carver.json`; initial `replaceable` tag missing `#` and nested `y` anchors were fixed and re-tested |
| `createMcfunction` | `functionName=test_hello`, `commands=[say Hello from MCP, give @a minecraft:dirt 1]` | wrote `function/test_hello.mcfunction` with two commands |
| `exportBedrockAddon` | `packName=mcp_test`, `outputPath=/tmp/mcp_test.mcaddon` | produced combined `.mcaddon` containing `mcp_test_rp` resource pack and `mcp_test_bp_behavior` behavior pack |
| `listElementFolders` | no args | returned workspace folder tree (root `~` plus newly created `TestFolder`) |
| `createElementFolder` | `folderName=TestFolder` | created `~/TestFolder` in the workspace |
| `moveElementsToFolder` | `elementNames=[TestItem, TestBlock]`, `folderPath=~/TestFolder` | moved both elements to the folder |
| `generateTextureFromPrompt` | `prompt='A glowing red crystal ore block'`, `textureName=crystal_ore`, `textureType=BLOCK`, `width=64`, `height=64` | generated `crystal_ore.png` plus `crystal_ore.prompt.txt` sidecar in `assets/mcptest7/textures/block` |
| `verifyInWorld` | `commands=[setblock 0 70 0 mcptest7:test_block keep, data get block 0 70 0, setblock 0 70 0 minecraft:air, summon mcptest7:model_mob 0 70 0, data get entity @e[type=mcptest7:model_mob,limit=1] Health]`, `includeClientScreenshot=false` | server reached `Done`, RCON connected, custom block placed/broken, `ModelMob` summoned and `Health: 20.0f` returned |
| `regenerateCode` / `buildForJavaEdition` | no args | regenerated 53 elements and produced `modid-1.0.jar` (148 KB); `./gradlew build` from workspace succeeded |
| `runTestScenario` | `scenarioName=datapack_load`, commands executed in custom dimension | server loaded with no datapack registry errors from new biome/dimension/carver/function JSON |

### Phase 8 Fixes Verified
- `McpAdvancedToolsService` registers `listProcedureTemplates` and `applyProcedureTemplate`, which build common Blockly XML patterns (`entity_add_item`, `entity_send_chat`, `execute_command`, `block_add`, `spawn_entity`, `entity_add_potion`) and attach them via `doUpdateEventProcedure`.
- `McpPublishingAndVerificationService` registers `createDatapackBiome`, `createDatapackDimension`, `createDatapackDimensionType`, `createDatapackCarver`, and `createMcfunction`. Datapack writers use the workspace `modID` as namespace and produce valid 1.21.1 JSON; the carver writer prefixes block tags with `#` and emits separate `max_inclusive`/`min_inclusive` vertical anchors.
- `McpAdvancedToolsService` registers `exportBedrockAddon`, which copies resource/behavior pack folders into a temporary directory and zips them into a single `.mcaddon`.
- `McpLifecycleToolsService` registers `listElementFolders`, `createElementFolder`, and `moveElementsToFolder` using `FolderElement` and `ModElement.setParentFolder` inside the Swing event thread.
- `McpLifecycleToolsService` registers `generateTextureFromPrompt`, which renders a color-hash background, a pixel noise pattern, and the prompt text onto a placeholder PNG and writes a `.prompt.txt` sidecar.
- `McpLifecycleToolsService` registers `verifyInWorld`, which starts a server via `gradlew runServer`, waits for `RCON running on`, runs commands through the existing `RConClient`, and optionally launches the client under Xvfb for a screenshot.

### Known Issues / Notes (Post-Phase 8)
1. The test workspace still contains overlapping villager-profession POI blocks and a missing advancement item, which produce non-fatal server log errors.
2. `verifyInWorld` with `includeClientScreenshot=true` depends on a headless virtual display and may not complete world loading in a GUI-less VM; the server-side place/break/inspect commands are the reliable verification path.
3. `generateTextureFromPrompt` produces a placeholder image; for production-quality textures an external image-generation service or manually supplied texture is still needed.

## Phase 9 Tests — Element Export/Import, Bulk Operations, Advanced Mob AI, Custom Java, Build Hooks, Real Texture Generation, Expanded Procedure Templates

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `exportElement` | `elementName=TestItem`, `outputPath=/tmp/testitem.mcelement.json` | exported `_fv`, `_type`, `definition` JSON; `_type` field used by import |
| `importElement` | `inputPath=/tmp/testitem.mcelement.json`, `newName=ImportedItemTest` | created element `ImportedItemTest` from exported JSON |
| `cloneElements` | `mappings={TestItem:ClonedItemTest}` | duplicated element; workspace consistent |
| `renameElements` | `mappings={ClonedItemTest:RenamedItemTest}` | renamed element; references updated |
| `deleteElements` | `elementNames=[ImportedItemTest,RenamedItemTest]` | deleted both elements |
| `searchAndReplace` | `search=OldTestName`, `replace=NewTestName`, `localizations=true` | no matches in this workspace; tool executed |
| `createAIBehavior` | `elementName=AIZombieMob`, `aiBase=Zombie`, `mobBehaviourType=Mob`, `mobCreatureType=MONSTER`, `health=20`, `attackStrength=5`, `attackKnockback=1.0`, `movementSpeed=0.25`, `followRange=32`, `texture=model_mob_texture`, `model=Default` | created hostile `LivingEntity` with AI settings |
| `addAIGoal` | `elementName=ModelMob`, `aiBase=Skeleton`, `ranged=true`, `rangedAttackItem=minecraft:arrow`, `rangedAttackInterval=20`, `rangedAttackRadius=16` | updated existing mob to ranged Skeleton AI |
| `createCustomJava` | `className=TestCustomCode`, `code=package net.mcptest7; public class TestCustomCode { ... }` | created `CustomElement` and wrote root-package Java file |
| `editCustomJava` | `className=TestCustomCode`, `code=...` | overwrote the source file with `@EventBusSubscriber` stub |
| `addMixinStub` | `className=TestMixin`, `targetClass=net.minecraft.world.entity.player.Player` | wrote Mixin stub under `mixin` subpackage |
| `addGradleDependency` | `configuration=implementation`, `dependency=com.google.code.gson:gson:2.10.1` | inserted dependency into `build.gradle` |
| `editAccessTransformer` | `entries=[public net.minecraft.world.level.block.Block f_49791_ # dropResources]` | wrote `META-INF/accesstransformer.cfg` |
| `editServerProperties` | `properties={max-players:10, online-mode:false, spawn-monsters:true}` | wrote `run/server.properties` |
| `generateTextureFromPrompt` (fallback) | `prompt='A blue sapphire ore block'`, `textureName=sapphire_prompt`, `textureType=BLOCK`, `width=32`, `height=32` | generated fallback PNG at `assets/mcptest7/textures/block/sapphire_prompt.png` |
| `generateTextureFromPrompt` (Pollinations) | `prompt='pixel art red crystal ore block on dark stone'`, `textureName=crystal_pollinations`, `textureType=BLOCK`, `width=64`, `height=64`, `apiProvider=pollinations`, `seed=42` | generated real texture from Pollinations API |
| `applyProcedureTemplate` (`if_then`) | `elementName=TestItem`, `eventType=onRightClickedInAir`, `values={condition:true, actionCommand:'say if fired'}` | created and linked procedure `TestItemOnRightClickedInAirIfThen` |
| `applyProcedureTemplate` (`repeat`) | `elementName=TestBlock`, `eventType=onBlockAdded`, `values={times:3, command:'say loop'}` | created and linked procedure `TestBlockOnBlockAddedRepeat` |
| `listProcedureTemplates` | no args | returned all 15 templates with default values |
| `regenerateCode` / `buildForJavaEdition` | no args | regenerated 57+ elements; `./gradlew build` succeeded with new custom Java, Mixin, AI mob, and added dependency |
| `verifyServerLoads` | no args | server reached `Done`; `errorCount:10` from pre-existing villager POI/advancement conflicts, no datapack errors from new JSON |

### Phase 9 Fixes Verified
- `McpLifecycleToolsService` registers `exportElement`, `importElement`, `cloneElements`, `renameElements`, `deleteElements`, `searchAndReplace`, `addGradleDependency`, `editAccessTransformer`, `editServerProperties`, and the updated `generateTextureFromPrompt`.
- `exportElement` serializes a `GeneratableElement` through `ModElementManager.generatableElementToJSON`.
- `importElement` derives the element type from `properties.type`, the `_type` JSON field, or the `type` field, then uses `ModElementManager.fromJSONtoGeneratableElementOrNull` and stores a new `ModElement`.
- `cloneElements`/`renameElements`/`deleteElements` reuse the existing per-element lifecycle logic and collect per-element error messages.
- `searchAndReplace` serializes each `GeneratableElement` to JSON, performs literal or regex replacement, deserializes back, and optionally updates localization strings in `workspace.getLanguageMap()`.
- `addGradleDependency` inserts a quoted dependency line into `build.gradle` and optionally adds the group to MCreator API dependencies.
- `editAccessTransformer` deduplicates and writes access-transformer lines.
- `editServerProperties` reads or writes `run/server.properties`.
- `generateTextureFromPrompt` tries `imageUrl` first, then `apiProvider=pollinations` (free `https://image.pollinations.ai/prompt/{prompt}`) or `huggingface` (`FLUX.1-schnell` with `Authorization: Bearer`), resizes the image to the requested dimensions, and optionally overlays a UV template at 50% alpha. If all sources fail it falls back to a deterministic placeholder.
- `McpAdvancedToolsService` registers `createAIBehavior`, `addAIGoal`, `createCustomJava`, `editCustomJava`, `addMixinStub`, and expands `listProcedureTemplates`/`applyProcedureTemplate` with `if_then`, `if_else`, `repeat`, `set_variable`, `math_operation`, `message`, `kill_entity`, `explode`, and `play_sound`.
- `createAIBehavior` and `addAIGoal` map string/int/bool parameters to `LivingEntity` fields (`aiBase`, `mobBehaviourType`, `mobCreatureType`, `health`, `attackStrength`, `attackKnockback`, `movementSpeed`, `followRange`, `ranged`, `rangedAttackItem`, etc.).
- `createCustomJava` creates a `code` (`CustomElement`) mod element and writes/overwrites the root-package Java source; `packageSubPath` can be used for additional non-element utility classes.
- `editCustomJava` searches the `src/main/java` tree for the class and overwrites it.
- `addMixinStub` writes a Mixin class under `mixin` with `@Mixin(target)`, `@Inject`, and optional custom method body.

### Tool Count
`tools/list` returned **178 tools** after Phase 9. After the workspace-opening additions it returns **178 tools**. The standalone `launcher/mcp_launcher.py` adds 5 launcher-only tools (`launchMCreator`, `openMCreator`, `listMCreatorInstallations`, `getMCreatorStatus`, `stopMCreator`) on top of the plugin's tools.

### Known Issues / Notes (Post-Phase 9)
1. The test workspace still contains overlapping villager-profession POI blocks and a missing advancement item, which produce non-fatal server log errors; these are unchanged from previous phases.
2. `generateTextureFromPrompt` can call external image APIs; Pollinations is used as the no-API-key default and HuggingFace FLUX.1-schnell is supported when an `apiKey` is provided.
3. `verifyInWorld`/`verifyServerLoads` error counts may include stale `ERROR` lines from previous server runs; the `status` field and absence of datapack/registry errors are the reliable pass/fail signals.
## Workspace Opening (Cold-Start / No-Workspace) Tests

| Tool | Payload (summary) | Result |
|------|-------------------|--------|
| `listRecentWorkspaces` (no workspace loaded) | no args | returned recent `MCPTtest7` and `MCPTtest8` entries |
| `openWorkspace` (from no-workspace selector) | `workspacePath=/home/ubuntu/MCreatorWorkspaces/MCPTtest7` | opened `MCPTtest7` in a new MCreator window; MCP server re-registered full 178 tools |
| `getWorkspaceInfo` after open | no args | returned `MCP Test Mod 7` metadata and 67 elements |
| `regenerateCode` after open | no args | regenerated code successfully |
| `buildWorkspace` after open | no args | produced `modid-1.0.jar` successfully |
| `openWorkspace` (from loaded workspace) | `workspacePath=/home/ubuntu/MCreatorWorkspaces/MCPTtest8` | switched to `MCP Test Mod 8` (34 elements); tools remained available and `getWorkspaceInfo` returned new workspace |

### Notes
- The MCP server now starts when MCreator launches, even before a workspace is chosen.
- While no workspace is loaded, only `openWorkspace` and `listRecentWorkspaces` are exposed.
- Opening a workspace triggers `MCreatorLoadedEvent` and the full 178-tool set is registered automatically.
- If a workspace is already loaded, `openWorkspace` opens the new workspace in an additional MCreator window; the MCP server follows the most recently loaded window.

## Standalone MCP Launcher Tests

| Tool / Step | Payload | Result |
|-------------|---------|--------|
| Start `launcher/mcp_launcher.py` | `python3 launcher/mcp_launcher.py` | MCP HTTP server up on `http://localhost:5176/mcp` |
| `health` (no MCreator) | GET `/health` | `mcreatorRunning: false`, `pluginReady: false` |
| `tools/list` (no MCreator) | no args | returned 5 launcher tools: `launchMCreator`, `openMCreator`, `listMCreatorInstallations`, `getMCreatorStatus`, `stopMCreator` |
| `listMCreatorInstallations` | no args | found `/home/ubuntu/repos/MCreator20262` |
| `launchMCreator` with workspace | `workspacePath=/home/ubuntu/MCreatorWorkspaces/MCPTtest7` | MCreator started, plugin health became `healthy`, workspace `loaded` |
| `tools/list` after launch | no args | returned launcher tools + all plugin tools (178 tools) |
| `getWorkspaceInfo` via launcher | no args | proxied to plugin; returned `MCP Test Mod 7` with 67 elements |
| `regenerateCode` via launcher | no args | proxied to plugin; regenerated 57 elements |
| `buildWorkspace` via launcher | no args | proxied to plugin; produced `modid-1.0.jar` |
| `launchMCreator` without workspace | no args | MCreator opened to workspace selector; plugin healthy with `workspace: null` |
| `openWorkspace` via launcher | `workspacePath=/home/ubuntu/MCreatorWorkspaces/MCPTtest7` | plugin loaded workspace; `getWorkspaceInfo` returned `MCP Test Mod 7` |
| `getMCreatorStatus` | no args | returned `running: true`, `pluginReady: true`, `pluginWorkspace: loaded` |
| `stopMCreator` | no args | MCreator process killed; health returned `mcreatorRunning: false` |

### Notes
- The launcher resolves a workspace folder to its `<folder>/<folder>.mcreator` file before passing it to `mcreator.sh`, because the MCreator launcher expects the `.mcreator` file path.
- If a workspace is not passed, MCreator opens the workspace selector and the agent can use `openWorkspace` to load one through the plugin.
- `tools/call` for non-launcher tools, `resources/list`, `resources/read`, and any other JSON-RPC method are forwarded transparently to `http://localhost:5175/mcp` once the plugin is healthy.

## Validation against MCreator 2026.2 build 33518 (latest stable, Oct 2026)

Environment: Ubuntu 24.04 VM, Xvfb `:99`, MCreator 2026.2 build **33518** (official release; installed at `~/mcreator-latest/MCreator20262`, bundled JetBrains Runtime JDK 25.0.2), generator `neoforge-26.1.2` (NeoForge 26.1.2.95). Plugin compiled with `-Pmcreator_path=~/mcreator-latest/MCreator20262` and installed via `plugins/MCreatorMCP.zip`.

| Check | Result |
|-------|--------|
| `./gradlew clean test jar` | passes; `build/libs/MCreatorMCP.zip` produced |
| Plugin load | no linkage/reflection errors; `/health` → `healthy` |
| Transports | HTTP `/mcp` JSON-RPC ok; `/mcp/sse` legacy POST ok; stdio ok; launcher (port 5176) discover/launch/proxy/status/stop ok |
| `tools/list` | 178 unique tools, no duplicates, all with name + description + object inputSchema |
| Workspace | `openWorkspace` opens `mcptclean` in a new MCreator window; full tool set registers on `MCreatorLoadedEvent` |
| `regenerateCode` | 36+ elements regenerated with correct imports |
| `buildWorkspace` / `buildForJavaEdition` | `BUILD SUCCESSFUL`; `build/libs/modid-1.0.jar` produced |
| Element creation | all `create*`/`register*` helpers create valid elements; generated code compiles |
| Datapack helpers | feature, structure, ore, biome, dimension, dimension_type, carver, `.mcfunction` files written to `src/main/resources/data/` |
| Bedrock helpers | block/biome/entity/item/script elements + behavior-pack JSON + `exportBedrockAddon` ok |
| Publishing (dummy creds) | `publishToModrinth` → upstream `invalid_input`; `publishToCurseForge` → HTTP 404 (expected auth/request errors, no publish) |
| Backups | `createBackup`/`listBackups`/`restoreBackup` verified (rollback confirmed) |
| Export | `exportWorkspace` zip, `exportResourcePack`, `exportBehaviorPack` ok |
| Variables/tags/localization/tabs/AI/procedures | create/update/delete exercised; correct validation errors on missing prerequisites |
| runClient/runServer/verifyInWorld | tools launch `./gradlew runClient|runServer`; dedicated server and client do not stay up long enough for RCON/in-game verification in this headless environment → **partial** |
| runCIBuild | server exits before accepting connections → **partial** (same environment limitation) |
| `generateTextureFromPrompt`, `switchGenerator` | skipped (external API / destructive generator switch) |

### Defects fixed during this validation
- `McpServer` tool registration could produce duplicate names → dedupe by name; documented count is 178 (not 180).
- `regenerateWorkspaceCode` regenerated Java without imports when `generatorGradleCache` was absent/empty (first workspace setup can fail silently when Maven Central rate-limits) → plugin now forces `reloadGradleCaches()` in that case.
- `applyGeneratableElementDefaults` left `@Nonnull` String fields unset (e.g. `Function.code`) → Freemarker crashes on regen; now defaults all null String fields to `""`.
- `createVariable`/`updateVariable` crashed `variableslist.java.ftl` on unknown types → resolves via `VariableTypeLoader` and returns a proper error.
- Dimension `portalFrame` and Projectile `projectileItem` default to `Blocks.STONE` / `Items.ARROW` — the templates emit `.defaultBlockState()`/`new ItemStack(...)` unconditionally.

### Environment note
Maven Central returns HTTP 429 on this box; workspace Gradle builds needed a Google mirror (`~/.mcreator/gradle/init.d/mirror.gradle` — MCreator's Tooling API uses GRADLE_USER_HOME=`~/.mcreator/gradle`). This is an environment workaround, not a plugin change.

## Phase 10 — GPU Display, QuickPlay, and 1080p60 Video Evidence (2026-12-05)

Environment: Ubuntu VM with real Xorg on NVIDIA Tesla T4 (`DISPLAY=:0`, driver 580.196.07), MCreator 2026.2 build 33518, generator `neoforge-26.1.2`, workspace `/home/ubuntu/MCreatorWorkspaces/mcp_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| GPU rendering sanity | `nvidia-smi`; `DISPLAY=:0 glxinfo -B` | Tesla T4, 15360 MiB; OpenGL vendor `NVIDIA Corporation`, renderer `Tesla T4/PCIe/SSE2` |
| Plugin build | `./gradlew jar --console=plain` | `BUILD SUCCESSFUL`; `build/libs/MCreatorMCP.zip` produced |
| Baseline warning comparison | same build on `devin-main` worktree vs feature branch | no new warning categories on feature branch; remaining warnings are pre-existing Gradle/JDK/deprecation notices |
| Plugin load | launcher `launchMCreator` with `gpuDisplay=:0` | MCP plugin healthy on `:5175`; 179 unique tools; launcher endpoint `:5176` available; no plugin exception or stdin stack trace after restart |
| Workspace creation | `createWorkspace` for `/home/ubuntu/MCreatorWorkspaces/mcp_showcase` | workspace created/opened with generator `neoforge-26.1.2` |
| Showcase build | create `GpuTestBlock`/`GpuTestItem`, `regenerateCode`, direct Gradle build with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | `BUILD SUCCESSFUL`; `build/libs/modid-1.0.jar` produced |
| RCON in-world verification | `verifyInWorld` commands force-load chunk, clear/fill platform, fill four walls with `mcp_showcase:gpu_test_block` | all four custom-block fill commands succeeded (20/20/12/12 blocks); server accepted RCON commands |
| QuickPlay client join | `verifyInWorld includeClientScreenshot=true joinServer=true recordVideo=true` | client launched on `:0`, connected to `127.0.0.1:25463`, RCON `list` returned `There are 1 of a max of 20 players online: Dev`; result included `clientLoaded=true`, `clientJoinedServer=true` |
| Visual proof | ffmpeg x11grab evidence video | `/home/ubuntu/MCreatorWorkspaces/mcp_showcase/run/logs/evidence/gpu_block_visual_final_20261205_083246.mp4`: h264, 1920x1080, 60 fps, 47.767 s, non-black/non-frozen; shows the bright checkerboard custom block wall in multiplayer |
| Screenshot corroboration | ImageMagick root-window capture | `/home/ubuntu/MCreatorWorkspaces/mcp_showcase/run/logs/evidence/gpu_block_visual_final.png` corroborates the same in-game custom-block scene |
| Diagnostics | `generateTestReport` on showcase `server_run.log` | zero error samples; only vanilla command ambiguity warnings; no mod/plugin stack traces |
| Tool schema smoke | `scripts/mcp_test.py list` and `resources` | 179 tools, no duplicates, no malformed schemas; all three workspace resources read successfully |
| Full matrix regression | `scripts/mcp_test.py matrix` after harness stabilization | completed all 179 advertised tools: 117 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 1 harness timeout (`verifyServerLoads`); no connection-refused cascade and no regression in baseline-passing workspace/element/build tools. Generic `runCIBuild`/`verifyInWorld` matrix calls remain invalid-prerequisite probes, while the real GPU `verifyInWorld` scenario passed end-to-end |

### Phase 10 defects found and fixed
- QuickPlay initially targeted hard-coded `localhost:25565` while the ModDev server properties use port `25463`; `verifyInWorld` now reads `server-port` or accepts `serverPort`.
- Server/client shared `run/logs/latest.log`, so client startup could overwrite the server join line before detection; join verification now polls RCON `list` instead.
- Direct Gradle builds used `~/.gradle` unless `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` was set; verification process environments now set it explicitly.
- A block-only workspace exposed a generator import edge case (`item` package absent); adding a simple item plus regenerating code produced a valid compilable showcase workspace.
- GUI-launched MCreator closes stdin; the stdio transport now debug-logs `Stream closed` without an error stack trace.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/mcp_showcase/run/logs/evidence/gpu_block_visual_final_20261205_083246.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/mcp_showcase/run/logs/evidence/gpu_block_visual_final.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/mcp_showcase/run/logs/evidence/gpu_block_visual_final_20261205_083246_ffmpeg.log`

Videos and screenshots are local evidence artifacts and are intentionally excluded from git by the new evidence ignore rules.

Phase 10 feature commits: `07a3974` (GPU video verification), `e3f332f`/`ef0677e` (matrix stabilization).


### Phase 10 final hardening validation (commit `dc297831ddaac1a614512051c6a3df65a2113769`)

Final validation used `/home/ubuntu/MCreatorWorkspaces/mcp_finalcheck` after automated review fixes for verification RCON passwords, server-property restoration, forced-Xvfb ordering, and NVENC runtime probing.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build after final review fixes | `./gradlew jar --console=plain` at `dc29783` | `BUILD SUCCESSFUL` |
| Plugin load after final review fixes | launcher `launchMCreator` with `gpuDisplay=:0` and workspace `mcp_finalcheck` | 179 unique tools on `:5175`; launcher on `:5176`; no plugin exceptions |
| Final feature verification | `verifyInWorld scenarioName=gpu_final_visual`, `joinServer=true`, `recordVideo=true` | server RCON ready; `setworldspawn`, `forceload`, time/weather, and four custom-block fills all succeeded; fill results 558/558/522/522 blocks |
| Final QuickPlay join | same verification | RCON `list` returned `There are 1 of a max of 20 players online: Dev`; `clientLoaded=true`, `clientJoinedServer=true` |
| Final video evidence | ffmpeg x11grab | `/home/ubuntu/MCreatorWorkspaces/mcp_finalcheck/run/logs/evidence/gpu_final_visual_20261205_085840.mp4`: h264, 1920x1080, 60 fps, 58.167 s, non-black/non-frozen |
| Final screenshot corroboration | ImageMagick root-window capture | `/tmp/gpu_final_visual.png` shows the custom grid-textured block walls in multiplayer |
| Final diagnostics | direct scan of final `run/logs/latest.log` and MCreator log | no `/ERROR`, plugin exception, or mod/plugin stack trace; only vanilla command ambiguity warnings |
| Final full matrix regression | `scripts/mcp_test.py matrix`, `/tmp/mcp_matrix_results_final.json` | 118 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions; compared with prior run, `verifyServerLoads` improved from harness timeout to ok (`errorCount=0`) and no tool regressed |
| Server properties restoration | inspect `run/server.properties` after verification | `enable-rcon=false`, blank `server-ip`, no persisted verification RCON password |

Final review-fix commits: `3be66252630ba4c5f737d42850f0392d4a88cd8c`, `fa9533289bda75e512a9805b413d5df411422305`, `bf774b4fa9a2cf5fe5c367fe72f43baca2f964d3`, `dac00041f3042e4c61be533d235fb775a92b87c2`, `a5b2349fb5f8fd831ad65cdec81f9e2b917f9bb2`, `1fd208839d1af8ade4ffd8bda9623b0641e88f91`, `dc297831ddaac1a614512051c6a3df65a2113769`.

## Phase 11 — Void Tyrant Boss Showcase and Procedure/Particle Verification (2026-12-05)

Environment: Ubuntu VM with real Xorg on NVIDIA Tesla T4 (`DISPLAY=:0`, driver 580.196.07), MCreator 2026.2 build 33518, generator `neoforge-26.1.2`, workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar --console=plain` on `devin/boss-showcase` | `BUILD SUCCESSFUL`; warning output matches the `devin-main` baseline (same pre-existing Gradle deprecation notice only) |
| Plugin load | launcher `launchMCreator` with `gpuDisplay=:0` and boss workspace | 179 unique plugin tools on `:5175`, no duplicates/malformed schemas; launcher exposes 184 aggregate tools on `:5176`; all three workspace resources read successfully; no plugin exceptions |
| Boss workspace construction | `createTextureSet`, `createParticle`, `createAIBehavior` x2, `createItem`, `updateElementProperties`, `createProcedureAndAttach` x2 | created `VoidTyrant`, `VoidAcolyte`, `VoidEmber`, `VoidShard`, `VoidTyrantArrival`, and `VoidTyrantAura` successfully |
| Procedure dependency generation | inspect regenerated `VoidTyrantEntity.java` | arrival/aura calls compile with `world, x, y, z` dependencies instead of zero-argument calls |
| Boss workspace build | direct Gradle `./gradlew build` with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | `BUILD SUCCESSFUL`; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/build/libs/modid-1.0.jar` produced (40K) |
| Arena/world setup | `verifyInWorld commands` with force-load, air clear, blackstone/obsidian platform, crying-obsidian pillars, end rods | server RCON ready; all 13 commands succeeded |
| Post-join control | new `postJoinCommands` parameter | `gamemode`, night vision, deterministic player teleport, and boss summon all executed after QuickPlay join; summon returned `Summoned new VoidTyrant` |
| QuickPlay client join | `verifyInWorld includeClientScreenshot=true joinServer=true recordVideo=true` | client launched on GPU `:0`, joined server as `Dev`; `clientLoaded=true`, `clientJoinedServer=true` |
| Visual proof | ffmpeg x11grab evidence video | `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_boss_final_20261205_094054.mp4`: h264, 1920x1080, 60 fps, 56.450 s, non-black/non-frozen; shows the custom boss, purple boss bar, moving minions, ember aura particles, and arena |
| Screenshot corroboration | ImageMagick root-window capture | `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_boss_final.png` corroborates the same visible boss encounter |
| Diagnostics | direct `generateTestReport` and `diagnoseBuildErrors` calls | `generateTestReport` reports `errors=0`; `diagnoseBuildErrors` reports `errorCount=0`; no mod/plugin stack traces in final server log |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_boss_final2.json python3 -u scripts/mcp_test.py matrix` | completed all 179 advertised tools: 118 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare `/tmp/mcp_matrix_results_boss_final2.json` with `/tmp/mcp_matrix_results_final.json` | exact per-tool statuses unchanged: 0 regressions, 0 improvements, 0 exceptions |

### Phase 11 defects found and fixed
- Living-entity helper input lost explicit textures, omitted the required `.png` suffix in generated texture identifiers, and created an invalid extra `Biped` model layer; base model/texture fields are now preserved correctly and no automatic overlay layer is added.
- Living-entity visual and bounding-box scale defaults generated as fixed zero procedures, making entities incorrectly scaled; zero/null defaults now become scale `1.0` unless explicitly supplied.
- Plugin-created procedures did not reliably populate or prime cached Blockly dependency metadata before generation, so entity event calls were emitted with no arguments and failed compilation; creation/update now stores and primes dependency metadata.
- `verifyInWorld` could only run commands before the client joined, making player-relative scene setup unreliable; `postJoinCommands` now runs once RCON confirms a player is online.
- Plugin-created particles defaulted to scale zero (`quadSize *= 0f`), making the aura invisible; zero/null particle scale now becomes `1.0`, and the final showcase uses explicit scale `0.5`.
- `diagnoseBuildErrors` treated ordinary INFO lines containing `RCON` as network errors; only actual network/failure indicators are categorized now.
- Init-import patching added a wildcard custom-renderer import even when a workspace contained only default-model projectiles and no generated renderer package; imports are now patched only for packages with generated Java sources, and the projectile reproduction builds successfully.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_boss_final_20261205_094054.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_boss_final.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_boss_final_20261205_094054_ffmpeg.log`
- Matrix output: `/tmp/mcp_matrix_results_boss_final2.json`

Phase 11 feature commits before documentation: `0a78d97`, `a2ddc9d`, `8b95dd9`, `4f38304`, `ae11f2a`, `fed159a`, `f574dd4`, `defa3ad`, `846261b`, `90e4bf6`, `204ac1f`.

## Phase 12 — Isolated Regression Matrix Harness (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/regression-harness-isolation`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Harness syntax | `python3 -m py_compile scripts/mcp_test.py` | PASS |
| Plugin build | `./gradlew jar` at final pre-documentation commit `ffa82d5` | PASS, `BUILD SUCCESSFUL`; no new warnings observed |
| Review fix: duplicate workspace rebind | open projectile workspace, then reopen already-open `boss_showcase`; lookup/rebind are atomic on the Swing event thread | PASS; reopen returned `Rebound MCP server to already-open workspace /home/ubuntu/MCreatorWorkspaces/boss_showcase/boss_showcase.mcreator`, and `getWorkspaceInfo` then reported `boss_showcase` |
| Review fix: unique matrix workspace | inspect matrix paths | PASS; workspace path was unique `/tmp/mcp_matrix_probe_79p4v8zf/matrix_workspace_4a55a22b`; setup refuses to reuse an existing path instead of deleting it |
| Review fix: workspace restore parsing | full matrix completion and final rebind | PASS; restoration parsed untruncated workspace metadata and reopened `boss_showcase` successfully |
| Isolated matrix setup | matrix-created `/tmp/mcp_matrix_probe_79p4v8zf/matrix_workspace_4a55a22b` | PASS; generator `setupInfo` completed before build, fixture data resource was included in the initial build |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_isolated_final.json python3 -u scripts/mcp_test.py matrix` | PASS: 118 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_boss_final2.json` | PASS: exact per-tool statuses unchanged; 0 regressions, 0 improvements, 0 exceptions |
| Active-workspace isolation | checksum `boss_showcase.mcreator` before/after and count `mp_*` artifacts | PASS: checksum `29f3f8be5eddb08d5a358e451327b20be76e1a6906ad732f1fe2c116591195fc` unchanged; count remained 0 |
| Probe-path isolation | inspect matrix output paths | PASS: probes used unique `/tmp/mcp_matrix_probe_79p4v8zf` instead of fixed `/tmp/mcp_probe` |

Phase 12 feature commits before final documentation: `a3c76ff`, `bcde4df`, `6f2c87b`, `10f9c21`, `cabf876`, `5edc059`, `df00c71`, `9c03f78`, `ffa82d5`.

## Phase 13 — Java Animation Resources and Empowered Void Tyrant (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/boss-animation-procedures`; generator `neoforge-26.1.2`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew clean jar --warning-mode all` | PASS; `BUILD SUCCESSFUL`; no errors/new warnings beyond pre-existing Gradle/Javac notes |
| Plugin load | restart MCreator with plugin ZIP on GPU `:0`; `scripts/mcp_test.py list` | PASS; 182 plugin tools on `:5175`, no duplicates/malformed schemas; 187 aggregate launcher tools on `:5176` |
| Animation import/list | `importAnimation` `/tmp/VoidTyrantAnimations.java`; `listAnimations` | PASS; resource stored as `models/animations/VoidTyrantAnimations.java`; parsed subanimation `VOID_CHANNEL` |
| Animation deletion | import dummy-renamed copy, then `deleteAnimation DummyDeleteAnimations` | PASS; dummy file deleted and real `VoidTyrantAnimations.java` preserved |
| Collision/overwrite behavior | repeat `importAnimation` without and with `overwrite=true` | PASS; collision rejected without overwrite, explicit overwrite succeeded |
| Nested imports | import `NestedImportAnimations` using `AnimationChannel.Targets`/`Interpolations`, regenerate, direct Gradle build | PASS; generated source compiled successfully; probe animation then deleted |
| Condition preservation | submit `condition: VoidTyrantAura` in `modelLayers` and `animations` | PASS; serialized boss JSON retained both procedure conditions |
| Explicit clearing | clear `modelLayers`/`animations`, then edit unrelated `health` | PASS; empty lists persisted and no synthetic base layer was restored; intended glow/animation entries were restored afterward |
| Entity renderer/model integration | `updateElementProperties` with `modelLayers` and replacement `animations`; regenerate/build boss workspace | PASS; generated renderer references `VoidTyrantAnimations.VOID_CHANNEL`, applies `keyframeAnimation0`, and adds emissive `void_boss_glow.png` eyes layer; generated entity drops `VOID_SHARD` |
| Attack-phase procedure | `updateProcedure` using numeric `math_binary_ops` Blockly blocks | PASS; generated `VoidTyrantAuraProcedure` checks boss health `<130`, emits dragon-breath particles, summons an acolyte when absent, calls lightning at nearest player, and plays wither sound |
| Boss workspace build | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle ./gradlew build` | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/build/libs/modid-1.0.jar`, 77093 bytes |
| In-world verification | `verifyInWorld scenarioName=void_tyrant_empowered_final`, arena setup, spectator/night-vision/teleport/summon/damage post-join commands | PASS; all RCON setup and post-join commands succeeded; boss summoned and damaged by 145 to trigger attack phase |
| Visual proof | ffmpeg x11grab on real GPU display | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_empowered_final_20261205_111941.mp4`, h264 1920x1080 60 fps, 51.017 s; visible boss, keyframe animation, glow layer, boss bar, minions, particles, lightning/attack behavior, and arena |
| Screenshot corroboration | ImageMagick root capture | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_empowered_final.png` shows the same empowered boss scene |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors`, direct final server-log scan | PASS; `errors=0`, `errorCount=0`, no ERROR/Exception/Caused-by lines in final boss server log |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_animation.json python3 scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_boss_final2.json` | PASS; exact per-tool parity across all 179 pre-existing tools: 0 regressions, 0 status differences, 0 exceptions; only the three new animation tools are additional |

### Phase 13 defects found and fixed
- Initial procedure comparison XML used vanilla `logic_compare`, which generated invalid empty conditions; MCreator numeric comparisons require `math_binary_ops`.
- Stale generated init references from pre-isolation matrix pollution caused 28 compile errors in the boss workspace; stale `mp_*` generated-source references were removed after confirming no corresponding elements remained.
- The first empowered-boss visual run was invalid proof because duplicate old bosses remained in the world and creative-mode lightning/fire obscured the camera. The final scenario killed stale bosses/acolytes, used spectator mode plus fire-safe observation, and produced a clean visible boss scene.
- `importAnimation` intentionally derives the output filename from the parsed Java class name rather than the source filename; positive deletion testing therefore used a dummy class rename. Review hardening added explicit `overwrite=true` collision protection, procedure-condition preservation, persistent empty-list clearing, and nested-import preservation.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_empowered_final_20261205_111941.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_empowered_final.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_tyrant_empowered_final_20261205_111941_ffmpeg.log`
- Matrix output: `/tmp/mcp_matrix_results_animation_final.json`
- Isolated probe root: `/tmp/mcp_matrix_probe_qtl1bfhs`

Phase 13 feature/review commits before final documentation: `51c5b09`, `f0e0786`, `3732268`, `667dacc`, `371b066`, `ad3b313`, `5060bdb`, `a58706c`, `cfca190`, `a76716a`.


## Phase 14 — Void Arena Mod Structure and Post-Join Video Capture (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/boss-arena-structures`; generator `neoforge-26.1.2`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew clean jar` at `69a8107` | PASS; `BUILD SUCCESSFUL`; no errors/new warnings beyond pre-existing Gradle deprecation notice |
| Plugin load | restart MCreator with final plugin ZIP on GPU `:0` | PASS; 182 plugin tools on `:5175`; no plugin startup exceptions observed |
| Structure resource | generated gzip NBT `/tmp/void_arena.nbt`, copied through `structureFile` | PASS; 21x7x21 centered template with 910 blocks, obsidian/blackstone floor, crying-obsidian pillars/markers, end rods |
| Structure generation | `createStructure VoidArena`, regenerate workspace | PASS; generated `worldgen/structure/void_arena.json`, `structure_set/void_arena.json`, root `template_pool/void_arena.json`, and `structure/void_arena.nbt`; validation returned `valid:true` |
| Boss workspace build | `buildWorkspace` | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/build/libs/modid-1.0.jar`, 79451 bytes, SHA-256 `f19247bf999cf75941b950f269fcdf17f5022334bb3f34e3633206fc848f1fd0` |
| In-world structure placement | `verifyInWorld` RCON `/place structure boss_showcase:void_arena 20 69 20` | PASS; command returned `Generated structure "boss_showcase:void_arena"` on both attempts |
| Template cross-check | `/place template boss_showcase:void_arena 50 69 20` plus filtered obsidian fill probe | PASS; template loaded twice and probe filled exactly 1 obsidian block before restoration |
| Post-join capture improvement | final `verifyInWorld` with `captureSeconds=8` | PASS; recording starts after client join and produced 10.050 s of in-world footage instead of mostly launcher/boot frames |
| Visual proof | ffmpeg x11grab on real GPU display | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_arena_structure_final6_20261205_122321.mp4`, h264 1920x1080 60 fps, 10.050 s; shows two arena platforms, boss bar, boss particles/minions, pillars, and end rods |
| Screenshot corroboration | ImageMagick root capture | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_arena_structure_final6.png` corroborates the same arena scene |
| Diagnostics | `generateTestReport` and `diagnoseBuildErrors` | PASS; report generated; `errorCount=0`; no mod/plugin exceptions in final server log |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_arena_review.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_animation_final.json` | PASS; exact per-tool parity across all 182 tools: 0 regressions, 0 status differences |

### Phase 14 notes
- Vanilla `/place structure` uses the containing chunk and configured generation rules rather than treating the input position as an exact minimum corner. The exact-position `/place template` cross-check is therefore intentional corroboration, while `/place structure` verifies the registered mod structure itself.
- Recording previously began before server/client startup, so much of the artifact was MCreator, server windows, or Minecraft bootstrap screens. `verifyInWorld` now starts ffmpeg only after the client joins and exposes `captureSeconds` (default 10).

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_arena_structure_final6_20261205_122321.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_arena_structure_final6.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_arena_structure_final6_20261205_122321_ffmpeg.log`
- Matrix output: `/tmp/mcp_matrix_results_arena_review.json`
- Isolated probe root: `/tmp/mcp_matrix_probe_t3pipura`

Phase 14 feature/review commits before final documentation: `89146ae`, `83f9f4c`, `8b76737`, `6a2ea0c`, `69a8107`. Review fixes cover long launcher timeouts, missing-video failure handling, and recording post-join command effects.


## Phase 15 — Keyed Java Models and Custom Void Tyrant Geometry (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/custom-boss-geometry`; generator `neoforge-26.1.2`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL`; no errors/new warnings observed |
| Plugin load | restart MCreator with plugin ZIP on GPU `:0` | PASS; 182 plugin tools on `:5175`; 187 aggregate launcher tools on `:5176`; no plugin startup exceptions observed |
| Keyed model import | `importModel modelName=VoidTyrantModel.java` | PASS; stored at `models/mojmap-26.1.x/VoidTyrantModel.java` |
| Model listing | `listModels` | PASS; returns the keyed Java model and excludes `models/animations` resources |
| Animation import | `importAnimation VoidTyrantModelAnimations.java overwrite=true` | PASS; parsed subanimation `VOID_LEVITATE` |
| Entity integration | `updateElementProperties VoidTyrant` | PASS; `mobModel=VoidTyrantModel`, custom base/glow textures, looping `CUSTOM:VoidTyrantModelAnimations.VOID_LEVITATE` |
| Workspace regeneration/build | `regenerateCode`, `buildWorkspace` | PASS; generated renderer extends `MobRenderer<..., VoidTyrantModel>` and builds `modid-1.0.jar` (96211 bytes, SHA-256 `89099909fdd70e40c9397cf4155dd035bd576ea7fb89aeacc8445fbab6a361ea`) |
| In-world verification | `verifyInWorld scenarioName=void_geometry_final2` | PASS; template placed, client joined, boss summoned, 145 damage applied, `videoRecorded=true` |
| Visual proof | ffmpeg x11grab on real GPU display | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_geometry_final2_20261205_124337.mp4`, h264 1920x1080 60 fps, 13.817 s; non-humanoid crystalline geometry, crown/blades/orbiting shards/halo animation, glow layer, boss bar, arena, particles, and minion visible |
| Screenshot corroboration | ImageMagick root capture copied to evidence | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_geometry_final2.png` corroborates the same scene |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; report generated; `errorCount=0`; no mod/plugin exceptions in final server log |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_geometry.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_arena_review.json` | PASS; exact per-tool parity across all 182 tools: 0 regressions, 0 status differences |

### Phase 15 notes
- The custom model source intentionally omits a package declaration because MCreator wraps Java model resources in the workspace client-model package; retaining the example package produced invalid generated source during the first iteration.
- `KeyframeAnimations.posVec` in this generator expects float arguments; the animation resource was corrected from double literals to float literals before the successful build.
- Two concurrent verification server launches can leave `world/session.lock` held. The stale server processes were terminated and the final clean run passed; this was environmental, not a mod/plugin defect.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_geometry_final2_20261205_124337.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_geometry_final2.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_geometry_final2_20261205_124337_ffmpeg.log`
- Matrix output: `/tmp/mcp_matrix_results_geometry.json`
- Isolated probe root: `/tmp/mcp_matrix_probe_mg7cz0pg`

Phase 15 feature/review commits before final documentation: `8948a93`, `91d8722`, `5ac5ceb`, `741b7a6`, `68cfc76`, `177060b`. Review hardening covers compatible keyed/legacy lookup, ambiguity-safe deletion, keyed bind directory creation, and path traversal validation.


## Phase 16 — Repo-Scoped MCreatorMCP Development Skill (2026-12-05)

Environment: same repository; feature branch `devin/mcreator-mcp-skill`; documentation-only work item.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Skill creation | `.devin/skills/mcreator-mcp-development/SKILL.md` | PASS; repo-scoped Devin skill created with frontmatter `name: mcreator-mcp-development` |
| Content inspection | automated keyword/section check plus manual review | PASS; covers startup/resume, persistent memory, `devin-main`, one PR per work item, seven merge gates, NVIDIA Xorg/1080p60 evidence, RCON priority, idempotency, no child sessions, documentation, PR/merge, shutdown/resume, and incomplete-gate resumption |
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL`; no plugin code changed |
| Whitespace validation | `git diff --check` | PASS |
| Applicability of runtime gates | plugin load/regression/in-game/visual/diagnostics | N/A by nature of docs-only skill addition; no MCP or Minecraft behavior changed |

Phase 16 merged as PR #13 squash commit `0bfc361`. Feature/review commits before final documentation: `ec66c12`, `e622d31`. Review hardening clarifies that an existing implementation must resume incomplete verification/review/merge steps rather than exiting early.


## Phase 17 — Five-Minute Skill Video Proof Requirement (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/skill-video-duration`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`; launcher restarted from the feature branch.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Skill update | `.devin/skills/mcreator-mcp-development/SKILL.md` | PASS; requires at least 5 minutes of video for client-launching visual proof and `captureSeconds` of 300 or more where supported |
| Content inspection | automated keyword/section check | PASS; confirms 300+ seconds, 1920x1080/60 fps, and at-least-five-minute visual-proof wording |
| Launcher timeout helper | direct Python import/probe | PASS; `verifyInWorld` forwarding timeout is 900 seconds for `captureSeconds=300` with `timeoutSeconds=240`, 780 seconds for `captureSeconds=300` with the default 180-second stage timeout, and 300 for unrelated tools |
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL` |
| Plugin/launcher load | health checks | PASS; plugin healthy on `:5175`; restarted feature-branch launcher healthy on `:5176` |
| Long in-world verification | `verifyInWorld` through launcher `:5176`, `captureSeconds=300`, scenario `five_minute_skill_timeout` | PASS; returned OK after 341.8 seconds; `serverReady=true`, `clientLoaded=true`, `clientJoinedServer=true`, `videoRecorded=true` |
| RCON verification | 5 setup commands and 6 post-join commands | PASS; arena template loaded, spectator/night-vision/teleport succeeded, `summon boss_showcase:void_tyrant` returned `Summoned new VoidTyrant`, damage returned `Applied 145.0 damage to VoidTyrant` |
| Workspace build | `buildWorkspace` / Gradle progress | PASS; `BUILD SUCCESSFUL`; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/build/libs/modid-1.0.jar` present |
| Visual proof | ffmpeg x11grab on real GPU display `:0` | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/five_minute_skill_timeout_20261205_141145.mp4`, h264 1920x1080 60 fps, `videoDurationSeconds=302.566` (ffprobe container duration 301.984 s); non-black/non-frozen footage shows arena, boss bar, custom Void Tyrant, particles, and minion behavior |
| Screenshot corroboration | root-window capture copied into evidence directory | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/five_minute_skill_timeout.png` corroborates the same scene |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; report `errors=0`; diagnostics `errorCount=0` |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_video300_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_geometry.json` | PASS; exact per-tool parity across all 182 tools: 0 regressions, 0 status differences |
| Whitespace validation | `git diff --check` | PASS |

### Phase 17 notes
- Devin Review correctly identified that a fixed 300-second launcher proxy timeout could expire before a 300-second recording finished. The launcher now scales only `verifyInWorld` forwarding timeouts by `captureSeconds + 2*timeoutSeconds + 120`, covering separate server and client startup budgets plus capture/finalization time, while leaving unrelated tool calls at the existing timeout.
- The long verification was run through `:5176` specifically to exercise launcher forwarding rather than only the direct plugin endpoint.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/five_minute_skill_timeout_20261205_141145.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/five_minute_skill_timeout.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/five_minute_skill_timeout_20261205_141145_ffmpeg.log`
- Matrix output: `/tmp/mcp_matrix_results_video300_final.json`
- Isolated probe root: `/tmp/mcp_matrix_probe_rseuvyu8`
- Launcher verification transcript: `/tmp/verify300_result.txt`

Phase 17 merged as PR #14 squash commit `ec352ff`. Feature/review commits before final documentation: `93c4b64`, `fc03fc7`, `e2943ec`.


## Phase 18 — Custom VoidBolt Projectile Ability (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/boss-projectile-abilities`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`; real Xorg display `:0`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL`; no errors/new warnings observed |
| Plugin/launcher load | feature ZIP installed, MCreator/launcher restarted on GPU `:0` | PASS; launcher health reports `mcreatorRunning=true`, `pluginReady=true`, `pluginWorkspace=loaded` |
| Projectile creation | `importTexture`, `importModel`, `createProjectile VoidBolt` | PASS; 64x64 entity texture and keyed `VoidBoltModel.java` imported; projectile generated with `CUSTOM:VoidShard`, power/damage/knockback, particle critical effects, sound, custom model/texture |
| Texture normalization | `updateElementProperties VoidBolt customModelTexture=void_bolt_texture` | PASS; persisted as `void_bolt_texture.png`; generated renderer references `boss_showcase:textures/entities/void_bolt_texture.png` |
| Projectile procedures | `createProcedure` + `updateEventProcedure` | PASS; `onFlyingTick` linked to `VoidBoltTrail`; block/entity/player impact events linked to `VoidBoltImpact` with explosion emitter, void embers, sound, and lightning |
| Ranged AI integration | `addAIGoal VoidTyrant ranged=true rangedItemType=VoidBolt rangedAttackInterval=20 rangedAttackRadius=18 aiTasksXml=<zombie target XML>` | PASS; persisted properties; generated `RangedAttackGoal` and `VoidBoltEntity.shoot(this, target)` |
| Workspace regeneration/build | `regenerateCode`, `buildWorkspace` | PASS; `BUILD SUCCESSFUL`; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/build/libs/modid-1.0.jar` exists |
| In-world verification | `verifyInWorld` through launcher `:5176`, `captureSeconds=300` | PASS; returned OK after 350.6 seconds; `serverReady=true`, `clientLoaded=true`, `clientJoinedServer=true`, `videoRecorded=true`; all 11 setup and 4 post-join commands succeeded |
| RCON projectile evidence | direct RCON probes during recording | PASS; zombie target health dropped from 1000 to 829.76807; `boss_showcase:void_bolt` entities were present and `boss_showcase:void_tyrant` existed |
| Visual proof | ffmpeg x11grab on real GPU display `:0` | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final_5min.mp4`, h264 1920x1080 60 fps, ffprobe duration 302.067 s; non-black/non-frozen footage shows boss, target, boss bar, projectile trails, explosion particles, lightning/fire impacts |
| Screenshot corroboration | verification screenshot plus mid-run root capture | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final.png` and `voidbolt_projectile_midproof.png` corroborate the same visible scene |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; report `errors=0`; diagnostics `errorCount=0` on 173 scanned server-log lines |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_projectile_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Fresh baseline comparison | `devin-main` plugin rebuilt from `/home/ubuntu/repos/MCreatorMCP-devin-main` and matrix written to `/tmp/mcp_matrix_results_devinmain_now.json` | PASS; exact per-tool status parity across all 182 tools: 0 missing tools, 0 status differences, 0 regressions |
| Whitespace validation | `git diff --check` | PASS |

### Phase 18 notes
- The first armor-stand targeting iteration exposed two Minecraft behavior constraints: creative/spectator players are unsuitable targets, and the boss could retain a player target if it was summoned before the observer became a spectator. The final deterministic scenario uses a high-health `NoAI` zombie target, places the observer in spectator mode before summoning the boss, and leaves the player out of the boss target XML.
- Disabling projectile gravity made the generator's upward gravity-compensation angle unsuitable for reliable target hits. Final showcase settings use gravity enabled with `power=1.5`, producing visible bolts and confirmed target damage.
- `generateTestReport` still reports `jarExists=false` even though the Gradle `modid-1.0.jar` exists; this is the already-tracked JAR-name detection backlog item, not a regression or an error in this verification.

### Evidence paths
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final_5min.mp4`
- Screenshots: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final.png`, `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_midproof.png`
- ffmpeg log: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final_5min_ffmpeg.log`
- Verification transcript: `/tmp/voidbolt_verify_response.json`
- RCON probe evidence: `/tmp/voidbolt_zombie_rcon.txt`
- Feature matrix output: `/tmp/mcp_matrix_results_projectile_final.json`; isolated probe root `/tmp/mcp_matrix_probe_o25bccwa`
- Fresh baseline matrix output: `/tmp/mcp_matrix_results_devinmain_now.json`; isolated probe root `/tmp/mcp_matrix_probe_yfg4vo69`

Phase 18 merged as PR #15 squash commit `079bc67`. Feature/review commits before final documentation: `9358071`, `1c2ade3`, `0570acd`, `c525856`, `08002c6`, `ab8546d`, `0bd4556`. Review fixes enable `hasAI` when `addAIGoal` applies AI behavior and reject custom AI task XML for generator-unmodifiable Bat/MagmaCube/Slime bases instead of silently discarding it.


## Phase 19 — Test Report Generator-Default JAR Detection (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/test-report-jar-detection`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL` |
| Plugin/launcher load | feature ZIP installed, MCreator/launcher restarted on GPU `:0` | PASS; launcher health reports `mcreatorRunning=true`, `pluginReady=true`, `pluginWorkspace=loaded` |
| JAR detection | `generateTestReport` in `boss_showcase` | PASS; returned `jarExists=true`, `jarName=modid-1.0.jar`, `jarSize=109095`, and `errors=0` despite the Gradle artifact keeping the generator-default name |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; report `errors=0`; diagnostics `errorCount=0` |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_jardetect.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_projectile_final.json` | PASS; exact per-tool status parity across all 182 tools: 0 missing tools, 0 status differences, 0 regressions |
| Visual proof | N/A | Non-visual reporting fix; prior five-minute GPU evidence remains `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/voidbolt_projectile_final_5min.mp4` |
| Whitespace validation | `git diff --check` | PASS |

### Evidence paths
- Runtime verification: `/tmp/jardetect-verify.txt`
- Matrix output: `/tmp/mcp_matrix_results_jardetect.json`; isolated probe root `/tmp/mcp_matrix_probe_du_wua2c`
- Baseline comparison: `/tmp/mcp_matrix_jardetect_compare.txt`

Phase 19 merged as PR #16 squash commit `62706f3`. Feature/docs commits before final documentation: `ac29ebd`, `cd0d63f`.


## Phase 20 — Void Dimension Creation and In-World Verification (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/void-dimension-showcase`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`; implementation/review commits included `a08ec81`, `a3f1590`, `eb90bd1`, `9613cf4`, `911e044` before merge.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL` with no new warnings observed |
| Plugin/launcher load | feature ZIP installed, MCreator/launcher restarted on GPU `:0` | PASS; launcher health reports `mcreatorRunning=true`, `pluginReady=true`, `pluginWorkspace=loaded` |
| Custom terrain block | `importTexture` `void_stone`, then `createBlock` `VoidStone` | PASS; element created with purple void texture, hardness 8, resistance 1200, luminance 3 |
| Dimension creation | `createDimension` `VoidRealm` with friendly `end` generation/effects/sky values and dimension aliases | PASS; stored values normalized to `End like gen`, `the_end`, `END`; `mainFillerBlock=CUSTOM:VoidStone`; `portalFrame=CUSTOM:VoidStone`; `biomesInDimension=[the_end]` |
| Workspace build | `buildWorkspace`, then direct Gradle build with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | PASS; `BUILD SUCCESSFUL`; generated `VoidStoneBlock.java`, `VoidRealmPortalBlock.java`, `dimension/void_realm.json`, `dimension_type/void_realm.json`, and `modid-1.0.jar` |
| Server-only RCON probe | `verifyInWorld` without client | PASS after force-load: `Marked 4 chunks ... to be force loaded`; `Successfully filled 81 block(s)`; `Changed the block at 0, 79, 0`; `Summoned new VoidTyrant` |
| In-world feature verification | `verifyInWorld` through launcher `:5176` | PASS; `serverReady=true`, `clientLoaded=true`, `clientJoinedServer=true`, `videoRecorded=true`; 11 setup commands and 3 post-join commands executed; player teleported into `boss_showcase:void_realm` |
| Visual proof | ffmpeg x11grab on GPU display `:0` | PASS; `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_realm_final_5min.mp4` is h264, 1920x1080, 60 fps, ffprobe duration 302.25 seconds; corroborating screenshot `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_realm_final.png` shows the purple dimension, VoidStone arena/pillars, boss bar, boss, minions, and particles |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors`, copied verification server log | PASS; report `errors=0`; diagnostics `errorCount=0`; zero non-audio exception/error hits in copied verification server log |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_dimension_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions |
| Baseline comparison | compare with `/tmp/mcp_matrix_results_jardetect.json` | PASS; exact per-tool status parity across all 182 tools: 0 missing tools, 0 status differences, 0 regressions |
| Whitespace validation | `git diff --check` | PASS |

### Evidence paths
- Visual verification output: `/tmp/voidrealm-visual-run.txt`
- Server-only probes: `/tmp/voidrealm-rcon-pretest.txt`, `/tmp/voidrealm-rcon-pretest2.txt`
- Video: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_realm_final_5min.mp4`
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/boss_showcase/run/logs/evidence/void_realm_final.png`
- Contact-sheet inspection artifact: `/tmp/voidrealm_contact.png`
- Matrix output: `/tmp/mcp_matrix_results_dimension_final.json`; isolated probe root `/tmp/mcp_matrix_probe_dhtztmg5`
- Baseline comparison: `/tmp/mcp_matrix_dimension_review_compare.txt`
- Final diagnostics: `/tmp/voidrealm-final-diagnostics.txt`

Phase 20 feature/review commits before merge: `a08ec81`, `a3f1590`, `eb90bd1`, `9613cf4`, `911e044`.

### Review-fix verification
- Concrete blockstates: temporary `DimensionDefaultProbe` with omitted/default filler and explicit `minecraft:stone` now stores `Blocks.STONE#0`; regenerated JSON emits `"default_block": {"Name": "minecraft:stone"}` instead of `minecraft:air`.
- Biome reverse-mapping: temporary `DimensionDefaultProbe` updated with `minecraft:snowy_plains` stores MCreator key `snowy_tundra`; regenerated JSON emits `"biome": "snowy_plains"`.
- Probe evidence: `/tmp/dimension-fix-probe.txt`, `/tmp/dimension-fix3-probe.txt`; probe elements were deleted and regeneration restored the boss workspace to 12 elements. Quartz input resolved to `Blocks.QUARTZ_BLOCK#3`; wildcard stone slab input resolved to `Blocks.STONE_SLAB#3`.
- Final workspace build after review fixes: `BUILD SUCCESSFUL`; final `generateTestReport` `errors=0`; final `diagnoseBuildErrors` `errorCount=0`.


## Phase 21 — Beginner Documentation and Comment-Quality Pass (2026-12-05)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/docs-comment-quality`; boss workspace `/home/ubuntu/MCreatorWorkspaces/boss_showcase`; implementation commits before final documentation: `b6420a3`, `94eb4c1`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL` after adding JavaDoc/package docs |
| Behavior preservation | strip comments/whitespace from modified pre-existing Java files and compare with `origin/devin-main` | PASS; 9 files compared, 0 non-comment code differences (`/tmp/docs_behavior_preservation.txt`) |
| Plugin/launcher load | feature ZIP installed, MCreator/launcher restarted on GPU `:0` | PASS; plugin health reports workspace loaded on `:5175`; launcher health reports `mcreatorRunning=true`, `pluginReady=true`, `pluginWorkspace=loaded` |
| Tool catalog smoke | `python3 scripts/mcp_test.py list` | PASS; 182 tools, no duplicate names, no malformed schemas (`/tmp/docs-tools-list.txt`) |
| Resources smoke | `python3 scripts/mcp_test.py resources` | PASS; all three workspace resources read successfully (`/tmp/docs-resources.txt`) |
| Review-fix probes | `CollisionProbe` partial-update/baseTexture/duplicate-label checks at `6921faa` | PASS; labels-only update retained the image, bare texture generated `void_hud_orb.png`, duplicate names generated `same` and `same_2` keys |
| Documentation/schema audit | compare `MCP_FUNCTIONS.md` sections/parameters against live `tools/list` schemas | PASS; 182 live unique tools, 0 missing docs, 0 stale docs, 0 parameter-name or required-flag mismatches (`/tmp/docs_schema_audit.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_docs.json python3 -u scripts/mcp_test.py matrix` | PASS; 119 ok, 61 expected validation/prerequisite errors, 2 intentional skips across all 182 tools; isolated probe `/tmp/mcp_matrix_probe_feie2apa` |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; report `errors=0`; diagnostics `errorCount=0` (`/tmp/docs-final-diagnostics.txt`) |
| Visual proof | N/A | Comment/documentation-only behavior-preserving change; no runtime Minecraft behavior or rendering path changed |
| Whitespace validation | `git diff --check` | PASS |

### Documentation audit outcomes
- Added `docs/ARCHITECTURE.md` plus package-level orientation for the main plugin and MCP protocol packages.
- Added beginner-oriented JavaDoc/comments for plugin lifecycle, request routing, workspace rebinding/EDT rules, element creation/regeneration, model import storage, property normalization, generator mappings, blockstate subtypes, RCON verification, GPU display handling, and `verifyInWorld` phases.
- Corrected stale user-facing documentation: Java 25/MCreator 2026.x prerequisites, current 182-tool count, typed tool names, `openWorkspace` catalog entry, model storage behavior, GPU display/evidence requirements, and current `verifyInWorld`/`verifyClientInGame` parameters.
- Preserved historical `TEST_RESULTS.md` entries and added a current-state note instead of rewriting old evidence.


## Phase 22 — HUD Overlay Creation and In-World Verification (2026-12-06)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/hud-overlay-showcase`; HUD workspace `/home/ubuntu/MCreatorWorkspaces/hud_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL` with no errors or Java compilation warnings observed |
| Plugin load | feature ZIP installed, MCreator restarted on GPU `:0` | PASS; plugin health reports workspace loaded and live `tools/list` returns 183 unique tools |
| HUD creation | `createHudOverlay` `VoidHud`, then `updateElementProperties` with two labels and two `void_hud_orb` images | PASS; ordinary Overlay element created; generated `VoidHudOverlay.java` renders both images and localized labels |
| Centering/headless fallback | `center=true` labels outside the WYSIWYG editor | PASS; generated title/status positions are centered (`w / 2 + -40`, `w / 2 + -72`) without relying on uninitialized editor font state |
| Workspace build | `buildWorkspace`, then direct Gradle build with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | PASS; `BUILD SUCCESSFUL`; `modid-1.0.jar` SHA-256 `1d28e12a4820cccb862ae3ede98d21ad4cc7f578a2361e1b24002c39b0dc9a3e` |
| In-world feature verification | `verifyInWorld` with client, QuickPlay, RCON setup/post-join commands | PASS; `serverReady=true`, `clientLoaded=true`, `clientJoinedServer=true`, `videoRecorded=true`; RCON `list` response `There are 1 of a max of 20 players online: Dev` |
| Visual proof | ffmpeg x11grab on GPU display `:0` | PASS; `/home/ubuntu/MCreatorWorkspaces/hud_showcase/run/logs/evidence/hud_overlay_final_20261206.mp4` is h264, 1920x1080, 60 fps, ffprobe duration 301.7 seconds; screenshot shows both orb icons plus centered title/status HUD text |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` | PASS; diagnostics `errorCount=0` after final verification (`/tmp/hud-final-diagnostics.json`); report has no error entries, only vanilla command ambiguity warnings |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_hud_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 120 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 183 tools; `createHudOverlay` passed positively; no prior baseline file survived the VM `/tmp` cleanup |
| Review-fix probes | `CollisionProbe` partial-update/baseTexture/duplicate-label checks at `6921faa` | PASS; labels-only update retained the image, bare texture generated `void_hud_orb.png`, duplicate names generated `same` and `same_2` keys |
| Documentation/schema audit | compare `MCP_FUNCTIONS.md` sections/parameters against live `tools/list` schemas | PASS; 183 live tools, 183 documented tools, 0 missing/stale docs, 0 parameter mismatches (`/tmp/hud_schema_audit.txt`) |
| Whitespace validation | `git diff --check` | PASS |

### Evidence paths
- Final verification output: `/tmp/hud_verify_final.json`
- Video: `/home/ubuntu/MCreatorWorkspaces/hud_showcase/run/logs/evidence/hud_overlay_final_20261206.mp4` (SHA-256 `1bc9842dcc3cf5e16fc8a2d9ffc7e9353f07b0aa220aadb553b17b7194de7689`)
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/hud_showcase/run/logs/evidence/hud_overlay_final_20261206.png`
- Matrix output: `/tmp/mcp_matrix_results_hud_final.json`
- Schema audit: `/tmp/hud_schema_audit.txt`


## Phase 23 — Beginner-Friendly Interactive GUI Creation (2026-12-06)

Environment: same Ubuntu/NVIDIA MCreator environment; feature branch `devin/1796587153-interactive-gui`; validation workspace `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Plugin build | `./gradlew jar` | PASS; final build `BUILD SUCCESSFUL` with no errors and no new warning classes (`/tmp/interactive-gui-build-final.log`) |
| Plugin load | feature ZIP installed in MCreator 2026.2 on GPU `:0` | PASS; live plugin catalog exposes 184 unique tools including `createInteractiveGui`; launcher reports plugin ready |
| Interactive GUI creation | `createInteractiveGui` for `VoidForgeGui` with labels, image, procedure-backed button, input/output slots, text field, checkbox, and inventory GUI dimensions | PASS; ordinary MCreator GUI element created and serialized with correct slot IDs/coordinates |
| Component update preservation | create a disposable probe GUI, then update only `labels` | PASS; existing image/button/slot/text-field/checkbox components were preserved while labels were replaced |
| Review-fix slot probes | explicit output slot ID 0 after an automatic input; empty versus nonempty slot updates on a type-0 GUI | PASS; automatic input used ID 1 and explicit output retained ID 0; empty slot edits left type 0 unchanged, while a nonempty slot update enabled inventory type 1 |
| Validation failure surfacing | intentionally pass boolean checkbox `checked` state | PASS; creation returns a validation error instead of adding a corrupt empty GUI element |
| Workspace generation/build | `regenerateCode`, `buildWorkspace`, direct Gradle build with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | PASS; generated screen/menu/block-entity code compiles; `modid-1.0.jar` SHA-256 `0a22a7ef04b2fa87d1cac8b4c68f32a0da6144a3b4be44dfe312e640afba5fef` |
| In-world feature verification | `verifyInWorld` plus corrective RCON force-load/setup and manual GUI interactions | PASS; client joined, GUI opened, crystal interaction placed 4 `guishowcase:void_crystal` items in slot 0, typing entered text in the field, checkbox/button were used, and the button actionbar displayed `Void Forge energized!` |
| RCON proof | `list` and `data get block 0 76 3` | PASS; `/tmp/interactive-gui-rcon-proof.txt` shows one player online and `{count: 4, Slot: 0b, id: "guishowcase:void_crystal"}` in the block inventory |
| Visual proof | ffmpeg x11grab on GPU display `:0` | PASS; `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase/run/logs/evidence/interactive_gui_final_5min.mp4` is h264, 1920x1080, 60 fps, ffprobe duration 306.867 seconds; screenshot corroborates the final GUI |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors`, copied server/client logs | PASS; diagnostics `errorCount=0`; report has no errors, only vanilla command ambiguity warnings; no non-audio mod/plugin exceptions in copied logs |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_interactive_gui.json python3 -u scripts/mcp_test.py matrix` | PASS; 121 ok, 61 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 tools; exact per-tool status parity for all 183 pre-existing tools versus `/tmp/mcp_matrix_results_hud_final.json`; only added tool is `createInteractiveGui` |
| Documentation/schema audit | compare `MCP_FUNCTIONS.md` sections/parameters against live `tools/list` schemas | PASS; 184 live tools, 184 documented tools, 0 missing/stale docs, 0 parameter or required-flag mismatches (`/tmp/interactive_gui_schema_audit.txt`) |

### Evidence paths
- Final verification output: `/tmp/interactive-gui-verify.json`
- RCON proof: `/tmp/interactive-gui-rcon-proof.txt`
- Video: `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase/run/logs/evidence/interactive_gui_final_5min.mp4` (SHA-256 `6d92365ca1f8ab042c18216a043d91562d282b3b4411feddaba2a95637bc76d8`)
- Screenshot: `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase/run/logs/evidence/interactive_gui_final.png` (SHA-256 `a4d73464245391f41badad5e1b99367924591b3a4460b73f600513207c2270ab`)
- Matrix output: `/tmp/mcp_matrix_results_interactive_gui.json`; schema audit: `/tmp/interactive_gui_schema_audit.txt`

Note: the first automated world-setup pass omitted chunk force-loading and therefore returned `That position is not loaded`; corrective live RCON force-load/setup commands were applied before the successful verification. A separate recipe-generation edge case (`Recipe.getOptimisedRecipe()` with empty slots) remains a backlog bug and is not part of this GUI proof.

## Phase 24 — Latest-Stable MCreator Startup Compatibility (2026-12-06)

Environment: Ubuntu/NVIDIA MCreator environment; feature branch `devin/1796591033-latest-mcreator-startup`; latest stable MCreator 2026.3.49611 installed at `/home/ubuntu/repos/MCreator20263` with `/home/ubuntu/repos/mcreator-current` pointing to it.

| Check | Payload / method | Result |
|-------|------------------|--------|
| Latest-stable installer | `scripts/install_latest_mcreator.sh` | PASS; resolved/install verified as MCreator 2026.3.49611, stable manifest `MCreator-Version: 2026.3`, `Build-Date: 49611`, `Build-Is-Snapshot: false`; repeat run was idempotent (`/tmp/install-latest-final-check.txt`, `/tmp/mcreator-20263-manifest.txt`) |
| Generator cache warmer | `scripts/warm_latest_neoforge_cache.sh` | PASS; selected bundled `neoforge-26.3` / NeoForge `26.3.0.99`; `downloadAssets createMinecraftArtifacts compileJava` completed successfully (`/tmp/cache-warmer-20263.log`) |
| Plugin build | `./gradlew jar` | PASS; `BUILD SUCCESSFUL`; built plugin reads the current install manifest and packages `supportedversions: [2026003]` dynamically (`/tmp/mcreator20263-plugin-build7.log`) |
| Plugin/launcher load | install ZIP into `mcreator-current/plugins`, restart on GPU `:0` | PASS; plugin healthy on `:5175`; launcher healthy on `:5176` with `mcreatorRunning=true`, `pluginReady=true`; launcher lists `mcreator-current` version `2026.3.49611` (`/tmp/launcher-20263-proof.json`) |
| Dynamic generator default | `createWorkspace` without explicit `generator` | PASS; probe workspace selected `neoforge-26.3` and recorded `mcreatorVersion=202600349611` |
| Gradle wrapper permission | probe workspace after `.mcreator/setupInfo` appeared | PASS; asynchronous normalizer restored `gradlew` to mode `0755`; matrix workspace wrapper also became executable and log contains `Restored executable permission` |
| Clean feature workspace | create `compat20263` workspace, import block texture, create `CompatStone`, regenerate/build | PASS; `Code regenerated for 1 elements`; direct Gradle build used `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle`; `modid-1.0.jar` exists (`/tmp/mcreator20263-feature-verification.json`) |
| RCON feature verification | `runTestScenario` on clean 2026.3 workspace | PASS server startup/RCON; first placement probe showed unloaded-position responses, corrective force-load proof recorded in `/tmp/mcreator20263-rcon-proof.json` |
| Diagnostics | `generateTestReport`, `diagnoseBuildErrors` on clean workspace | PASS; report `errors=0`, JAR present, no missing texture or recipe parse errors; diagnostics `errorCount=0` |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_mcreator20263_final4.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 tools; exact per-tool parity with `/tmp/mcp_matrix_results_mcreator20263_final2.json` after review fixes; no baseline-passing tool regressed (`/tmp/mcreator20263-matrix-final4.log`) |
| Blueprint workflow | repo blueprint suggestion | PASS locally; exact commands verified before the approval suggestion was sent |
| Visual proof | N/A | Infrastructure/compatibility migration; no Minecraft rendering behavior changed. RCON/server, Gradle, launcher, plugin-load, and full-matrix evidence are the applicable proof. |

### Evidence paths
- Matrix: `/tmp/mcp_matrix_results_mcreator20263_final2.json`; comparison `/tmp/mcreator20263-matrix-compare.txt`; log `/tmp/mcreator20263-matrix-final2.log`
- Feature verification: `/tmp/mcreator20263-feature-verification.json`; RCON proof `/tmp/mcreator20263-rcon-proof.json`
- Launcher proof: `/tmp/launcher-20263-proof.json`; installer proof `/tmp/install-latest-final-check.txt`; manifest `/tmp/mcreator-20263-manifest.txt`
- Compatibility workspace: `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`


### Review-fix verification
- Plugin reinstall preservation: simulated same-release replacement preserved a user-only plugin, dropped a removed bundled generator through the bundled-plugin manifest, preserved a user-created `generator-custom-user.zip` in the legacy no-manifest path, kept the fresh generator, and passed `bash -n`.
- Cache-warmer ownership guard: an unrelated nonempty `CACHE_WARMER_DIR` was refused and preserved, while the real cache warmer prepared `neoforge-26.3` successfully and wrote `.mcreator-mcp-cache-warmer`.
- Resource invalidation: switching `mcreator-current` between 2026.2 and 2026.3 reran `processResources` and regenerated `supportedversions` as `2026002` then `2026003`.

Note: the intentionally invalid matrix workspace can trigger MCreator's modal compilation-error dialog. During the final matrix it had to be dismissed once so workspace restoration could finish; restoration of the disposable chmod probe then failed harmlessly with a warning after all 184 tool results had already been collected. This is harness/UI friction rather than a 2026.3 regression and should be hardened separately.

## Phase 25 — GPL-3.0-or-later License, Provenance, and Packaging Cleanup (2026-12-06)

Environment: same Ubuntu/NVIDIA MCreator 2026.3.49611 environment; feature branch `devin/1796596013-license-provenance-cleanup` (merged in PR #22 as squash commit `a8a2388`); verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`.

| Check | Payload / method | Result |
|-------|------------------|--------|
| License text | compare embedded GPL text in `LICENSE` with `/usr/share/common-licenses/GPL-3` | PASS; exact canonical GPL-3 match, 738 total license-file lines, upstream MIT notice preserved (`/tmp/license-cleanup-legal-validation.txt`) |
| License/provenance documentation | inspect `LICENSE`, `NOTICE`, and `README.md` | PASS; project is GPL-3.0-or-later, upstream provenance says the upstream plugin metadata identifies `modpotato` while the upstream MIT file names Pylo, and no unsupported claim that Pylo authored the upstream plugin remains in active documentation |
| Non-affiliation/trademark notice | inspect `README.md`, `NOTICE`, generated `plugin.json`, and live `listInstalledPlugins` | PASS; user-facing metadata says the integration is independent/unofficial and not affiliated with or endorsed by Pylo; no MCreator logo or image assets were added |
| Plugin build | `./gradlew jar --warning-mode all` | PASS; `BUILD SUCCESSFUL`; no errors and no new warning classes (`/tmp/license-cleanup-build-final.log`) |
| Plugin archive notices | inspect `build/libs/MCreatorMCP.zip` | PASS; archive contains root `LICENSE` whose embedded GPL text exactly matches canonical GPL-3, root `NOTICE`, `licenses/Apache-2.0.txt`, and Jackson's upstream `META-INF/LICENSE`/`META-INF/NOTICE` |
| Plugin metadata | generated `plugin.json` plus live `listInstalledPlugins` | PASS; author is `GalaxyM105 / MCreatorMCP contributors`, website is the GalaxyM105 repository, description includes the unofficial/non-affiliation notice (`/tmp/license-cleanup-installed-plugins.json`) |
| Plugin load | install final ZIP into `/home/ubuntu/repos/mcreator-current/plugins`, restart MCreator on GPU `:0` | PASS; plugin health reached `initialized=true`; live catalog exposed 184 unique tools after workspace load; launcher remained healthy |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_license_cleanup_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 tools; exact per-tool status parity with `/tmp/mcp_matrix_results_mcreator20263_final4.json` (`/tmp/license-cleanup-matrix-compare.txt`) |
| Feature verification | license/provenance/packaging probes plus clean compatibility workspace | PASS; archive/license/metadata checks passed; `generateTestReport` on `compat20263` reported `jarExists=true` and no error entries (`/tmp/license-cleanup-generate-report.json`) |
| Diagnostics | `diagnoseBuildErrors` on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]` (`/tmp/license-cleanup-diagnostics.json`) |
| Visual proof | N/A | Non-runtime legal/documentation/packaging cleanup; no Minecraft rendering behavior changed. Prior GPU visual evidence from PR #20/PR #21 remains applicable, and plugin-load/matrix/server diagnostics are the relevant proof here. |
| Whitespace validation | `git diff --check` | PASS |

### Evidence paths
- Matrix: `/tmp/mcp_matrix_results_license_cleanup_final.json`; comparison `/tmp/license-cleanup-matrix-compare.txt`; log `/tmp/license-cleanup-matrix-final.log`
- Legal validation: `/tmp/license-cleanup-legal-validation.txt`
- Build: `/tmp/license-cleanup-build-final.log`
- Plugin metadata: `/tmp/license-cleanup-installed-plugins.json`
- Report/diagnostics: `/tmp/license-cleanup-generate-report.json`, `/tmp/license-cleanup-diagnostics.json`

Note: the first matrix attempt timed out in `verifyClientLoads` because MCreator's known compilation-error modal blocked the intentionally invalid matrix workspace before it was dismissed. The final matrix rerun used the final packaged plugin and passed with exact per-tool parity; two modal dialogs were dismissed promptly during that run. This remains the previously documented harness/UI friction, not a license-cleanup regression.

## Phase 26 — Provenance Positioning Documentation (2026-12-06)

Environment: documentation-only branch `devin/1796615958-provenance-positioning` (merged in PR #23 as squash commit `4298b91`); no runtime Java, plugin behavior, or generated mod code changed.

| Check | Method | Result |
|-------|--------|--------|
| Wording | inspect `README.md` and `NOTICE` | PASS; docs state the repo began as a fork of `modpotato/MCreatorMCP`, is now maintained as an independent project/repository, and still preserves upstream authorship/attribution/license obligations |
| Whitespace | `git diff --check` | PASS |
| Plugin build | `./gradlew jar` on `devin/1796615958-provenance-positioning` | PASS; `BUILD SUCCESSFUL`; packaged plugin ZIP contains updated root `NOTICE` and `LICENSE` |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and launch MCreator 2026.3 through launcher | PASS; launcher reported `MCreator started` and plugin healthy |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_provenance_docs.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 tools, matching the documented license-cleanup matrix counts; no unexpected exception/connection cascade |
| Diagnostics/visual proof | N/A | Documentation-only wording change; no executable/runtime behavior or visual mod behavior changed. Matrix workspace diagnostics include the expected intentionally invalid-probe errors documented in prior phases |

## Phase 27 — Extension Security Foundation and Tool Disposition Baseline (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796617991-extension-security-foundation` merged in PR #24 as squash commit `bdb2ccb`; no Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Tool disposition baseline | `python3 scripts/generate_tool_disposition.py` | PASS; generated `docs/mcp-tool-disposition.json` and `docs/MCP_TOOL_DISPOSITION.md`; all 184 unique live-catalog tools classified as 82 `remove_duplicate`, 87 `bridge_builtin_extension`, and 15 `companion_automation` |
| Unit tests/build | `./gradlew test jar --console=plain` then `./gradlew jar --console=plain` | PASS; `BUILD SUCCESSFUL`; browser-origin unit tests pass; final jar-only warning output is the pre-existing Gradle deprecation warning class with no new warning class (`/tmp/security-foundation-build.log`, `/tmp/security-foundation-jar-only.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and launch through updated launcher | PASS; launcher reported MCreator started and plugin healthy; live catalog exposed 184 unique tools after workspace load |
| Endpoint security probes | `python3 scripts/test_endpoint_security.py` | PASS; plugin and launcher health/MCP no-origin probes return 200 without CORS permission, validated loopback browser origins receive exact scoped CORS reflection, hostile `Origin: http://evil.example` probes return 403, preflights are handled, and no wildcard CORS header is emitted; 16/16 probes passed (`/tmp/security-reviewfix-endpoint-probes.txt`) |
| Loopback binding | inspect listener for launcher port 5176 | PASS; launcher listener is `127.0.0.1:5176`, not `0.0.0.0` |
| Review fix: disposition generation | `python3 scripts/generate_tool_disposition.py` after review fix | PASS; extension-only Bedrock pack/behavior rows no longer carry incorrect mod-element replacement text; no non-removal row has an `upstreamReplacement`; counts remain 82/87/15 |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_security_foundation_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 tools; exact per-tool parity with `/tmp/mcp_matrix_results_provenance_docs.json` |
| Diagnostics | `diagnoseBuildErrors` on clean compatibility workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat` | PASS; `errorCount=0`, `errors=[]` (`/tmp/security-foundation-diagnostics-report.json`) |
| Visual proof | N/A | Network/security/documentation migration foundation only; no Minecraft rendering, generated mod content, or visual behavior changed |

## Phase 28 — Minimal Built-in MCP Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796619397-builtin-mcp-bridge` merged in PR #25 as squash commit `a3f095e`; verification workspaces `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat` and the isolated matrix workspace. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; bridge metadata unit test passes; only pre-existing Gradle deprecation/compile-note classes appeared (`/tmp/builtin-bridge-build3.log`) |
| Plugin load | install final ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator on GPU `:0` | PASS; launcher reported MCreator started and plugin healthy; legacy endpoint remained available |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; built-in MCP exposed 26 total tools, exactly one `mcpext_` extension tool (`mcpext_extension_info`), no legacy duplicate tools, and invocation returned `workspaceSelected=true` with live workspace metadata (`/tmp/builtin-bridge-script-final-proof.txt`) |
| Built-in MCP disabled mode | set `core.integrations.mcpEnable=false`, restart, then restore `true` | PASS; built-in port was unavailable as expected, legacy plugin endpoint stayed healthy, and re-enabling restored built-in MCP (`/tmp/builtin-bridge-disabled-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_builtin_bridge_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_security_foundation_final.json` (`/tmp/builtin-bridge-matrix-compare.txt`) |
| Diagnostics | `diagnoseBuildErrors` and `generateTestReport` on clean compatibility workspace | PASS; diagnostics `errorCount=0`, `errors=[]`; report had `jarExists=true` and only pre-existing vanilla/offline-mode warnings (`/tmp/builtin-bridge-clean-diagnostics.txt`) |
| Visual proof | N/A | MCP integration infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed |

Note: two cold-start matrix attempts failed before tool execution because MCreator's generator cache was still empty (`Unknown generator 'neoforge-26.3'. Available:`). Opening the compatibility workspace first loaded generator metadata and the final matrix then completed. At matrix completion, workspace restoration timed out even though all 184 results had been collected; manual `openWorkspace` immediately rebound to the already-open compatibility workspace. This is the previously observed harness/UI friction, not a bridge regression.

## Phase 29 — Built-in MCP Validation and Diagnostics Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796621386-builtin-diagnostics-bridge` merged in PR #26 as squash commit `5255382`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_hdqk74o6/matrix_workspace_39535b29`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; diagnostics metadata unit tests pass; only pre-existing Gradle deprecation/compile-note classes appeared (`/tmp/diagnostics-bridge-build-final.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator on GPU `:0` | PASS; launcher reported MCreator started and plugin healthy; legacy endpoint remained available; built-in MCP exposed the new extension tools |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; built-in MCP exposed 28 total tools, exactly three `mcpext_` extension tools, no legacy duplicate tools, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/diagnostics-bridge-script-proof.txt`) |
| Positive diagnostics execution | invoke `mcpext_validate_workspace` and `mcpext_diagnose_build_errors` through `http://localhost:3025/mcp` | PASS; validation returned `valid=true`, `warningCount=0`, `automaticCorrectionCount=0`; default/DEBUG log scans returned `errorCount=0`; an over-limit `lines=5000` request was clamped and scanned the available 79 lines (`/tmp/diagnostics-bridge-runtime-final-proof.txt`) |
| Negative validation execution | create an item referencing a valid texture, externally remove that texture, invoke `mcpext_validate_workspace`, then delete the probe item | PASS; validation changed from clean to `valid=false` with `MissingTextureProbe: missing texture negativeprobe`, and returned to clean after probe cleanup (`/tmp/diagnostics-bridge-negative-validation-proof.txt`) |
| MCP schema/annotations | inspect built-in `tools/list` | PASS; `mcpext_diagnose_build_errors` exposes typed nullable enum values `LATEST`, `DEBUG`, `GRADLE`, `CLIENT` and `readOnlyHint=true`; `mcpext_validate_workspace` exposes `readOnlyHint=false` because MCreator validation can apply automatic corrections |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_diagnostics_bridge_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_builtin_bridge_final.json` (`/tmp/diagnostics-bridge-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors` plus direct log scan on clean compatibility workspace | PASS; diagnostics `errorCount=0`, `errors=[]`; direct scan found zero `ERROR` and zero `Exception` lines in `run/logs/latest.log`; `generateTestReport` produced a report with `jarExists=true` and only pre-existing vanilla/offline-mode warnings before MCP text truncation (`/tmp/diagnostics-bridge-final-diagnostics.txt`) |
| Visual proof | N/A | MCP integration/diagnostics infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Note: matrix workspace restoration again timed out after all 184 results had been collected, but manual `openWorkspace` immediately rebound to the already-open compatibility workspace. This is the previously documented harness/UI friction, not a diagnostics-bridge regression. A first negative-validation attempt also demonstrated upstream's intended workspace-selection semantics: built-in MCP tools operate on the workspace explicitly selected with MCreator's MCP status-bar button, not necessarily the legacy endpoint's most recently opened window. The final negative proof therefore used the selected compatibility workspace directly.

## Phase 30 — Built-in MCP Element Folder Organization Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796622804-builtin-folder-tools` / PR #27; verification workspace `/tmp/mcp_folder_probe_workspace`; regression restoration workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_5zl1ok4u/matrix_workspace_17ac1909`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; folder-tool metadata unit tests pass; only pre-existing Gradle deprecation/compile-note classes appeared (`/tmp/folder-tools-build-final.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator with the probe workspace as the first/selected built-in MCP workspace | PASS; launcher reported MCreator started and plugin healthy; legacy endpoint remained available; built-in MCP exposed six extension tools |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; built-in MCP exposed 31 total tools, exactly six `mcpext_` extension tools, no legacy duplicate tools, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/folder-tools-script-proof.txt`) |
| Typed schemas | inspect built-in `tools/list` | PASS; list tool is read-only; create/move tools are mutating but non-destructive; `folderName` and `elementNames` are required; `elementNames` is a typed array; nullable root paths are documented (`/tmp/folder-tools-runtime-proof.txt`) |
| Positive folder execution | create root/nested folders, list the tree, move `FolderProbeItem` into the nested folder, then move it back to root | PASS; paths `~/MCPFolderProbe` and `~/MCPFolderProbe/NestedProbe` were created and listed; both valid moves returned `movedCount=1` (`/tmp/folder-tools-runtime-proof.txt`) |
| Safety/idempotence execution | create an existing folder again and attempt to move a missing element | PASS; duplicate folder returned `created=false`, `alreadyExisted=true`; missing-element input failed before mutation with `Elements not found: missing_element_probe` (`/tmp/folder-tools-runtime-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_folder_tools_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_diagnostics_bridge_final.json` (`/tmp/folder-tools-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors` plus direct log scan on clean compatibility workspace | PASS; diagnostics `errorCount=0`, `errors=[]`; direct scan found zero `ERROR` and zero `Exception` lines in `run/logs/latest.log`; `generateTestReport` produced a report with `jarExists=true` and only pre-existing vanilla/offline-mode warnings before MCP text truncation (`/tmp/folder-tools-final-diagnostics.txt`) |
| Visual proof | N/A | MCP workspace-organization infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Note: matrix workspace restoration again timed out after all 184 results had been collected, but manual `openWorkspace` immediately rebound to the already-open compatibility workspace. This is the previously documented harness/UI friction, not a folder-tool regression. An initial attempt to reuse a prior matrix workspace for runtime proof hit MCreator's expected missing Bedrock generator/plugin-feature guard because that workspace contains Bedrock element types; the final proof used a fresh disposable NeoForge workspace instead.

### Post-review EDT critical-section fix

Devin Review correctly identified a narrow IDE race in the original implementation: a destination folder could theoretically be deleted after it was resolved but before move mutation ran on the Swing event thread, causing MCreator's `setParentFolder` fallback to assign elements to root while the MCP result still reported the deleted destination. Commit `6600536` fixes the root cause for both create and move operations by resolving folders, prevalidating elements, and mutating workspace state inside the same Swing event-thread critical section.

Post-fix verification:

- Build: PASS (`./gradlew test jar --console=plain`, `/tmp/folder-tools-reviewfix-build.log`)
- Runtime folder proof: PASS (`/tmp/folder-tools-runtime-reviewfix-proof.txt`); move into nested folder, all-or-nothing missing-element validation, move back to root, and folder-tree query all returned the expected states
- Matrix: PASS (`/tmp/mcp_matrix_results_folder_reviewfix_final.json`): 123 ok / 59 expected validation or prerequisite errors / 2 intentional skips / 0 exceptions across all 184 legacy tools
- Matrix comparison: PASS (`/tmp/folder-tools-reviewfix-matrix-compare.txt`): `EXACT_PER_TOOL_PARITY` with `/tmp/mcp_matrix_results_diagnostics_bridge_final.json`
- Diagnostics: PASS (`/tmp/folder-tools-reviewfix-final-diagnostics.txt`); compatibility workspace `errorCount=0`, zero `ERROR` and zero `Exception` matches in `run/logs/latest.log`
- The first post-fix matrix run had two infrastructure timeouts in `verifyServerLoads` and `verifyClientLoads` caused by the intentionally invalid accumulated matrix datapack/server startup state, not by the folder bridge. The clean rerun completed with exact parity.

## Phase 31 — Built-in MCP Backup and History Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796625327-builtin-backup-history` / PR #28; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_k6lxfxlc/matrix_workspace_6f5a84b8`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; backup/history metadata unit tests pass; only pre-existing Gradle deprecation/compile-note classes appeared (`/tmp/backup-history-build-final.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator with the compatibility workspace selected | PASS; plugin healthy; legacy endpoint remained available; built-in MCP exposed ten extension tools |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 35 total tools, exactly ten `mcpext_` tools, no legacy duplicates, required typed `elementName`, and destructive annotation on restore (`/tmp/backup-history-script-proof.txt`) |
| Backup/history execution | create a probe block, create/list checkpoints, repeat a no-change checkpoint, edit a definition-only property, restore, and inspect elements | PASS; real checkpoint created and listed; no-change attempt returned `created=false`, `noChanges=true`; restore reverted `CompareProbeBlock` hardness from `9.0` to `1.0`, upstream `Before revert`/`Reverted to:` safety checkpoints were listed, and cleanup left only `CompatStone` (`/tmp/backup-history-runtime-reviewfix-proof.txt`) |
| Local-history comparison | compare `CompareProbeBlock` before/after changing only its `hardness` definition property | PASS; returned `differenceCount=1` with `/definition/hardness changed: 1.0 -> 9.0`, proving definition-only edits are detected; missing element returned validation error (`/tmp/backup-history-runtime-reviewfix-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_backup_history_reviewfix_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_diagnostics_bridge_final.json` (`/tmp/backup-history-reviewfix-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors` plus direct log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, zero `ERROR` and zero `Exception` matches in `run/logs/latest.log` (`/tmp/backup-history-reviewfix-final-diagnostics.txt`) |
| Visual proof | N/A | MCP backup/history infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Review fixes: `7fdeb45` requires a verified pre-revert safety checkpoint before destructive restore; `e35e040` compares full element definitions from local-history commits; `d5b41aa` reports definition paths directly as `/definition/<field>`; `c91e99d` fails closed if local-history working-tree status cannot be inspected; `4cfe1b1` constrains comparisons to metadata-backed plain element names inside the workspace elements folder; `0747375` reads historical workspace metadata independent of workspace-file renames; `b16db95` prefers the active workspace filename and rejects ambiguous multi-workspace checkpoints. Runtime probes rejected `../CompatStone` traversal input and an orphan definition file, and a copied workspace renamed from `compat20263.mcreator` to `renamedprobe.mcreator` successfully compared `CompatStone` against a pre-rename checkpoint (`/tmp/backup-history-rename-probe.txt`).

Note: matrix workspace restoration again timed out after all 184 results had been collected, but manual `openWorkspace` immediately rebound to the already-open compatibility workspace. This is the previously documented harness/UI friction, not a backup/history regression. Custom backup labels currently appear in MCreator local history with a `local_history.checkpoint.` prefix because upstream `HistoryManager` expects localization keys; this cosmetic upstream-API limitation is documented in `MCP_FUNCTIONS.md`.

## Phase 32 — Built-in MCP Localization Metadata Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796628904-builtin-localization`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_vuwpm9g1/matrix_workspace_62990313`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; localization metadata unit tests pass; only pre-existing Gradle deprecation output appeared (`/tmp/localization-build.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator with the compatibility workspace selected | PASS; plugin healthy; legacy endpoint remained available; built-in MCP exposed thirteen extension tools |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 38 total tools, exactly thirteen `mcpext_` tools, no legacy duplicates, required typed localization fields present, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/localization-script-proof.txt`) |
| Localization execution | add `fr-FR`, repeat `fr_fr`, try unsupported `xx_zz`, set/read canonical and locale-specific localization keys, then restore the workspace | PASS; first add copied `en_us` with `created=true`; repeat returned `created=false`/`alreadyExisted=true`; unsupported locale returned validation error; `en_us` read back `Hello MCP`; `fr_fr` read back `Bonjour MCP`; missing `es_es` returned validation error; cleanup restored one `en_us` key only (`/tmp/localization-runtime-proof.txt`) |
| MCP schema/annotations | inspect built-in `tools/list` and unit tests | PASS; `mcpext_get_localizations` is read-only; `mcpext_add_language` and `mcpext_set_localization` are mutating non-destructive; `languageCode`, `key`, and `value` required fields are exposed correctly |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_localization_reviewfix_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_diagnostics_bridge_final.json` (`/tmp/localization-reviewfix-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors` plus direct log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, zero `ERROR` and zero `Exception` matches in `run/logs/latest.log`; compatibility workspace contains only `CompatStone` (`/tmp/localization-reviewfix-final-diagnostics.txt`) |
| Visual proof | N/A | MCP localization metadata infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Note: matrix workspace restoration again warned after all 184 results had been collected because the harness passed the workspace directory rather than the `.mcreator` file; manual `openWorkspace` with the full file path immediately rebounded to the already-open compatibility workspace. This is the previously documented harness/UI friction, not a localization regression.


### Post-review legacy locale-resolution fix

Devin Review correctly identified that a legacy/noncanonical workspace language key such as `pt_BR` was listed but could not be targeted through normalized input (`pt_br`/`pt-br`), causing reads/writes/copies to miss the stored translations and repeated adds to create a parallel canonical map. Commit `a38f044` resolves existing locale keys case/separator-insensitively while preferring exact canonical keys and rejecting ambiguous variants instead of guessing.

Post-fix verification:

- Build/unit tests: PASS (`./gradlew test jar --console=plain`, `/tmp/localization-reviewfix-build.log`); unit tests cover exact-canonical precedence, uppercase legacy lookup, and ambiguous-variant rejection
- Runtime proof: PASS (`/tmp/localization-legacy-locale-proof.txt`); after creating legacy `pt_BR` through the legacy endpoint, `mcpext_get_localizations` with `pt_br` returned the stored `pt_BR` map, `mcpext_set_localization` with `pt-br` updated `pt_BR`, repeated `mcpext_add_language pt_br` returned `alreadyExisted=true` without creating lowercase `pt_br`, and `copyFrom=pt_BR` copied the legacy map into new canonical `de_de`; cleanup restored only original `en_us` state
- Matrix: PASS (`/tmp/mcp_matrix_results_localization_reviewfix_final.json`); 123 ok / 59 expected validation or prerequisite errors / 2 intentional skips / 0 exceptions across all 184 legacy tools, with exact per-tool parity (`/tmp/localization-reviewfix-matrix-compare.txt`)
- Diagnostics: PASS (`/tmp/localization-reviewfix-final-diagnostics.txt`); compatibility workspace `errorCount=0`, `errors=[]`, zero `ERROR`/`Exception` log matches, and only `CompatStone` remains

## Phase 33 — Built-in MCP Workspace Settings and Mod API Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611; feature branch `devin/1796630974-builtin-settings-mods`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_81zi3h_y/matrix_workspace_b2bdf19d`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; metadata unit tests pass (`/tmp/settings-build.log`) |
| Plugin load/bridge | install rebuilt ZIP, restart MCreator, run `scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 44 built-in tools total, exactly 19 `mcpext_` tools, no legacy duplicates, typed settings/API fields present, `workspaceSelected=true` |
| Runtime proof | settings patch/no-op/negative validation plus `mcreator_link` enable/list/disable cycle | PASS; typed settings changed and upstream `query_workspace` read them back; repeated patch returned `changed=false`; empty version and unknown API returned validation errors; uppercase `MCREATOR_LINK` canonicalized, enabled, disabled, and restored disabled (`/tmp/settings-runtime-proof.txt`) |
| Application metadata | `mcpext_list_installed_plugins`, `mcpext_list_recent_workspaces` | PASS; plugin list included MCreatorMCP/MCreator Link metadata and recent-workspace list contained the compatibility workspace |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_settings_round2_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity (`/tmp/settings-round2-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors`, `generateTestReport`, plus direct plugin-error log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, only `CompatStone` remains; matrix-triggered legacy validation/prerequisite errors are expected regression probes (`/tmp/settings-round2-final-diagnostics.txt`) |
| Visual proof | N/A | MCP workspace settings/metadata infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Note: matrix workspace restoration again warned after all results because the harness passes the workspace directory rather than the `.mcreator` file; manual open with the full file path rebounded successfully. This is documented harness friction, not a settings regression.


### Post-review settings safety fixes

Devin Review found four real edge cases. Fixes were verified before merge:

- Nested package moves are rejected before mutation; `net.mcreator.compat20263` to `net.mcreator.compat20263.inner` returned an error and left settings unchanged.
- Workspaces containing code-locked elements fail closed before package/API refactoring; the locked probe returned in 0.09 seconds, left dependencies unchanged, and `mcpext_extension_info` remained responsive (`/tmp/settings-reviewfix-lock-validation-proof.txt`).
- Java package validation now uses `SourceVersion.isName`; `com.example.class` was rejected without mutation.
- API toggles now preserve unrelated raw saved dependency IDs. The runtime probe injected `unavailable_review_api` through the legacy endpoint, confirmed it survived `mcreator_link` enable/disable, and confirmed disabling `unavailable_review_api` removed only that ID (`/tmp/settings-reviewfix-api-preservation-proof.txt`).

Post-fix verification: `./gradlew test jar --console=plain` passed; the built-in bridge script passed with 44 total/19 extension tools and no legacy duplicates (`/tmp/settings-round2-script-proof.txt`); the final full matrix had exact per-tool parity at 123 ok / 59 expected errors / 2 intentional skips / 0 exceptions across all 184 legacy tools (`/tmp/settings-round2-matrix-compare.txt`); final diagnostics passed with zero `MCreatorMCP` plugin error lines and only unlocked `CompatStone` remaining (`/tmp/settings-round2-final-diagnostics.txt`).

Second-round review hardening also passed: `com.exa\u0000mple` was rejected before mutation; a saved uppercase `MCREATOR_LINK` remained preserved and inactive after a no-op disable, while explicit enable canonicalized only the target dependency; final state was clean (`/tmp/settings-reviewfix-round2-proof.txt`). The final matrix/bridge/diagnostics evidence uses `/tmp/settings-round2-matrix-compare.txt`, `/tmp/settings-round2-script-proof.txt`, and `/tmp/settings-round2-final-diagnostics.txt`.

## Phase 34 — Built-in MCP Workspace Lifecycle Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796635451-builtin-workspace-create`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_493ttaig/matrix_workspace_14eb509e`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; lifecycle metadata unit tests pass (`/tmp/workspace-create-reviewfix-final-build.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin healthy; legacy endpoint exposes 184 tools; built-in MCP responds on `localhost:3025` |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 47 total tools, exactly 22 `mcpext_` tools, no legacy duplicates, required typed lifecycle fields present, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/workspace-create-reviewfix-final-bridge-proof.txt`) |
| Generator metadata | `mcpext_list_generators` through built-in MCP | PASS; returned seven generators including `neoforge-26.3` with typed flavor/version/status metadata (`/tmp/workspace-create-runtime-final-proof.txt`) |
| Workspace creation | `mcpext_create_workspace` with explicit/default generators and negative mod-ID cases | PASS; explicit and default creation selected `neoforge-26.3`, wrote expected `.mcreator` files, defaulted packages/mod names, and rejected one-character/uppercase mod IDs (`/tmp/workspace-create-runtime-final-proof.txt`) |
| Workspace opening | `mcpext_open_workspace` against the already-open compatibility workspace by folder where folder/file names differ | PASS; returned `opened=true`, `alreadyOpen=true`, and `workspaceSelectedForMcp=true`; hidden `.mcreator` metadata is ignored, missing-plugin preflights fail fast without stalling the MCP worker, and creation write failures are reported as errors (`/tmp/workspace-create-reviewfix-runtime-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_workspace_create_reviewfix_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_diagnostics_bridge_final.json` (`/tmp/workspace-create-reviewfix-final-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors`, `generateTestReport`, `listModElements`, plus direct plugin-error log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, and only `CompatStone` remains (`/tmp/workspace-create-reviewfix-final-diagnostics.txt`) |
| Visual proof | N/A | MCP generator metadata/workspace lifecycle infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Review-fix verification: `mcpext_open_workspace` preflights workspaces without invoking MCreator's interactive recovery/migration/missing-plugin prompts; a missing-API probe failed in 0.003 seconds and an unrelated built-in MCP call answered in 0.001 seconds immediately afterward. Folder/workspace-file name mismatches now resolve only real `.mcreator` files in both the built-in bridge and legacy endpoint; the legacy folder probe returned `Rebound MCP server to already-open workspace` (`/tmp/workspace-create-legacy-folder-proof.txt`). Workspace creation verifies that a non-empty file reached disk, and an unwritable destination correctly errors (`/tmp/workspace-create-reviewfix-runtime-proof.txt`). The final matrix restored the compatibility workspace by folder without the earlier harness warning.


## Phase 35 — Built-in MCP Workspace Archive Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796643323-builtin-workspace-archive`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_9abpkj52/matrix_workspace_ea886f95`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; archive metadata unit tests pass (`/tmp/workspace-archive-build.log`) |
| Plugin load | install rebuilt ZIP into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin healthy; built-in MCP responds on `localhost:3025` |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 49 total tools, exactly 24 `mcpext_` tools, no legacy duplicates, archive schemas expose required typed fields, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/workspace-archive-final-bridge-proof.txt`) |
| Export archive | `mcpext_export_workspace` default and `includeRunDir=true` | PASS; non-empty ZIPs created; default archive contained `compat20263.mcreator` but no `.mcreator/`, `build/`, `run/`, or `runs/` entries; run-inclusive archive contained run files and still excluded metadata; existing output and inside-workspace output were rejected (`/tmp/workspace-archive-runtime-proof.txt`, `/tmp/workspace-archive-include-run-proof.txt`) |
| Import archive | `mcpext_import_workspace` positive and negative fixtures | PASS; normal import recreated workspace file/content; nonempty targets and multi-workspace ZIPs were rejected before extraction; a zip-slip entry was skipped and did not write outside the target (`/tmp/workspace-archive-runtime-proof.txt`) |
| Import/open integration | `mcpext_import_workspace` with `openWorkspace=true` | PASS; imported copy opened in a separate MCreator window, `workspaceSelectedForMcp=false` was reported honestly, and the compatibility workspace remained selected (`/tmp/workspace-archive-open-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_workspace_archive_final.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools (`/tmp/workspace-archive-final-matrix.log`) |
| Diagnostics | legacy `diagnoseBuildErrors`, `generateTestReport`, `listModElements`, plus direct plugin-error log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, only `CompatStone` remains, and `workspaceSelected=true` (`/tmp/workspace-archive-final-diagnostics.txt`) |
| Visual proof | N/A | MCP workspace archive infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Regression-harness note: the first archive matrix produced a single `verifyServerLoads` RPC timeout because the tool's own polling budget is 120 seconds and the harness deadline was also exactly 120 seconds. The harness now allows 150 seconds for `verifyServerLoads`/`verifyClientLoads`; the rerun passed with zero exceptions. The VM restart wiped the prior `/tmp` baseline JSON, so exact file-based per-tool comparison could not be rerun; aggregate parity with the documented baseline is exact, and the production diff does not modify legacy endpoint service implementations (`/tmp/workspace-archive-matrix-compare.txt`).


## Phase 36 — Built-in MCP Element Lifecycle Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796645243-builtin-element-lifecycle`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_7agd6408/matrix_workspace_22250189`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; lifecycle metadata plus localization/resource-token regression unit tests pass (`/tmp/element-lifecycle-final13-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `e615de21a5a13e0fd353ec0968de62722a5258ebb3839a28d95f712f3787b742` into `/home/ubuntu/repos/mcreator-current/plugins` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 53 total tools, exactly 28 `mcpext_` tools, no legacy duplicates, all four lifecycle schemas expose required typed fields, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/element-lifecycle-final13-bridge.txt`) |
| Clone element | `mcpext_clone_element`, file inspection, localization probes, upstream build | PASS; locked-source cloning copied a manual JSON edit, retargeted generated Java class/constructor identifiers and definition-owned registry constants atomically, plus exact/path resource locations, preserved an unrelated vanilla `Blocks.STONE` reference, compiled successfully through MCreator, cloned distinct regular/splash potion labels correctly, and returned `codeLocked=true` (`/tmp/element-lifecycle-final13-runtime.log`) |
| Rename element | `mcpext_rename_element` and reference/no-op probes | PASS; unreferenced `CloneStone` became `RenamedStone`, old generated source was removed, upstream readback found only the new element, custom translations moved to renamed keys, hidden drop/locked-code references were rejected, and same-name rename returned `alreadyNamed=true` without mutating (`/tmp/element-lifecycle-runtime-proof.txt`, `/tmp/element-lifecycle-edge-proof.txt`, `/tmp/element-lifecycle-finalfix-smoke.txt`) |
| Export/import element | canonical JSON round-trip plus negative fixtures | PASS; exported JSON contained `_fv`, `_type`, and `definition`; import normalized/generated `ImportStone`, duplicate imports and malformed JSON were rejected, locked-code portable export failed closed because manual code cannot be represented, and cleanup restored one `CompatStone` (`/tmp/element-lifecycle-runtime-proof.txt`, `/tmp/element-lifecycle-edge-proof.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/mcp_matrix_results_element_lifecycle_final13.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool parity with `/tmp/mcp_matrix_results_workspace_archive_final.json` (`/tmp/element-lifecycle-final13-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors`, `generateTestReport`, `listModElements`, plus direct plugin-error log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, only `CompatStone` remains, and `workspaceSelected=true` (`/tmp/element-lifecycle-final13-diagnostics.txt`) |
| Visual proof | N/A | MCP element lifecycle infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Design note: portable element JSON is definition-only. Because manually edited code in a code-locked element cannot be represented by that JSON, `mcpext_export_element` rejects code-locked elements rather than creating an import file that would silently lose code. In-workspace locked cloning remains supported because it copies generated source files directly. Locked-code retargeting is deliberately definition-aware and atomic: generated registry constants are rewritten only for base types/companion artifacts actually produced by the element definition, while unrelated vanilla/shared constants and non-owned resource paths are preserved.

## Phase 37 — Built-in MCP Batch Element Lifecycle Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796658126-builtin-batch-lifecycle`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace `/tmp/mcp_matrix_probe_8weogeda/matrix_workspace_d36f5320`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; literal replacement, regex groups, recursive object/array replacement, protected identity/XML fields, invalid regex fail-closed behavior, noncanonical no-op handling, Java-comment stripping, holder-import resolution, and text-block/line-ending regression tests pass (`/tmp/pr34-final5-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `e2883ac5d153b5e4cd22ebb196c68483ffb0864452cad110cf75549189a804bf` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 57 total tools, exactly 32 `mcpext_` tools, no legacy duplicates, nested batch mapping schemas expose required fields, destructive annotations are present, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr34-final5-bridge-after-matrix.txt`) |
| Batch clone/rename | `mcpext_clone_elements` / `mcpext_rename_elements` positive and negative runtime probes | PASS; two-clone/two-rename batches succeeded; duplicate clone targets were prevalidated without mutation; canonical upstream readback matched (`/tmp/pr34-final5-runtime.log`) |
| Batch delete | hidden-reference and batch-internal-reference probes | PASS; deleting only referenced `DeleteTarget` was rejected with `DeleteConsumer` named, while deleting both together returned `deleteCount=2` and both upstream readbacks reported not found (`/tmp/pr34-final5-runtime.log`) |
| Search and replace | literal dry-run/apply/restore, localization replacement, and regex capture probes | PASS; dry run matched without mutation; canonical `destroyTool` changed `pickaxe`→`axe` and restored; localization value changed without key mutation; regex `pick(axe)`→`$1` produced valid `axe` output (`/tmp/pr34-final5-runtime.log`, `/tmp/pr34-final5-regex.log`) |
| Locked/custom Java reference scanning | runtime probes for namespaced collisions, hidden references, comments, holder qualification, text blocks, and line endings | PASS; vanilla constants/imports did not block unrelated deletion, while mod-qualified, custom-holder, commented-import, escaped-text-block, and carriage-ending references correctly blocked deletion (`/tmp/pr34-final5-reviewfix.log`, `/tmp/pr34-final5-review2.log`, `/tmp/pr34-final5-review3.log`, `/tmp/pr34-final5-review4.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr34-final5-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/mcp_matrix_results_batch_lifecycle_final4.json` (`/tmp/pr34-final5-matrix-compare.txt`) |
| Diagnostics | legacy `diagnoseBuildErrors`, `generateTestReport`, `listModElements`, `mcpext_extension_info`, plus direct plugin-error log scan on clean compatibility workspace | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, only `CompatStone` remains, and `workspaceSelected=true` (`/tmp/pr34-final5-diagnostics.txt`) |
| Visual proof | N/A | MCP element lifecycle/text-maintenance infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Atomicity note: batch clone/rename input validation happens before mutation, including target-name and same-type registry collisions. Execution rollback removes completed clones or reverse-renames completed renames where possible. Successful rollback restores the pre-batch localization snapshot; incomplete rollback is reported explicitly and does not discard live localization state needed by elements that could not be rolled back.


## Phase 38 — Built-in MCP Validation and Code Regeneration Bridge (2026-12-07 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796669296-builtin-maintenance-tools`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated final matrix workspace recorded in `/tmp/pr35-reviewfix2-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; no new warnings relative to the PR #34 baseline (`/tmp/pr35-reviewfix2-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `f37125bd27adb62c6846f2d0823b02818b3b660196c90c25bd955d287760cf4b` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 59 total tools, exactly 34 `mcpext_` tools, no legacy duplicates, `elementName` is required for `mcpext_validate_element`, and `mcpext_regenerate_code` is marked destructive (`/tmp/pr35-reviewfix2-bridge.txt`) |
| Single-element validation | `mcpext_validate_element` positive/missing/corrupted probes | PASS; clean `CompatStone` returned `valid=true`; missing element failed closed; deliberate legacy-corrupted `customDrop=CUSTOM:MissingThing` returned `valid=false` with the invalid reference warning (`/tmp/pr35-reviewfix2-runtime.log`, `/tmp/pr35-reviewfix2-customdrop-validation.log`) |
| Workspace validation regression | `mcpext_validate_workspace` with the same corrupted probe | PASS; workspace-level validation also reported `ValidationWorkspaceProbe: invalid reference CUSTOM:MissingThing in customDrop` and cleanup restored one `CompatStone` (`/tmp/pr35-reviewfix2-customdrop-validation.log`) |
| Blockly reference provenance | literal `CUSTOM:MissingThing` text, selector reference, mixed literal+selector, and root-level selector probes | PASS; literal text validated clean, while selector and root-level references still returned broken-reference warnings (`/tmp/pr35-reviewfix2-literal-probe.log`, `/tmp/pr35-reviewfix2-reference-edge-probe.log`) |
| Malformed Blockly XML validation | procedure XML missing closing tags with a broken selector inside | PASS; element and workspace validation returned `valid=false` with `malformed Blockly XML in procedurexml` instead of silently passing (`/tmp/pr35-reviewfix2-malformed-probe.log`) |
| Regeneration fail-closed preflight | clone element, save workspace, corrupt its definition, restart, invoke `mcpext_regenerate_code` | PASS; regeneration failed before file deletion, existing generated output stayed present, cleanup restored successful regeneration (`/tmp/pr35-reviewfix-preflight-probe.log`) |
| Headless regeneration | `mcpext_regenerate_code` on the one-element compatibility workspace | PASS; returned `success=true`, `regeneratedCount=1`, `elementCount=1`, empty `regenerationErrors`, no `baseGenerationError`, and `buildStarted=false`; generated files remained present after regeneration; locked-code probes returned `regeneratedCount=0`/`lockedElementCount=1` then restored unlocked regeneration, and the regenerated workspace built successfully with Gradle (`/tmp/pr35-reviewfix2-runtime.log`, `/tmp/pr35-reviewfix2-locked-runtime.log`, `/tmp/pr35-reviewfix2-workspace-build.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr35-reviewfix2-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr35-reviewfix-matrix.json` (`/tmp/pr35-reviewfix2-matrix-compare.txt`) |
| Diagnostics | final clean regeneration, legacy `diagnoseBuildErrors`, `generateTestReport`, `listModElements`, plus plugin-error log scan | PASS; `errorCount=0`, `errors=[]`, `generateTestReport` succeeded, zero `MCreatorMCP` plugin error log lines, only `CompatStone` remains, and `workspaceSelected=true` (`/tmp/pr35-reviewfix2-diagnostics.txt`) |
| Visual proof | N/A | MCP validation/code-maintenance infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: canonical `mod_element_definition PATCH` normalizes an invalid block `customDrop` back to empty, so the broken-reference probe deliberately uses the legacy `updateElementProperties` endpoint to create a corrupted in-memory state. That is the class of preexisting/corrupted workspace data the diagnostics extension is intended to detect; it is not a bypass used for normal editing.

## Phase 39 — Built-in MCP Workspace Metadata Bridge (2026-12-08 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796733458-builtin-metadata-tools`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace recorded in `/tmp/pr36-reviewfix-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; no new warnings relative to the PR #35 baseline (`/tmp/pr36-reviewfix-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `eab65f46914d57fd0e1ded375ecf7bf3fc444c8da98c2f24a76c200d59941588` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr36-reviewfix-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 63 total tools, exactly 38 `mcpext_` tools, no legacy duplicates, typed variable/tag/creative-tab schema checks passed, `mcpext_delete_tag` is destructive, and `mcpext_list_creative_tabs` is read-only (`/tmp/pr36-reviewfix-bridge.txt`) |
| Variable update | canonical upstream `variable` fixture plus `mcpext_update_variable` positive/negative probes | PASS; scope/value update returned exact updated fields; invalid number, blank type, and unsupported `LOCAL` scope failed before mutation; conversion to string preserved explicit `hello`; explicit empty string updated string initial value to `""` (`/tmp/pr36-reviewfix-runtime.log`) |
| Tag deletion | canonical upstream `tag` fixture, headless regeneration, then `mcpext_delete_tag` | PASS; regeneration materialized `data/minecraft/tags/block/metadata_probe.json`; deletion returned `entriesRemoved=2`, removed the workspace tag, and deleted the generated file; missing/read-only/generator-managed tag inputs failed closed, and exact/canonical mod namespace aliases were deleted independently (`/tmp/pr36-reviewfix-runtime.log`) |
| Creative-tab ordering | canonical `mod_element_definition` tab fixture plus cloned blocks assigned through canonical element patches | PASS; explicit order update returned `changed=true`; repeat returned `changed=false`; listing reflected `[TabOrderProbeB, TabOrderProbeA]`; duplicate, unassigned, incomplete, and unknown inputs failed before mutation; empty array cleared the ordering override (`/tmp/pr36-reviewfix-runtime.log`) |
| Workspace restoration | delete probe elements, query workspace, regenerate, direct Gradle build | PASS; only `CompatStone` remained, regeneration returned `success=true`, and the compatibility workspace built successfully (`/tmp/pr36-reviewfix-runtime.log`, `/tmp/pr36-reviewfix-workspace-build.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr36-reviewfix-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips across all 184 legacy tools; exact per-tool status parity with `/tmp/pr35-reviewfix2-matrix.json` (`/tmp/pr36-reviewfix-matrix-compare.txt`) |
| Diagnostics | workspace validation, legacy `diagnoseBuildErrors`, `generateTestReport`, extension info, and plugin-error log scan | PASS; `valid=true`, `errorCount=0`, report generated, `workspaceSelected=true`, zero plugin error lines (`/tmp/pr36-reviewfix-diagnostics.txt`) |
| Visual proof | N/A | MCP metadata/workspace infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: creative-tab membership is intentionally not mutated by `mcpext_update_creative_tab_order`; probes assign membership through canonical `mod_element_definition PATCH` first, and the ordering tool rejects unassigned and incomplete elements before mutation.

## Phase 40 — Built-in MCP HUD Overlay and Interactive GUI Helpers (2026-12-08 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796735748-builtin-gui-overlay-tools`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace recorded in `/tmp/pr37-aliasfix-matrix.log`. This section records the post-review-fix plugin build `a0700be`.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; GUI/overlay tool metadata and nullable-array schema tests pass; no new warning categories relative to the PR #36 baseline (`/tmp/pr37-aliasfix-final-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `d09198927b88d7f3a132b1f0ca3aea64f2f319972b05a067048c8fdca3888538` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr37-aliasfix-final-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 65 total tools, exactly 40 `mcpext_` tools, no legacy duplicates, quick-label anchor schema present, nullable `inputSlots` schema correct, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr37-aliasfix-bridge.txt`) |
| HUD overlay creation | `mcpext_create_hud_overlay` quick/rich positive and negative probes | PASS; 20/20 main runtime probes passed. Quick centered label creation succeeded; rich overlay with screen texture, explicit `HIGH` priority, and logic display condition succeeded; canonical readback preserved components and condition; duplicate names, missing textures/procedures, invalid colors, non-procedure references, and non-logic procedures were rejected before mutation (`/tmp/pr37-aliasfix-runtime.log`) |
| Interactive GUI creation | `mcpext_create_interactive_gui` rich/quick/collision positive and negative probes | PASS; nine-component rich GUI creation succeeded with width 220, height 190, slots, text field, checkbox, and procedures; snake-case `compat_stone` normalized to `CUSTOM:CompatStone`; generated slot names were reserved so `input_slot_0` became `input_slot_0_2`; invalid dimensions/types/names/textures/duplicate slot IDs/non-logic checkbox procedures were rejected before mutation (`/tmp/pr37-aliasfix-runtime.log`) |
| Edge validation | item reference, texture-collision, slot-conflict, color, dependency-context, coordinate/anchor, and malformed-input probes | PASS; 32/32 edge probes passed: decimal RGB `16711680` became opaque canonical `-65536`; preexisting GUI background texture creation was rejected without changing the image bytes; `minecraft:stone`, mod-namespace/custom aliases, and `TAG:minecraft:planks` resolved correctly; `minecraft:melon` resolved to `Blocks.MELON_BLOCK`; `minecraft:melon_slice` resolved to `Items.MELON`; a custom tool element was accepted as an item provider; `CUSTOM:ProbeEdgeArmor.helmet` was accepted and preserved while bare multi-item armor references and bare aliases colliding with vanilla item names were rejected; `minecraft:nether_portal`/`Blocks.PORTAL` were rejected as itemless blocks; conflicting `inputLimit` plus `disablePlacement` was rejected; malformed tags/external IDs were rejected; context-compatible procedures were accepted; incompatible `itemstack` procedures were rejected; quick labels centered at editor x 171; `BOTTOM_RIGHT` translated to generated GUI coordinates `(68,147)` inside a 176x166 GUI (`/tmp/pr37-aliasfix-final-edge.log`) |
| Canonical compile fixture | create logic/event procedures plus GUIs/overlays that reference them, then direct Gradle build with `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle` | PASS; canonical readback showed real logic/event procedure references; the itemstack-dependent placement condition compiled as `ProbeEdgeItemstackLogicProcedureProcedure.execute(itemstack)`; melon/melon-slice, custom-tool, and custom-armor-suffix input filters generated valid item comparisons; generated menu/screen imports resolved; workspace `BUILD SUCCESSFUL` (`/tmp/pr37-aliasfix-final-workspace-build.log`) |
| RCON server verification | legacy `verifyInWorld` with `commands=["list"]`, no client/video capture | PASS; server reached ready state and RCON returned `list -> There are 0 of a max of 20 players online:` (`/tmp/pr37-reviewfix-rcon.log`) |
| Workspace restoration | delete probe elements, query/list canonical workspace contents, `mcpext_regenerate_code`, direct Gradle build | PASS; only `CompatStone` remained; regeneration returned `success=true`, removed two managed tag entries, and the cleaned compatibility workspace built successfully (`/tmp/pr37-aliasfix-final-clean-build.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr37-aliasfix-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr37-final6-matrix.json` (`/tmp/pr37-aliasfix-matrix-compare.txt`) |
| Diagnostics | workspace validation, built-in `mcpext_diagnose_build_errors`, legacy `generateTestReport`, `listModElements`, and plugin-error log scan | PASS; `valid=true`, `errorCount=0`, report generated, only unlocked `CompatStone` remains, zero unexpected plugin/error lines (`/tmp/pr37-aliasfix-diagnostics.txt`) |
| Visual proof | prior GPU evidence exception documented | PASS BY EXCEPTION; this PR changes creation plumbing/canonical validation only; it does not change MCreator's generated screen/overlay templates or introduce a new rendering path. Prior five-minute GPU evidence remains directly applicable: `/home/ubuntu/MCreatorWorkspaces/hud_showcase/run/logs/evidence/hud_overlay_final_20261206.mp4` (h264, 1920x1080, 60 fps, 301.7 seconds, SHA-256 `1bc9842dcc3cf5e16fc8a2d9ffc7e9353f07b0aa220aadb553b17b7194de7689`) and `/home/ubuntu/MCreatorWorkspaces/interactive_gui_showcase/run/logs/evidence/interactive_gui_final_5min.mp4` (h264, 1920x1080, 60 fps, 306.867 seconds, SHA-256 `6d92365ca1f8ab042c18216a043d91562d282b3b4411feddaba2a95637bc76d8`) |

Safety note: creation validates duplicate names, component names, anchors, colors, dimensions, slot IDs, texture references, procedure existence/type/dependency context, logic-returning procedures, custom item references, and tag syntax before mutation. GUI generation rejects a preexisting same-name screen texture before mutation because MCreator would otherwise overwrite it; users can opt out with `renderBgLayer=false`. Input slots reject blocks without item forms, bare or missing-suffix multi-item custom references, and combinations of `inputLimit` with a non-literal-false `disablePlacement` procedure because the upstream generator's procedure branch replaces the item-filter branch. Canonical generation runs base files before and after element generation so generated menu/screen classes are visible to import organization. If canonical validation or generation fails after workspace insertion, the helper removes the new element and regenerates base files before reporting the failure.

## Phase 41 — Built-in MCP Project/Runtime Configuration Bridge (2026-12-08 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796744110-builtin-project-config-tools`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace recorded in `/tmp/pr38-reviewfix-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; project-configuration tool metadata tests pass; no new warning categories relative to the PR #37 baseline (`/tmp/pr38-reviewfix-final-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `d8dd9806436587edc912d0741ae128e9f9cbdf2d6f702e6f433626603bff280f` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr38-reviewfix-final-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 69 total tools, exactly 44 `mcpext_` tools, no legacy duplicates, required schemas present, all four project-configuration tools marked destructive-capable, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr38-reviewfix-final-bridge.log`) |
| Gradle dependency configuration | `mcpext_add_gradle_dependency` positive/negative file probes | PASS; insertion, exact-repeat idempotence, version update, parenthesized-notation update, multi-block update, and same-artifact/different-configuration independence passed; buildscript dependencies blocks, commented-out dependency declarations/blocks, and inline dependencies blocks, CRLF dependency lines, dependencies after multiline comments, and dependency-constraint blocks were handled correctly; single-line and multiline dependency configuration closures failed closed rather than duplicating; quote injection, non-identifier/reserved configurations, and `mcreatorDependency=true` failed before mutation (`/tmp/pr38-reviewfix-probe.log`) |
| Access-transformer configuration | `mcpext_edit_access_transformer` positive/negative file probes | PASS; entries were written only inside MCreator's custom ATs user block; class-only entries and upstream `-f` modifier forms were accepted; duplicates were skipped; replacement preserved generated entries outside the block and retained overlapping custom entries; malformed owners/extra non-comment tokens/user-block marker injection failed before mutation (`/tmp/pr38-reviewfix-probe.log`) |
| Server properties | `mcpext_edit_server_properties` merge/replace/negative probes | PASS; merge preserved unrelated content, handled keys with leading whitespace, treated backslash-continued values as logical properties without extending standalone comments, removed stale continuation lines and duplicate updated keys, replacement rewrote the file intentionally, invalid keys failed before mutation, and result metadata did not echo property values (`/tmp/pr38-reviewfix-probe.log`) |
| Mixin stub/config registration | `mcpext_add_mixin_stub` positive/negative probes plus direct workspace Gradle build | PASS; stub source, `<modid>.mcpext.mixins.json`, and `neoforge.mods.toml` custom-block declaration were created; generator-template defaults including `JAVA_25` were applied; overwrite protection/overwrite mode worked; invalid class/target names, binary `$` nested targets, malformed package/client/mixins entries failed before mutation; clean no-build-cache `compileJava` and `BUILD SUCCESSFUL` genuinely executed (`/tmp/pr38-reviewfix-probe.log`, `/tmp/pr38-mixin-build.log`) |
| Workspace restoration | probe `finally` restoration plus filesystem invariant checks | PASS; probe mixin source/config/TOML declaration and workspace `build/libs` outputs were absent; only `CompatStone` remained (`/tmp/pr38-reviewfix-diagnostics.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/pr38-reviewfix-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr37-aliasfix-matrix.json` (`/tmp/pr38-reviewfix-matrix-compare.txt`) |
| Diagnostics | workspace validation, built-in `mcpext_diagnose_build_errors`, legacy `generateTestReport`, `listModElements`, and plugin-error log scan | PASS; `valid=true`, `errorCount=0`, report generated, `workspaceSelected=true`, one unlocked `CompatStone`, zero plugin error lines (`/tmp/pr38-reviewfix-diagnostics.txt`) |
| Visual proof | N/A | MCP project/runtime file-configuration infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: these are typed safer replacements for legacy broad file/project mutation helpers. `mcpext_add_gradle_dependency` deliberately rejects the legacy `mcreatorDependency=true` shortcut so mod-API enablement remains explicit through `mcpext_enable_mod_api`. Access-transformer replacement is scoped only to MCreator's regeneration-safe custom user block, not the whole generated file. Server-property results intentionally expose key metadata rather than values so secrets such as passwords or tokens are not echoed back through MCP. Gradle scanning distinguishes project dependencies blocks from buildscript blocks, masks comments without disturbing source offsets, preserves inline blocks during insertion, and rejects direct single-line or multiline dependency configuration closures instead of duplicating them, and masks dependency-constraint blocks because constraints alone do not place artifacts on the runtime classpath.

## Phase 42 — Built-in MCP Export Packaging Bridge (2026-12-08 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796750063-builtin-export-packaging-tools`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated matrix workspace recorded in `/tmp/pr39-reviewfix7-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; export packaging metadata, scoped/array-form pack-format extraction, slashy-regex GString scanning, loader-version extraction, nested-GString comment-masking, catalog-priority, resource-pack version-compatibility, and pack-format overlap tests pass; no new warning categories relative to the PR #38 baseline (`/tmp/pr39-reviewfix7-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `ec7eb20ea3cdffbd96cb761a631cf5946cd5a8f0967921a74ec44e2efbb587ce` and restart MCreator on GPU `:0` with the compatibility workspace selected | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr39-reviewfix7-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py` | PASS; 72 total tools, exactly 47 `mcpext_` tools, no legacy duplicates, required export schemas present, all three export tools marked destructive-capable, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr39-reviewfix7-final-bridge.log`) |
| Resource-pack export | `mcpext_export_resource_pack` positive/negative probes | PASS; Java workspace export rendered resource-pack-correct metadata (`min_format`/`max_format` 97.1), contained `pack.mcmeta` and `assets/`, excluded `data/` and `META-INF/`; returned SHA-256 matched the output; existing-output and inside-workspace paths were rejected; explicit overwrite succeeded (`/tmp/pr39-reviewfix7-probe.log`) |
| Behavior/data-pack export | `mcpext_export_behavior_pack` positive/negative probes | PASS; NeoForge workspace export used `java-data-pack` format, preserved data-pack metadata (`min_format`/`max_format` 121.0), contained `pack.mcmeta` and `data/`, excluded `assets/` and `META-INF/`, created missing output parent directories, matched the returned SHA-256, and rejected a non-`.zip` suffix (`/tmp/pr39-reviewfix7-probe.log`) |
| Overwrite protection | direct JDK `Files.move` probe plus export existing-output probes | PASS; plain non-overwrite final move throws `FileAlreadyExistsException` and leaves an already-created destination unchanged, avoiding POSIX atomic-rename replacement semantics (`/tmp/pr39-move-protection-probe.txt`) |
| Modrinth export | `mcpext_export_modrinth` negative-before-build and positive-after-build probes | PASS; export failed closed before `build/libs` existed; direct workspace `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle ./gradlew build` produced a JAR; `.mrpack` contained `modrinth.index.json` and `overrides/mods/<jar>`; metadata had `game=minecraft`, requested summary, empty `files`, `minecraft=26.3`, and `neoforge=26.3.0.99`; output SHA-256 matched; invalid suffix/control-character/existing-output probes were rejected (`/tmp/pr39-reviewfix7-probe.log`, `/tmp/pr39-workspace-build.log`) |
| Workspace restoration | direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle ./gradlew clean` plus filesystem invariant checks | PASS; `build/libs` outputs were absent and only unlocked `CompatStone` remained (`/tmp/pr39-reviewfix7-workspace-clean.log`, `/tmp/pr39-reviewfix7-diagnostics.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/pr39-reviewfix7-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr39-reviewfix5-matrix.json` found 0 differences (`/tmp/pr39-reviewfix7-matrix-compare.txt`) |
| Diagnostics | workspace validation, built-in `mcpext_diagnose_build_errors`, legacy `generateTestReport`, `listModElements`, and plugin-error log scan | PASS; `valid=true`, `errorCount=0`, report generated, `workspaceSelected=true`, one unlocked `CompatStone`, zero plugin error lines (`/tmp/pr39-reviewfix7-diagnostics.txt`) |
| Visual proof | N/A | MCP export/packaging infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: export ZIPs are written through same-directory temporary files. Non-overwrite final moves deliberately use plain `Files.move` because POSIX atomic rename may replace a destination created during compression even when `REPLACE_EXISTING` is absent. Java mod resource exports render compatible `pack.mcmeta` metadata from the matching installed resource-pack generator template instead of copying data-pack metadata from the mod generator; wildcard generator-family fallbacks also require the sibling data-pack template's pack-format range to overlap the workspace target metadata and otherwise fail closed. Resource/data-pack exports read canonical generator roots rather than copying entire Java mod build resources, so loader metadata does not leak into pack artifacts. Bedrock addon generators use their canonical resource-pack/behavior-pack roots. Packaging skips symbolic links rather than following them outside the workspace. Modrinth export validates nonempty workspace mod name/version, summary length/control characters, output suffix/location, and built-JAR presence before writing; loader dependencies use correct Modrinth keys and fail closed when a Fabric/Quilt loader version cannot be resolved from workspace Gradle build scripts, prioritized version catalogs, or properties. Gradle scanning masks comments while preserving nested strings, slashy regex literals, dollar-slashy literals, and division after postfix increments inside GString interpolation. Pack-format compatibility extraction is scoped to direct fields of the top-level pack object, follows Minecraft's integer-codec semantics for numeric bounds, supports array-form minor versions without major-version carry, and ignores nested/overlay ranges.


## Phase 43 — Built-in MCP Generator Switching Bridge (2026-12-09 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796826814-builtin-generator-switching`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; sacrificial empty generator-switch workspace created and removed after verification; isolated matrix workspace recorded in `/tmp/pr40-reviewfix-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; generator-switching metadata/schema tests pass; no new warning categories relative to the PR #39 baseline (`/tmp/pr40-reviewfix-build2.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `68770618beb783a51feaa466574dce326d58bf6aa58d28c34aa14b7e4564987b` and restart MCreator on GPU `:0` | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr40-reviewfix-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 74 total tools, exactly 49 `mcpext_` tools, no legacy duplicates, required generator-switch schemas present, switch marked destructive, status marked read-only, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr40-reviewfix-bridge.log`) |
| Generator-switch runtime | final-build `mcpext_switch_generator`/`mcpext_generator_switch_status` probes on an empty sacrificial NeoForge workspace | PASS; 11/11 probes passed. NeoForge → `datapack-26.3.x` asynchronous start returned in 0.03 seconds with `finished=false`; status stayed callable during Gradle synchronization and exposed `running=true`; final status reached `stage=completed` with nested `success=true`; datapack → NeoForge waiting mode completed in 6.53 seconds; both switches had `setupCompleted=true`, zero broken references, successful regeneration, correct persisted generator metadata, and valid setup markers (`/tmp/pr40-final2-runtime.log`) |
| Workspace build after switch | direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build --no-daemon` in the switched-back NeoForge workspace | PASS; `BUILD SUCCESSFUL` (`/tmp/pr40-final2-workspace-build.log`, `/tmp/pr40-reviewfix-workspace-build.log`) |
| Unsupported-generator preflight | same-branch probe attempting datapack switch with a block element present | PASS; failed before destructive cleanup with target-generator missing-mod-element-type details while preserving `neoforge-26.3` and the block element (`/tmp/pr40-final-probe.log`) |
| Review hardening | custom access-transformer preservation and graceful close-request probes during Java-generator switches | PASS; custom user AT entry `public net.minecraft.world.level.block.Blocks` survived `neoforge-26.3` ↔ `neoforge-1.21.1` switches with `preservedAccessTransformerLines=1`; a graceful close request during asynchronous setup left the workspace window open and showed the Gradle-setup warning while the switch completed successfully (`/tmp/pr40-reviewfix-closeprobe.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr40-reviewfix-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr39-reviewfix7-matrix.json` found 0 differences (`/tmp/pr40-reviewfix-matrix-compare.txt`) |
| Diagnostics | workspace validation/report probe, built-in `mcpext_diagnose_build_errors`, `listModElements`, filesystem invariant checks, and plugin-error log scan | PASS; compatibility workspace selected, `errorCount=0`, `errors=[]`, report generated, one unlocked `CompatStone`, `build/libs` absent, zero plugin error lines (`/tmp/pr40-reviewfix-diagnostics.txt`) |
| Visual proof | N/A | MCP workspace/generator lifecycle infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: `mcpext_switch_generator` is intentionally destructive-hinted and preflights target-generator API/mod-element/variable compatibility before cleanup. The implementation mirrors MCreator's upstream non-atomic generator-switch behavior: cleanup/switch failures before background finalization fail synchronously, while post-switch failures report the exact failed stage and direct users to the pre-switch local-history checkpoint rather than claiming automatic rollback. Long Gradle finalization runs outside the single-threaded MCP executor. The operation marks the Gradle console as running setup so graceful close requests are blocked, captures custom access-transformer user-code entries before cleanup and restores them before synchronization so generator regeneration can preserve them, and keeps the read-only status tool pollable during setup because it deliberately does not inherit the workspace-mutation Gradle guard.

## Phase 44 — Built-in MCP Particle/Sound Asset Helper Bridge (2026-12-09–13 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1796830801-builtin-asset-helpers`; verification workspace `/home/ubuntu/MCreatorWorkspaces/asset_bridge_test`; clean diagnostics workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated final matrix workspace recorded in `/tmp/pr41-final-matrix.log`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; asset-helper metadata/schema, sound resource-name validation, and grayscale particle-tile comparison regression tests pass; no new warning categories relative to the PR #40 baseline (`/tmp/pr41-final-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `2de5b0d9fbcd42d46ddc03420e4bc996d10df6e9c3a84e24cfb60f7ce32bd480` and restart MCreator on GPU `:0` | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr41-final-installed-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py` | PASS; 76 total tools, exactly 51 `mcpext_` tools, no legacy duplicates, required particle/sound schemas present, both tools non-destructive-hinted, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr41-final-bridge.log`) |
| Particle creation | `mcpext_create_particle_effect` positive/negative probes plus canonical JSON inspection | PASS; animated translucent fixed-scale particle created; JSON preserved texture, animation, dimensions, physics, collision/rendering flags, and render type; duplicate names, missing textures, out-of-range scale, and conflicting fixed/procedure scale inputs failed before mutation, generation overwrite of preexisting `texture_collision_particle.png` was rejected while the sentinel bytes remained unchanged, and deleting/recreating particles from the same source succeeded when stale generated non-animated outputs were byte-identical or animated output tiles were pixel-identical while different outputs remained protected (`/tmp/pr41-runtime-probe.log`, `/tmp/pr41-reviewfix2-probe.log`). Final grayscale animated-tile delete/recreate probe passed 6/6 using MCreator's exact image conversion/tiling pipeline (`/tmp/pr41-grayscale-recreation-probe.log`) |
| Particle procedure integration | legacy-created number/vector/logic procedures referenced through built-in particle creation; wrong-return-type probes | PASS; canonical JSON contained `scale.name=BridgeScaleProcedure`, `rotationProvider=BridgeVectorProcedure`, and `additionalExpiryCondition=BridgeLogicProcedure`; logic-as-scale, number-as-rotation, and vector-as-expiry were rejected without leftover elements (positive JSON evidence in `/tmp/pr41-procedure-positive.log`; 6/6 negative probes in `/tmp/pr41-procedure-probe.log`) |
| Sound creation | `mcpext_create_sound_event` positive/negative probes plus filesystem inspection | PASS; generated Vorbis files copied non-overwriting into the canonical sounds folder, category input `MASTER` canonicalized to `master`, canonical localization key `subtitles.bridge_tone` returned, duplicate sound names, uppercase/invalid resource names, invalid categories, missing audio, and slash/dot generated-Java registration-name collisions failed before mutation or copying on the Java generator, omitted subtitles preserved `Keep me`, explicit empty subtitles cleared `Clear me`, and the language map persisted both outcomes (`/tmp/pr41-runtime-probe.log`). Bedrock addon verification created both `ambient.door` and `ambient_door` and regenerated distinct JSON sound keys because that generator does not emit a Java sound registry (`/tmp/pr41-bedrock-sound-verification.log`) |
| Generator-switch sound collision hardening | Bedrock workspace containing both `ambient.door` and `ambient_door`, then `mcpext_switch_generator` to `neoforge-26.3` | PASS; switch failed before destructive cleanup with the colliding `AMBIENT_DOOR` registration name, the workspace generator remained `addon-26.5x`, and both sounds remained registered (`/tmp/pr41-switch-collision-final.log`) |
| Regeneration and workspace compile | `mcpext_regenerate_code` plus direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` | PASS; regeneration succeeded for seven elements and direct workspace build ended `BUILD SUCCESSFUL` (`/tmp/pr41-runtime-probe.log`, `/tmp/pr41-final-workspace-build.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr41-final-matrix.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools. Exact per-tool status parity with `/tmp/pr40-reviewfix-matrix.json` was established during the pre-hardening round with 0 differences; final hardening changed only built-in bridge internals, not legacy endpoint service code, and the final matrix repeated the same aggregate status counts (`/tmp/pr41-final-matrix-counts.txt`) |
| Diagnostics | built-in workspace validation/diagnostics, legacy `generateTestReport`/`listModElements`, filesystem invariant checks, and plugin-error log scan on clean compatibility workspace | PASS; `valid=true`, `warningCount=0`, `errorCount=0`, report generated without errors, one unlocked `CompatStone`, `build/libs` absent, zero plugin error lines (`/tmp/pr41-final-diagnostics.txt`) |
| Visual proof | N/A | MCP asset-registration infrastructure only; no Minecraft rendering, generated mod content, or visual behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: `mcpext_create_particle_effect` and `mcpext_create_sound_event` are typed canonical replacements for loose legacy asset helpers, not registrations of those legacy duplicates. Particle creation preflights generator particle/texture coverage, validates dependency context as well as procedure return type before mutation, and rejects creation when generation would overwrite a different preexisting particle output texture, while allowing byte-identical copied outputs or animated tiles only when their pixels exactly match MCreator's `ImageIcon`/`ImageUtils`/`TiledImageUtils` generation pipeline. Sound creation preflights generator sound coverage, uses strict upstream resource-name rules rather than silently normalizing invalid uppercase names, rejects names whose generated Java registration identifiers collide only for Java-base-language generators, validates category before file copying, copies each normalized lowercase `.ogg` only when the target does not already exist, preserves an existing subtitle when the optional subtitle field is omitted while still allowing an explicit empty subtitle to clear it, performs workspace mutation on the Swing event thread, and deletes partially copied files if a later copy fails. Generator switching independently preflights those sound collisions before destructive cleanup only when the target generator emits Java sound registration names.

## Phase 45 — Built-in MCP AI Behavior Helper Bridge (2026-12-13 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1797164796-builtin-ai-helpers`; verification workspace `/home/ubuntu/MCreatorWorkspaces/asset_bridge_test`; clean diagnostics workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated final matrix workspace `/tmp/pr42-matrixprobe-finalreview/matrix_workspace_c6eb32af`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew test jar --console=plain` | PASS; `BUILD SUCCESSFUL`; AI-helper metadata/schema and contradictory-input regression tests pass; no new warning categories relative to the PR #41 baseline (`/tmp/pr42-boatfix-build.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `a9fcb93536e6ea8e7d044d9bf2880863f4deb1099fcf28c2566a073a5a392fd5` and restart MCreator on GPU `:0` | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` (`/tmp/pr42-boatfix-installed-hash.txt`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py` | PASS; 78 total tools, exactly 53 `mcpext_` tools, no legacy duplicates, required AI schemas present, both tools non-destructive-hinted, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr42-boatfix-bridge.log`) |
| AI creation | `mcpext_create_ai_behavior` positive/negative probes plus canonical JSON inspection | PASS; 26/26 main probes passed. `BridgeAiMob` persisted canonical texture/model/AI/combat/ranged values, `minecraft:arrow` normalized to `Items.ARROW`, duplicate names, missing textures, unknown models, malformed XML, unmodifiable `Bat` AI base, missing/invalid default projectile items, wrong element types, contradictory ranged settings, and out-of-range numeric input failed before mutation; regeneration succeeded (`/tmp/pr42-runtime-final.log`) |
| AI update safety | `mcpext_update_ai_behavior` edge probes | PASS; 11/11 edge probes passed. `hasAI=false` conflicts were rejected, unknown projectile elements failed without partial elements, unsupported AI-task block types failed without mutating health/XML, and locked-code updates were rejected without mutation before unlock cleanup (`/tmp/pr42-edge-final.log`) |
| Custom projectile behavior | upstream canonical projectile fixture plus `mcpext_create_ai_behavior` without `rangedAttackItem` | PASS; 3/3 probes passed. `CustomProjectileMob` inferred `ranged=true`, persisted `rangedItemType=BridgeBolt` with empty `rangedAttackItem`, and direct workspace compile passed (`/tmp/pr42-custom-projectile-probe.log`, `/tmp/pr42-finalreview-workspace-build.log`) |
| Canonical texture normalization | final-build update using texture input without `.png` | PASS; response and persisted canonical JSON both used `mcp_placeholder.png` (`/tmp/pr42-final-texture-probe.log`) |
| Review-hardening behavior | projectile-registry collision, fixed-base default AI, editor-overridden AI, hitbox, unsupported-model, breedable, cleanup, and final layout-only XML probes | PASS; 15/15 review-hardening probes and 4/4 final probes passed. Both projectile collision directions failed before mutation, `Bat` accepted stock/default AI including a health-only update and layout-only XML differences, Spider persisted 1.4x0.9 dimensions, raider/breedable combinations were rejected without mutation, unsupported `Zombie` model input was rejected, responses reported model dimensions, final runtime schema descriptions passed, cleanup regenerated successfully, and direct workspace build passed (`/tmp/pr42-reviewfix-probes.log`, `/tmp/pr42-finalreview-probes.log`, `/tmp/pr42-final-schema-check.log`, `/tmp/pr42-finalreview-workspace-build.log`) |
| Generator-aware boat/entity collisions | NeoForge 1.21.1 false-collision probe and NeoForge 26.3 positive-collision probe | PASS; a 1.21.1 non-entity boat did not block valid ranged mob creation and that workspace built successfully, while a 26.3 entity-registering boat collision was still rejected; the 15/15 collision/AI review probes passed again after the fix and both verification workspaces built successfully (`/tmp/pr42-boat-collision-probe.log`, `/tmp/pr42-special-collision-probe.log`, `/tmp/pr42-boatfix-recheck-probes.log`, `/tmp/pr42-boat-workspace-build.log`, `/tmp/pr42-boatfix-workspace-build.log`) |
| Regeneration and workspace compile | `mcpext_regenerate_code` plus direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` | PASS; regeneration succeeded and direct workspace build ended `BUILD SUCCESSFUL` (`/tmp/pr42-runtime-final.log`, `/tmp/pr42-boatfix-workspace-build.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr42-finalreview-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools; exact per-tool status parity with `/tmp/pr41-final-matrix.json` found 0 differences (`/tmp/pr42-finalreview-matrix-compare.txt`). The matrix was run before the final boat base-type correction; that correction touches only built-in AI-helper collision preflight logic, while legacy endpoint service code remained unchanged |
| Diagnostics | built-in workspace validation/diagnostics, legacy `generateTestReport`/`listModElements`, filesystem invariant checks, and plugin-error log scan on clean compatibility workspace | PASS; `valid=true`, `warningCount=0`, `errorCount=0`, report generated without errors, one unlocked `CompatStone`, `build/libs` absent, zero plugin error lines (`/tmp/pr42-boatfix-diagnostics.txt`) |
| Visual proof | N/A | MCP living-entity metadata/AI-generation infrastructure only; no Minecraft rendering, generated visual scene, or client-visible behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: `mcpext_create_ai_behavior` and `mcpext_update_ai_behavior` are typed canonical replacements for loose legacy AI helpers, not registrations of those legacy duplicates. Creation uses safe automation defaults with natural spawning/spawn egg disabled. AI task XML is prevalidated structurally and against generator-supported AI task block types so unsupported tasks are not silently dropped. Unmodifiable AI bases accept stock default tasks, including layout-only XML differences, but reject semantically custom tasks. Generated default projectile entity IDs are preflighted against elements that provide the active generator's `entity` base type, and editor-enforced AI combinations are rejected before mutation. Selecting a built-in model applies MCreator's hitbox dimensions. Custom projectile elements do not require a default projectile item, while `Default item` ranged attacks do. Updates reject locked-code elements and restore the original definition/generated files if canonical validation or generation fails.

## Phase 46 — Built-in MCP Procedure/Event/Template Helper Bridge (2026-12-13 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1797170093-procedure-helper-bridge`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; isolated final matrix workspace `/tmp/mcp_matrix_probe_fgkw3_bw/matrix_workspace_0daad5a1`. No Minecraft mod/runtime visual behavior changed.

| Check | Method | Result |
|-------|--------|--------|
| Unit tests/build | `./gradlew jar test --console=plain` | PASS; `BUILD SUCCESSFUL`; procedure-helper metadata/schema, XML escaping, and strict boolean/number regression tests pass; no new warning categories relative to the PR #42 baseline (`/tmp/pr43-build-final.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `3cb5e1f5b101db73029167f5a504fbf328949016f8a01b9aeae7ecc438d58d4f` and restart MCreator on GPU `:0` | PASS; installed hash matched the build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025`; latest stable check still reports MCreator 2026.3.49611 already installed (`/tmp/pr43-installed-hash.txt`, `/tmp/pr43-latest-check.log`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py` | PASS; 83 total tools, exactly 58 `mcpext_` tools, no legacy duplicates, required procedure schemas present, list/get tools read-only-hinted, mutation tools non-destructive-hinted, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr43-bridge-final.log`) |
| Event inspection | `mcpext_get_event_procedures` on `CompatStone` | PASS; 28 direct block procedure-reference fields were listed with field types, linked procedure names, retval fixed values, procedure existence, return types, dependencies, and canonical XML where applicable (`/tmp/pr43-event-inspection-final.txt`, `/tmp/pr43-edge-final.log`) |
| Procedure template application | `mcpext_apply_procedure_template` across compatible block events | PASS; 12/12 batch template applications passed for `execute_command`, `set_block`, `spawn_entity`, `explode`, `play_sound`, `if_then`, `if_else`, `repeat`, `give_item`, `apply_potion`, `entity_execute_command`, and `kill_entity`, with `send_message` verified separately; generated Java used correct `Blocks.STONE`, `EntityTypes.COW`, `MobEffects.REGENERATION`, `Items.DIAMOND`, command, coordinate, and entity mappings (`/tmp/pr43-template-probe1.log`) |
| Template metadata | `mcpext_list_procedure_templates` | PASS; all 15 templates including `empty`, `if_then`, `if_else`, and `repeat` reported `supportedByGenerator=true` in NeoForge 26.3 because support detection unions generator stats, internal blocks, and dynamic blocks (`/tmp/pr43-template-list-final.txt`) |
| Canonical attachment/update safety | final built-in edge probes | PASS; 17/17 probes passed. Existing-procedure overwrite worked only with `overwriteExisting=true`; entity-dependent procedures were rejected from `onBlockAdded` with no leftover element; number-returning XML attached to `luminance`; clearing `luminance` preserved fixed fallback `7.0`; wrong-return replacement restored original number XML; unknown event, unsupported block, and uncompilable Blockly XML failed without leftover elements; automatic empty-template naming produced `CompatStoneOnHitByProjectileProcedure`; direct positional command XML attached successfully; `CUSTOM:CompatStone` normalized into a valid block template reference (`/tmp/pr43-edge-final.log`) |
| Cross-element-type attachment | legacy-created item fixture plus built-in procedure template tools | PASS; 4/4 probes passed. Entity-dependent chat attached to `onRightClickedInAir`, positional command attached to `onCrafted`, plain no-return XML was rejected from logic retval field `glowCondition` without a leftover procedure, and direct workspace build passed (`/tmp/pr43-item-probe-final.log`, `/tmp/pr43-item-workspace-build.log`) |
| Automatic-name final check | empty template without explicit `procedureName` on `onTickUpdate` | PASS; deterministic name was CamelCase `CompatStoneOnTickUpdateProcedure` (`/tmp/pr43-autoname-final.log`) |
| Regeneration and workspace compile | canonical generation during mutation plus direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` | PASS; generated procedure/event code compiled and the final post-cleanup direct workspace build ended `BUILD SUCCESSFUL` (`/tmp/pr43-workspace-build-final.log`, `/tmp/pr43-review-final-workspace-build.log`, `/tmp/pr43-selector-fluid-workspace-build.log`, `/tmp/pr43-final-workspace-regen.log`, `/tmp/pr43-final-workspace-build.log`) |
| Shared-procedure caller regeneration and localization preservation | update shared procedure XML from no dependencies to an `entity` dependency after cloning a caller block | PASS; the original 3/3 signature probes passed, and the final 8/8 probe passed. Before the signature update both `CompatStoneBlock.java` and `PR43SharedBlockBlock.java` called `PR43SharedProcedureProcedure.execute()`; after it both regenerated to `execute(entity)`, while the cloned caller's custom `item.compat20263.pr_43_shared_block` label remained `Custom Shared Caller Label` (`/tmp/pr43-shared-regen-proof.log`, `/tmp/pr43-localization-final-probe.log`) |
| Editor-specific return and itemless-block hardening | final built-in selector/fluid probes | PASS; 5/5 probes passed. Plain `Procedure` field `placingCondition` rejected no-return XML because its editor requires logic, matching logic XML attached successfully, `minecraft:water` and `minecraft:lava` were accepted by `set_block`, and the final XML used `Blocks.LAVA` (`/tmp/pr43-selector-fluid-final-probe.log`) |
| Cleanup | clear all fixture event references, delete fixture procedures, inspect workspace | PASS; all fixture references cleared canonically, fixture procedure elements deleted without external-reference violations, final regeneration removed stale caller references, only `CompatStone.mod.json` remained, and the workspace language map was restored to only `item.compat20263.compat_stone` (`/tmp/pr43-cleanup-final.log`, `/tmp/pr43-item-cleanup-final.log`, `/tmp/pr43-review-final-cleanup.log`, `/tmp/pr43-selector-fluid-cleanup.log`, `/tmp/pr43-localization-final-probe.log`, `/tmp/pr43-final-diagnostics.txt`) |
| Full matrix regression | `MCP_OUT=/tmp/pr43-final-matrix.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools (`/tmp/pr43-final-matrix-counts.txt`). Exact per-tool parity with `/tmp/pr42-finalreview-matrix.json` had already passed with 0 differences in the pre-hardening round; the final hardening changes only built-in procedure-helper internals while legacy endpoint service code remained unchanged, and the post-restart final matrix repeated the same aggregate counts. The VM restart removed the prior per-tool baseline files from `/tmp`, so a second exact file comparison was not available |
| Diagnostics | built-in workspace validation/diagnostics, legacy `generateTestReport`/`listModElements`, filesystem invariant checks, and plugin-error log scan on clean compatibility workspace | PASS; `valid=true`, `warningCount=0`, `errorCount=0`, report generated without errors, one unlocked `CompatStone`, workspace language map contained only the CompatStone key, `build/libs` absent, zero plugin error lines (`/tmp/pr43-final-diagnostics.txt`) |
| Visual proof | N/A | MCP procedure metadata/generation infrastructure only; no Minecraft rendering, generated visual scene, or client-visible behavior changed. Prior GPU visual evidence remains applicable. |

Safety note: the built-in procedure helpers are typed canonical replacements for loose legacy procedure/event/template helpers, not registrations of those legacy duplicates. They validate Blockly structure and compile notes before mutation, reject unsupported generator block types, enforce fixed retval types, editor-specific return types, and editor dependency compatibility, normalize template references strictly, preserve retval fallback values, checkpoint successful canonical edits, roll back new or updated procedure state if attachment fails, regenerate shared callers after dependency-signature updates while preserving customized caller localization labels, and permit valid itemless placement blocks only where block inputs require them. Legacy loose procedure helpers remain only on the legacy endpoint.

## Phase 47 — Built-in MCP Recipe-Chain Helper Bridge (2026-12-13 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1797180877-recipe-chain-bridge`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; final isolated matrix workspace `/tmp/mcp_matrix_probe_rnrc86t3/matrix_workspace_0a405a38`; cross-generator probe workspaces `/tmp/pr44_generator_probe_datapack121` and `/tmp/pr44_generator_probe_addon`. The compatibility workspace ended clean with only unlocked `CompatStone`.

| Check | Method | Result |
|-------|--------|--------|
| Latest stable gate | `bash scripts/install_latest_mcreator.sh` | PASS; latest verified stable MCreator 2026.3.49611 was already installed and `mcreator-current` points at it (`/tmp/pr44-latest-check.log`) |
| Unit tests/build | `./gradlew clean jar test --console=plain` at final review-fix head | PASS; `BUILD SUCCESSFUL`; recipe-chain metadata/schema and recipe-type normalization tests pass; no new warning categories relative to the PR #43 baseline (`/tmp/pr44-build-final.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `e44b598da586b55a77ff186c9bdf279b41dce298ee761080adc7da1950541efa` and restart MCreator on GPU `:0` | PASS; installed hash matched the final build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` and legacy MCP on `localhost:5175` (`/tmp/pr44-final-installed-hash.txt`, `/tmp/pr44-final-mcreator-launch.log`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 84 total tools, exactly 59 `mcpext_` tools, no legacy duplicates, nested recipe-step schema fields present, mutation marked non-destructive, and `mcpext_extension_info` returned `workspaceSelected=true` (`/tmp/pr44-bridge-final.log`) |
| Positive chain creation | final-build `mcpext_create_recipe_chain` eight-step chain covering Crafting, Smelting, Blasting, Smoking, Campfire cooking, Stone cutting, Smithing, and Brewing | PASS; `created=true`, `createdCount=8`, `chainLinked=true`, `atomicRollback=true`; every step consumed the preceding normalized output (`/tmp/pr44-final-positive-calls.json`) |
| Shaped/custom chain creation | final-build shaped `CUSTOM:CompatStone` input chain with custom registry names | PASS; `createdCount=2`; shaped crafting consumed `CUSTOM:CompatStone` and stonecutting returned it (`/tmp/pr44-final-positive-calls.json`) |
| Canonical/generated JSON inspection | inspect final-build `.mod.json`, generated recipe/advancement JSON, and packaged mod JAR | PASS; canonical persisted values matched requested types/categories/groups/counts/tags/potion output; generated JSON included the cooking XP/time/category values, correct cooking/stonecutting/smithing mappings, custom shaped grid, and `data/compat20263/recipe/brewing/pr_44_chain_step_8.json` potion components; the packaged JAR contained all recipe and advancement outputs (`/tmp/pr44-final-canonical-inspection.json`, `/tmp/pr44-final-jar-recipe-inspection.txt`) |
| Negative validation | 31 final-build premutation failure probes | PASS; 31/31 rejected unknown recipe types, legacy `crafting_shapeless` as a type, missing/external item references, malformed/missing tags, tag outputs, invalid potions, bad output counts/categories/groups/numeric ranges, unlinked chains, type-inapplicable fields, malformed namespaces/registry names, batch/internal resource collisions, empty inputs, wrong input cardinalities, and oversized chains without creating elements (`/tmp/pr44-final-negative-probes.json`, `/tmp/pr44-final-negative-run.log`) |
| Generated-output collisions | existing brewing output versus slash-named cooking recipe, plus the same collision inside one batch | PASS; both cases failed before mutation with generated-file collision errors; no collision elements remained (`/tmp/pr44-final-collision-probes.json`) |
| Atomic rollback and name-race guard | create a 12-step final-build chain while a legacy call claims step 6's element name concurrently | PASS; the chain failed at step 6 with `Mod element name was claimed concurrently`, reported rollback of five earlier recipes, preserved the intervening legacy element definition, and left earlier chain elements absent (`/tmp/pr44-final-element-name-race-probe.json`) |
| Cross-generator support validation | final-build probes on `datapack-1.21.1` and `addon-26.5x` | PASS; 1.21.1 datapack rejected Brewing as not emitted and `minecraft:copper_torch` as unavailable rather than mapping it to air; Bedrock addon rejected Smithing as not emitted and rejected explicitly requested XP, cooking time, crafting category, and cooking category when the generator would ignore them; all probe workspaces remained element-free (`/tmp/pr44-final-datapack-generator-probes.json`, `/tmp/pr44-final-addon-generator-probes.json`) |
| Workspace compilation | direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` while all final recipe fixtures existed | PASS; `BUILD SUCCESSFUL`; all generated recipe/mod content compiled (`/tmp/pr44-final-workspace-build.log`) |
| Server/RCON verification | pre-review `verifyInWorld` with server, platform setup, recipe unlock commands, client join, and GPU display; final review-fix output was recreated and inspected as above | PASS; server became RCON-ready, force-load/fill/setblock/time/weather/difficulty commands succeeded, client `Dev` joined, and all nine non-brewing generated recipes returned `Unlocked 1 recipe(s) for Dev`. The brewing step returned `Unknown recipe` to `/recipe give` because it is not a recipe-book unlock in this runtime; its generated brewing JSON was packaged and the final report had `recipeParseErrors=0` (`/tmp/pr44-verify-inworld2.json`) |
| Visual proof | ffmpeg x11grab on real NVIDIA Xorg display | PASS; `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat/run/logs/evidence/pr44_recipe_chain_final2_5min.mp4`: h264, 1920x1080, 60 fps, 308.567 s, SHA-256 `8af5a132f9005d4fd612183fa25b5d4a0aad0511067cefc47af785ad41603ac8`; frames are non-black/non-frozen and show the joined in-game scene, creative inventory, custom `CompatStone`, and day/night transition. The video was captured before review hardening, but the hardening only tightens rejection of invalid/generator-unsupported inputs and concurrent overwrites; the same positive chain was recreated on the final build and its canonical/generated/packaged outputs passed inspection. Screenshot corroboration: `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat/run/logs/evidence/pr44_recipe_chain_final2.png` (`/tmp/pr44-video-ffprobe.txt`, `/tmp/pr44-video-analysis-final.txt`, `/tmp/pr44-video-hashes.txt`) |
| Cleanup and final clean build | delete all 11 final recipe/race fixtures through `mcpext_delete_elements`, run `mcpext_regenerate_code`, direct clean-workspace build, then Gradle clean | PASS; `deleteCount=11`, regeneration succeeded for one remaining element, zero source recipe files remained, final direct build ended `BUILD SUCCESSFUL`, `build/libs` was removed afterward, and only `CompatStone.mod.json` remained (`/tmp/pr44-final-cleanup.log`, `/tmp/pr44-final-clean-workspace-build.log`, `/tmp/pr44-final-clean.log`) |
| Full matrix regression | `MCP_OUT=/tmp/pr44-final-matrix.json python3 scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips across all 184 legacy tools. Exact per-tool status parity with the pre-review final matrix is 184/184 with 0 differences (`/tmp/pr44-final-matrix.json`, `/tmp/pr44-final-matrix-counts.txt`, `/tmp/pr44-final-matrix-compare.txt`). The original PR #43 `/tmp` exact-comparison baseline is still unavailable on this VM; aggregate counts match it and legacy endpoint service code is unchanged |
| Diagnostics | built-in workspace validation/diagnostics, legacy `generateTestReport`/`listModElements`, filesystem invariant checks, and plugin-error log scan on clean compatibility workspace | PASS; `valid=true`, `warningCount=0`, `errorCount=0`, report generated with zero errors and zero recipe parse errors, zero recipe elements and one unlocked `CompatStone`, workspace language map contained only `item.compat20263.compat_stone`, `build/libs` absent after final clean, zero `MCreatorMCP` plugin error lines (`/tmp/pr44-final-clean-diagnostics.txt`) |

Safety note: `mcpext_create_recipe_chain` is a typed canonical replacement for high-level recipe-chain automation, not a registration of loose legacy recipe helpers into built-in MCP. It validates all steps and resource collisions before mutation, normalizes recipe types/references to canonical datalist forms, verifies that vanilla item references are supported by the active generator, uses canonical no-write generator dry runs to reject unemitted recipe types and explicitly ignored XP/time/category fields, compares actual generated output paths in both directions before mutation, requires exact adjacent output-to-input linkage, rejects type-inapplicable options rather than silently ignoring them, uses the shared canonical generated-JSON validation/generation pipeline for every element, guards against concurrent element-name claims, and removes already-created chain recipes plus generated recipe/advancement outputs when a later step fails. Legacy loose recipe helpers remain only on the legacy endpoint.

Visual environment note: Minecraft 26.3 client startup initially SIGSEGVed in NVIDIA driver 580.196.07 on the Tesla T4 VM. MCreator was relaunched with `__GL_THREADED_OPTIMIZATIONS=0`; the final client then used real NVIDIA Xorg (`usingXvfbFallback=false`, Tesla T4) and completed the in-world capture. The first capture attempt also omitted `forceload`, so its platform mutation commands could not run; the final passing capture included `forceload` and all platform commands succeeded.

## Phase 48 — Built-in MCP Texture-Set Helper Bridge (2026-12-14 UTC)

Environment: MCreator 2026.3.49611 at `/home/ubuntu/repos/mcreator-current`; feature branch `devin/1797193665-texture-set-bridge`; verification workspace `/home/ubuntu/MCreatorWorkspaces/mcreator20263_compat`; persistent evidence directory `/home/ubuntu/devin-evidence/texture-set/`. The compatibility workspace ended clean with only unlocked `CompatStone` and no `build/libs` artifacts after final clean.

| Check | Method | Result |
|-------|--------|--------|
| Latest stable gate | `bash scripts/install_latest_mcreator.sh` | PASS; latest verified stable MCreator 2026.3.49611 was already installed and `mcreator-current` points at it (`/home/ubuntu/devin-evidence/texture-set/latest-check-reviewfix.log`) |
| Unit tests/build | `./gradlew test jar --console=plain` at final review-fix head | PASS; `BUILD SUCCESSFUL`; texture-set metadata/schema, flat-name validation, animation metadata, frame validation, and pre-existing-file rollback regression tests pass; no new warning categories relative to the PR #44 baseline (`/home/ubuntu/devin-evidence/texture-set/plugin-build-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-set/plugin-build-final.log`) |
| Plugin load | install rebuilt ZIP SHA-256 `c439dec6ab09e553df2e0e14a1cf3070555e6b42b45aa7e80ba0235f707738de` and restart MCreator on GPU `:0` | PASS; installed hash matched the final build exactly; plugin loaded with no `MCreatorMCP` exceptions; built-in MCP responds on `localhost:3025` and legacy MCP on `localhost:5175` (`/home/ubuntu/devin-evidence/texture-set/plugin-install-final.sha256`, `/home/ubuntu/devin-evidence/texture-set/mcreator-launch-final.log`) |
| Built-in bridge enabled | `python3 scripts/test_builtin_mcp_bridge.py --require-workspace` | PASS; 85 total tools, exactly 60 `mcpext_` tools, no legacy duplicates, texture-definition schema fields present, and mutation marked non-destructive (`/home/ubuntu/devin-evidence/texture-set/bridge-reviewfix.log`) |
| Positive batch creation | final-build `mcpext_create_texture_set` batch with static item, animated block strip, and flat screen texture | PASS; `created=true`, `createdCount=3`, `atomicRollback=true`; output dimensions, canonical locations, SHA-256 metadata, canonical response type IDs (`item`, `block`, `screen`), and `.png.mcmeta` animation JSON were correct (`/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.json`) |
| Negative validation | 27 final-build premutation failure probes | PASS; 27/27 rejected empty batches, invalid/path-traversal/uppercase/nested/trailing-slash names, invalid types including armor, missing/conflicting/unreadable/non-PNG/oversized/corrupt input, invalid dimensions and batch pixel caps, invalid animation strips/frame order/frame times/fields, existing textures, and in-batch duplicates without creating files (`/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.json`) |
| Atomic rollback and collision validation | force a second-file write failure after an earlier write and submit a normalized `.png`-suffix duplicate output | PASS; the write failure removed the earlier texture and left no filesystem drift; the normalized suffix output collision was rejected before mutation (`/home/ubuntu/devin-evidence/texture-set/texture-probes-reviewfix.log`). A unit regression also proves rollback cleanup does not delete a pre-existing regular file (`/home/ubuntu/devin-evidence/texture-set/plugin-build-reviewfix.log`) |
| Cross-generator support validation | manually select scratch datapack/addon workspaces for built-in MCP, probe texture creation, then restore Compat 2026.3 | PASS; `datapack-26.3.x` rejected block textures as unsupported; Bedrock addon rejected effect/screen textures as unsupported while accepting a block texture at its canonical addon resource-pack path; compatibility workspace selection was restored (`/home/ubuntu/devin-evidence/texture-set/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/texture-set/cross-generator-probes.log`). This evidence was captured before review hardening, which did not change generator-support or texture-folder resolution |
| Canonical/generated/JAR inspection | inspect final-build texture bytes, canonical `.png.mcmeta`, dimensions, hashes, and packaged mod JAR entries | PASS; static/animated/screen PNGs and `.png.mcmeta` existed at canonical workspace paths with expected dimensions/hashes, animation JSON contained `frametime:4`, `interpolate:false`, `frames:[1,0]`, and the built JAR packaged all four texture outputs (`/home/ubuntu/devin-evidence/texture-set/canonical-generated-inspection-reviewfix.json`). Pre-review generated-model/JAR inspection also confirmed the custom block model referenced `compat20263:block/pr45_pulse_block` on every face (`/home/ubuntu/devin-evidence/texture-set/canonical-generated-inspection-reviewfix.json`, `/home/ubuntu/devin-evidence/texture-set/jar-inspection.txt`) |
| Workspace compilation | direct `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` while final texture fixtures existed | PASS; `BUILD SUCCESSFUL`; generated mod content compiled and packaged (`/home/ubuntu/devin-evidence/texture-set/workspace-build-reviewfix.log`) |
| Server/RCON verification | `verifyInWorld` with server, platform setup, animated custom block wall, client join, and real GPU display | PASS; server became RCON-ready, force-load/fill/setblock/time/weather commands succeeded, the custom animated block wall filled 35 blocks, client `Dev` joined, and screenshot/video were recorded (`/home/ubuntu/devin-evidence/texture-set/verify-inworld-visual.jsonlog`). This evidence was captured before review hardening; the hardening only narrows invalid-name acceptance, canonicalizes response type IDs, and makes rollback safer, while the animated positive texture path is unchanged and was re-created/inspected on the final build |
| Visual proof | ffmpeg x11grab on real NVIDIA Xorg display | PASS; `/home/ubuntu/devin-evidence/texture-set/texture_set_5min.mp4`: h264, 1920x1080, 60 fps, 321.566 s, SHA-256 `3144dfa6f48b6dc2dc79c43377cab436bd519090b64906a2b2b41f07e2ab483b`; pixel samples alternate cyan/magenta on the placed custom block wall, proving `.png.mcmeta` animation playback. Screenshot corroboration: `/home/ubuntu/devin-evidence/texture-set/texture_set.png`, SHA-256 `72765a618ffc93e61d82a0ce713e872dd752f71c5682cf0c2964741b2d6f9929` (`/home/ubuntu/devin-evidence/texture-set/video-analysis.txt`, `/home/ubuntu/devin-evidence/texture-set/texture_set_5min_ffmpeg.log`) |
| Cleanup and final clean build | remove positive probe textures, direct clean-workspace build, then Gradle clean | PASS; final direct build ended `BUILD SUCCESSFUL`, `build/libs` was removed afterward, only `CompatStone.mod.json` remained, and zero probe texture leftovers remained (`/home/ubuntu/devin-evidence/texture-set/workspace-build-clean-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-set/final-gradle-clean-reviewfix.log`, `/home/ubuntu/devin-evidence/texture-set/final-clean-state-reviewfix.txt`) |
| Full matrix regression | `MCP_OUT=/home/ubuntu/devin-evidence/texture-set/reviewfix-matrix.json python3 -u scripts/mcp_test.py matrix` | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across all 184 legacy tools (`/home/ubuntu/devin-evidence/texture-set/reviewfix-matrix.json`, `/home/ubuntu/devin-evidence/texture-set/reviewfix-matrix-run.log`, `/home/ubuntu/devin-evidence/texture-set/reviewfix-matrix-counts.txt`). Exact per-tool status parity with the persistent pre-review baseline is 184/184 with 0 differences (`/home/ubuntu/devin-evidence/texture-set/reviewfix-matrix-comparison.txt`) |
| Diagnostics | built-in workspace validation/diagnostics, legacy `generateTestReport`/`listModElements`, filesystem invariant checks, and plugin-error log scan on clean compatibility workspace | PASS; `valid=true`, `warningCount=0`, `errorCount=0`, report generated with zero errors and zero recipe/texture parse errors, one unlocked `CompatStone`, workspace language map contained only `item.compat20263.compat_stone`, zero probe leftovers, zero `MCreatorMCP` plugin error lines (`/home/ubuntu/devin-evidence/texture-set/final-diagnostics-reviewfix.log`) |

Safety note: `mcpext_create_texture_set` is a typed canonical replacement for high-level batch texture automation, not a registration of loose legacy texture helpers into built-in MCP. It validates all texture definitions and canonical output collisions before mutation, rejects nested texture paths because MCreator's canonical texture lists scan only direct texture-folder children, decodes PNG metadata before full image decode, enforces input/dimension/pixel-count bounds, uses canonical generator texture folders and MCreator's image resizing pipeline, writes atomic batches with rollback that does not delete pre-existing files, supports vanilla vertical-strip `.png.mcmeta` animation metadata, returns canonical texture-type IDs, rejects armor because canonical armor uses separate layer files, and preserves legacy endpoint behavior unchanged. Legacy loose texture helpers remain only on the legacy endpoint.

## Built-in MCP JSON custom-model bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive block model creation/binding | final-build `mcpext_create_json_model` rotated two-cuboid `pr47_shrine_core` bound to `CompatStone` | PASS; `created=true`, `bound=true`, canonical source/mapping/generated files created, `CompatStone` used render type 2 and `pr47_shrine_core:default` (`/home/ubuntu/devin-evidence/json-model/json-model-probes-review2.log`, `/home/ubuntu/devin-evidence/json-model/json-model-probes.json`) |
| Positive item model creation/binding | `item/generated` `pr47_item_model` bound to a temporary item | PASS; item used render type 1 and `pr47_item_model:default`; canonical wrapper supplied `layer0` and particle texture (`/home/ubuntu/devin-evidence/json-model/item-binding-probe-review2.log`, `/home/ubuntu/devin-evidence/json-model/item-binding-probe.json`) |
| Canonical/generated/JAR inspection | inspect source `.json`, `.json.textures`, generated no-inline-textures copy, block/item wrappers, blockstate, and built JAR | PASS; generated custom models stripped inline texture sections canonically and the JAR packaged custom/wrapper/blockstate entries (`/home/ubuntu/devin-evidence/json-model/canonical-generated-inspection-review2.json`, `/home/ubuntu/devin-evidence/json-model/workspace-build-review2.log`) |
| Negative validation matrix | nested/uppercase names, missing texture, undefined face key, bad coordinates, inverted cuboid, bad rotation angle, bad UV, duplicate face direction, missing bind target, collisions, incompatible parent texture contracts | PASS; 16/16 final probes passed and invalid inputs failed before unintended mutation (`/home/ubuntu/devin-evidence/json-model/json-model-probes-review2.log`) |
| Write-failure rollback/preflight | chmod canonical `models/` folder unwritable and attempt creation, then restore permissions | PASS; final writeability preflight failed before mutation, no partial files remained, and no permission stack trace was written by the final implementation (`/home/ubuntu/devin-evidence/json-model/json-model-probes-review2.log`) |
| Review-edge validation | first model with missing canonical `models/` folder, `.geo` model name, slab block binding, and item-bound `#particle` face | PASS; all four review probes passed: missing-folder creation succeeded, `.geo`/slab/item-particle inputs failed before mutation, and cleanup regenerated only `CompatStone` (`/home/ubuntu/devin-evidence/json-model/reviewfindings-probes-review2.log`, `/home/ubuntu/devin-evidence/json-model/reviewfindings-probes.json`) |
| Non-directory output rollback guard | place a sentinel regular file at the canonical `models` path, attempt model creation, then remove it and retry | PASS; creation failed before generation with a non-directory path error, sentinel bytes were unchanged, no generated copy appeared, and positive creation succeeded after removal (`/home/ubuntu/devin-evidence/json-model/non-directory-path-probe.log`, `/home/ubuntu/devin-evidence/json-model/non-directory-path-probe.json`) |
| Generator-awareness inspection | inspect installed NeoForge/datapack/resource-pack/addon generator resource-copy configuration | PASS; NeoForge generators define `JSON_noinlinetextures` copy targets while datapack/resource-pack/addon do not, so the tool's canonical-target validation is generator-aware (`/home/ubuntu/devin-evidence/json-model/generator-support-inspection.json`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/json-model/workspace-build-review2.log`, `/home/ubuntu/devin-evidence/json-model/workspace-build-final-clean-review2.log`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 0 differences (`/home/ubuntu/devin-evidence/json-model/review2-matrix.json`, `/home/ubuntu/devin-evidence/json-model/review2-matrix-comparison.txt`) |
| Diagnostics and cleanup | final diagnostics plus source/workspace artifact inspection | PASS; diagnostics `errorCount=0`; only unlocked `CompatStone` remained, restored to normal render type 10/`Normal`, with no custom model/test texture/item artifacts or `build/libs` output (`/home/ubuntu/devin-evidence/json-model/diagnostics-review2.json`, `/home/ubuntu/devin-evidence/json-model/final-state-check.json`) |
| Visual verification | real-display GPU Minecraft client, RCON placement, screenshot plus >=5-minute 1080p60 video | PASS; client joined, 306.62-second H.264 1920x1080 60 fps video recorded, and screenshot/frame analysis show visible rotated/non-full-cuboid custom model geometry rather than ordinary full cubes (`/home/ubuntu/devin-evidence/json-model/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/json-model/json_model.png`, `/home/ubuntu/devin-evidence/json-model/video-analysis.txt`) |

Safety note: `mcpext_create_json_model` is a typed canonical replacement for high-level custom-model creation/binding automation, not a registration of loose legacy model helpers into built-in MCP. It validates generator support and canonical copy targets, strict flat names, texture mappings, parent texture contracts, cuboid geometry, rotations, faces, UV, collisions, `.geo` Bedrock-suffix classification, generator-owned block-base render targets, reserved item `particle` mappings, and writable directory paths before mutation; imports through MCreator's canonical JSON model path; writes the scoped canonical no-inline-textures generated resource output; verifies exact bytes; binds through checkpointed canonical element validation/generation; and rolls back created files/directories on failure without deleting pre-existing non-directory path segments. Legacy loose model helpers remain only on the legacy endpoint.

## Built-in MCP custom-model binding bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive JSON block/item binding | bind existing canonical JSON models to temporary blocks/items through built-in MCP | PASS; blocks used render type 2 and items render type 1 with `model:default` custom model names (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`, `/home/ubuntu/devin-evidence/bind-model/bind-model-probes.json`) |
| Positive OBJ block/item binding | bind canonical `.obj`/`.mtl` resources with material texture mappings, including tab-separated geometry/material lines | PASS; blocks used render type 3 and items render type 2; generated OBJ/MTL and wrapper model files were packaged (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`, `/home/ubuntu/devin-evidence/bind-model/jar-inspection-review3.txt`) |
| Positive Java block/item binding | import a Java entity-style model and bind it to block/item fixtures | PASS; blocks used render type 4 and items render type 3; generated client model/renderer/model-registration code compiled (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`, `/home/ubuntu/devin-evidence/bind-model/workspace-build-feature-review3.log`) |
| Canonical name/parent edge cases | bind leading-underscore and exact dotted canonical model names plus a non-vanilla `examplemod:block/cube` parent | PASS; `_bind_verify_item_model` and exact `bind_verify_double.json` canonical names resolved correctly, and `examplemod:block/cube` was not subjected to vanilla texture-contract requirements, while convenience suffix stripping still works when no exact dotted file exists (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`) |
| Canonical/generated/JAR inspection | inspect canonical texture mappings, generated no-inline JSON/OBJ/Java outputs, wrappers, and built JAR | PASS; 39 expected generated entries existed, exact dotted `bind_verify_double.json.json` and external-parent outputs were produced, and no stale smoke-test model remained in the final JAR (`/home/ubuntu/devin-evidence/bind-model/jar-inspection-review3.txt`) |
| Negative target validation | non-block/item element, locked target, and generator-owned Slab block base | PASS; all rejected before mutation (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`) |
| Negative model/mapping validation | nested/uppercase/`.geo` names, missing model, missing mapping, missing texture, invalid Java name/source, missing/private/wrong-signature Java render contract, reserved item `particle` key, inherited `item/generated` layer omission, empty-namespace vanilla cube omission, unassigned JSON variable, and unassigned OBJ material | PASS; 39/39 final positive and negative probes passed and invalid inputs left target render definitions unchanged (`/home/ubuntu/devin-evidence/bind-model/bind-model-probes-review3.log`, `/home/ubuntu/devin-evidence/bind-model/bind-model-probes.json`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/bind-model/workspace-build-feature-review3.log`, `/home/ubuntu/devin-evidence/bind-model/workspace-build-clean-review3.log`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 0 differences (`/home/ubuntu/devin-evidence/bind-model/final4-matrix.json`, `/home/ubuntu/devin-evidence/bind-model/final4-matrix-comparison.txt`) |
| Diagnostics and cleanup | final validation, diagnostics, test report, artifact scan, and final Gradle clean | PASS; `valid=true`, diagnostics `errorCount=0`, report errors 0, only unlocked `CompatStone` restored to normal render type 10/`Normal`, no probe/model artifacts, no `build/libs`, and zero plugin error lines (`/home/ubuntu/devin-evidence/bind-model/final-diagnostics.log`, `/home/ubuntu/devin-evidence/bind-model/final-state-check.json`) |
| Visual verification | real-display GPU Minecraft client, RCON placement, screenshot plus >=5-minute 1080p60 video | PASS; client joined and 306.566-second H.264 1920x1080 60 fps video recorded; screenshot/frame analysis show distinct visible JSON segmented cuboids, a continuous OBJ pillar, and Java entity-model block rendering (`/home/ubuntu/devin-evidence/bind-model/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/bind-model/bind_model.png`, `/home/ubuntu/devin-evidence/bind-model/video-analysis.txt`). The capture predates validation-only review hardening; final positive JSON/Java artifact hashes and OBJ wrapper/MTL hashes remain identical to the visual-run inspection, with only OBJ source whitespace changed (`/home/ubuntu/devin-evidence/bind-model/visual-hash-parity.txt`, `/home/ubuntu/devin-evidence/bind-model/jar-inspection.txt`, `/home/ubuntu/devin-evidence/bind-model/jar-inspection-review3.txt`) |

Safety note: `mcpext_bind_custom_model` is a typed canonical replacement for high-level custom-model binding automation, not a registration of loose legacy model helpers into built-in MCP. It validates targets, generator model coverage, canonical flat model names with exact dotted-name precedence, mapping files, exact texture mappings, texture existence, JSON texture-variable and vanilla inherited-parent coverage, whitespace-tolerant OBJ geometry/material coverage, Java class/source/render-registration contract, reserved item `particle` mappings, and generator-owned block-base render targets before mutation; binding uses checkpointed canonical generated-JSON validation/generation with rollback on failure. Legacy loose model helpers remain only on the legacy endpoint.

## Built-in MCP Java animation import/binding verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive canonical imports | import fully qualified `ProbeSpin`, import-based `ImportStyleAnimation`, multi-field `ProbeMulti`, and whitespace-formatted animation sources through built-in MCP | PASS; canonical files were created in `models/animations`, `ProbeSpin`/`ProbeMulti` received MCreator's `Animations` prefix, imports were restored in generated copies, and expected subanimations were exposed (`/home/ubuntu/devin-evidence/animation-import/animation-probes-final.log`, `/home/ubuntu/devin-evidence/animation-import/canonical-generated-inspection.txt`) |
| Positive living-entity binding | bind an inferred single subanimation plus explicit walking multi-subanimation to a Java-model living entity | PASS; canonical entries used `CUSTOM:AnimationsProbeSpin.SPIN` and `CUSTOM:AnimationsProbeMulti.WALK`, speed/amplitude values were preserved, and generated renderer code compiled (`/home/ubuntu/devin-evidence/animation-import/animation-probes-final.log`, `/home/ubuntu/devin-evidence/animation-import/workspace-build-feature-final.log`) |
| Positive block/item binding | bind owner-qualified and `CUSTOM:` animation references to Java-model block/item fixtures | PASS; canonical entries and generated block/item renderer animation references matched expectations (`/home/ubuntu/devin-evidence/animation-import/animation-probes-final.log`, `/home/ubuntu/devin-evidence/animation-import/canonical-generated-inspection.txt`) |
| Negative import validation | empty/missing/non-Java/oversized/malformed sources, missing `AnimationDefinition`/`AnimationChannel`, package-private classes, private/instance/uninitialized fields, collisions, and non-directory canonical output path | PASS; all invalid imports failed before unintended mutation, sentinel bytes were unchanged, and no partial animation files/directories remained (`/home/ubuntu/devin-evidence/animation-import/animation-probes-final.log`, `/home/ubuntu/devin-evidence/animation-import/animation-probes.json`) |
| Negative binding validation | missing targets/resources/subanimations, malformed owner forms, duplicates, invalid numeric ranges, walking/amplitude misuse, normal-render blocks, unbound JAVA-model items, unsupported element types, and prerequisite failures | PASS; all 59 final positive/negative probes passed and invalid inputs left element JSON unchanged (`/home/ubuntu/devin-evidence/animation-import/animation-probes-final.log`, `/home/ubuntu/devin-evidence/animation-import/animation-probes.json`) |
| Canonical/generated/JAR inspection | inspect canonical animation sources, element JSON, generated living/block/item renderers, generated animation copies, and built JAR | PASS; generated animation copies and all four canonical animation classes/renderers/entity/block/item classes were packaged (`/home/ubuntu/devin-evidence/animation-import/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/animation-import/jar-inspection-final.txt`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `2b76d4cf4636d4f65ed1eb1a03ecc76539beefde09ab9512810728e8cd081cb4`, restart MCreator, and enumerate built-in MCP | PASS; MCreator loaded the plugin without exceptions, built-in MCP exposed 89 total/64 extension tools including `mcpext_import_animation` and `mcpext_bind_animation`, and no legacy duplicates were registered (`/home/ubuntu/devin-evidence/animation-import/plugin-install-final.sha256`, `/home/ubuntu/devin-evidence/animation-import/mcreator-launch-final.log`, `/home/ubuntu/devin-evidence/animation-import/builtin-registration-final.log`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/animation-import/workspace-build-feature-final.log`, `/home/ubuntu/devin-evidence/animation-import/workspace-build-clean-final.log`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/animation-import/postcommit-matrix.json`, `/home/ubuntu/devin-evidence/animation-import/postcommit-matrix-comparison.txt`, `/home/ubuntu/devin-evidence/animation-import/postcommit-matrix-counts.txt`) |
| Diagnostics and cleanup | final validation, diagnostics, test report, artifact scan, and final Gradle clean | PASS; `valid=true`, diagnostics `errorCount=0`, report errors 0, only unlocked `CompatStone` remained with normal render type 10/`Normal`, no probe/model/animation artifacts, no `build/libs`, and zero plugin error lines (`/home/ubuntu/devin-evidence/animation-import/final-diagnostics.log`, `/home/ubuntu/devin-evidence/animation-import/cleanup-feature.json`) |
| Visual verification | real-display GPU Minecraft client, RCON summon, screenshot plus >=5-minute 1080p60 video | PASS; server/client ready, `Summoned new Animation Verify Mob`, client joined, and a 306.533-second H.264 1920x1080 60 fps video was recorded. Frame analysis found thousands of cyan/magenta custom-model pixels and changing half-second sampled pixels/faces, showing the bound keyframe animation playing rather than a frozen/black capture (`/home/ubuntu/devin-evidence/animation-import/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/animation-import/animation_import.png`, `/home/ubuntu/devin-evidence/animation-import/animation_import_5min.mp4`, `/home/ubuntu/devin-evidence/animation-import/video-analysis.txt`). The capture predates only validation hardening for non-directory output paths; import/binding/render generation logic and positive probe outputs are unchanged |

Safety note: `mcpext_import_animation` and `mcpext_bind_animation` are typed canonical replacements for high-level Java animation import/binding automation, not registrations of loose legacy animation helpers into built-in MCP. Import validates bounded readable sources, public parseable classes, canonical names, keyframe content, public static non-null `AnimationDefinition` fields, collisions, and writable-directory output paths before mutation, uses MCreator's canonical importer/naming, and removes partial outputs on failure. Binding validates canonical animation resources/subanimations, duplicate entries, editor ranges, walking semantics, target types, and JAVA custom-model render prerequisites before using checkpointed canonical generated-JSON validation/generation. Procedure/synced-data animation conditions are covered by the animation-condition bridge documented below. Legacy loose animation helpers remain only on the legacy endpoint.

## Built-in MCP animation-condition binding verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive update-in-place procedure migration | create an unconditional living-entity IDLE binding, then update it in place to `AnimDataGateCondition` | PASS; canonical JSON used `CUSTOM:AnimationsProbeCondAnim.IDLE`, speed 1.2, and procedure condition `AnimDataGateCondition`; generated entity code called `AnimDataGateConditionProcedure.execute` from `animateWhen` (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/animation-conditions/canonical-generated-inspection-reviewfix.txt`) |
| Positive synced-data walking condition | bind the WALK subanimation with `syncedDataCondition: AnimEnabled`, walking true, and amplitude 2 | PASS; canonical JSON preserved `syncedDataCondition`, generated entity/renderer code used `DATA_AnimEnabled`, and the renderer emitted `applyWalk` (`/home/ubuntu/devin-evidence/animation-conditions/canonical-generated-inspection-reviewfix.txt`) |
| Positive block/item procedure conditions | bind owner-qualified and `CUSTOM:` animation references with logic-returning procedures using target-appropriate dependencies | PASS; generated block/item renderers called `AnimWorldDayConditionProcedure.execute` and `AnimItemEmptyConditionProcedure.execute` from `animateWhen`; item clear/reapply behavior round-tripped correctly (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/animation-conditions/canonical-generated-inspection-reviewfix.txt`) |
| Negative procedure validation | missing/non-procedure references, no return block, numeric return, wrong target dependency context, malformed blank inputs, mutually exclusive procedure/synced inputs, and invalid clear/update combinations | PASS; all rejected before mutation with precise errors (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes-reviewfix.log`) |
| Negative synced-data validation | use synced-data input on block/item targets or reference a missing/non-boolean LivingEntity data property | PASS; all rejected before mutation (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes-reviewfix.log`) |
| Negative update/rollback validation | duplicate create, missing update target, invalid numeric values, walking/amplitude misuse, and mutation-time amplitude failure after a speed write | PASS; 55/55 final core positive and negative probes passed; invalid inputs left canonical element JSON unchanged, including the mutation-time rollback case (`/home/ubuntu/devin-evidence/animation-conditions/condition-probes.json`) |
| Review edge validation | pre-existing duplicate rows for the same animation reference and externally mixed canonical procedure/synced-data state | PASS; duplicate-row update failed closed as ambiguous and left JSON unchanged, while a speed-only update of mixed canonical state reported effective `syncedData` playback and exposed both stored fields; 22/22 review-edge probes passed (`/home/ubuntu/devin-evidence/animation-conditions/review-edge-probes.json`, `/home/ubuntu/devin-evidence/animation-conditions/review-edge-probes.log`) |
| Canonical/generated/JAR inspection | inspect canonical animation/entity/block/item JSON, generated procedures/renderers/entity code, and built JAR classes | PASS; required condition call sites and entity-data access were present, and all animation/procedure/entity/block/item renderer classes were packaged (`/home/ubuntu/devin-evidence/animation-conditions/canonical-generated-inspection-reviewfix.txt`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `de34b82737c145d3c6526f4c02aad056ba85e54afd20640582e95aac0235c751`, restart MCreator, and enumerate MCP tools | PASS; built-in MCP exposed 89 tools and the new schema fields; legacy MCP exposed the unchanged 184-tool surface with no extension duplicates (`/home/ubuntu/devin-evidence/animation-conditions/builtin-registration-reviewfix.txt`, `/home/ubuntu/devin-evidence/animation-conditions/plugin-install-sha256-reviewfix.txt`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/animation-conditions/workspace-build-reviewfix.log`, `/home/ubuntu/devin-evidence/animation-conditions/workspace-build-clean-reviewfix.log`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/animation-conditions/reviewfix-matrix.json`, `/home/ubuntu/devin-evidence/animation-conditions/reviewfix-matrix-comparison.txt`, `/home/ubuntu/devin-evidence/animation-conditions/reviewfix-matrix-counts.txt`) |
| Diagnostics and cleanup | final validation, diagnostics, test report, artifact scan, and final Gradle clean | PASS; `valid=true`, diagnostics `errorCount=0`, report errors 0, only unlocked `CompatStone` remained with normal render type 10/`Normal`, no probe/model/animation artifacts, no `build/libs`, zero plugin error lines, and zero server/mod exception lines (`/home/ubuntu/devin-evidence/animation-conditions/final-diagnostics.log`, `/home/ubuntu/devin-evidence/animation-conditions/cleanup-feature.json`) |
| Visual verification | real-display GPU Minecraft client, RCON entity-data toggle, screenshot plus >=5-minute 1080p60 video | PASS; server/client ready, `DataAnimEnabled` was merged to true mid-capture, and a 306.566-second H.264 1920x1080 60 fps video was recorded. Before the toggle half-second crop diffs were zero; after the toggle they were 1075/1049 changing pixels as the entity-data-backed procedure condition enabled the scale keyframe animation. Review fixes did not alter playback generation; canonical animation and feature-JAR hashes are byte-identical before/after review hardening (`/home/ubuntu/devin-evidence/animation-conditions/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/animation-conditions/data-toggle-rcon.log`, `/home/ubuntu/devin-evidence/animation-conditions/animation_conditions_5min.mp4`, `/home/ubuntu/devin-evidence/animation-conditions/video-analysis.txt`, `/home/ubuntu/devin-evidence/animation-conditions/visual-hash-parity.txt`) |

Safety note: `mcpext_bind_animation` condition support is a typed canonical extension of the existing animation-binding bridge, not a registration of loose legacy animation helpers into built-in MCP. It validates logic-returning procedures against each target type's canonical dependency context, validates LivingEntity boolean synced-data entries, keeps new procedure/synced inputs mutually exclusive, preserves omitted values in explicit update mode, rejects ambiguous pre-existing repeated rows instead of silently updating an arbitrary row, reports effective generated playback precedence for externally mixed canonical state, supports conditional creation/update/clear operations, and uses checkpointed generated-JSON validation/generation with rollback on failure. Legacy endpoint behavior remains unchanged.

## Built-in MCP structure-generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive simple structure creation | create `ProbeTower` with an imported 5x3x5 `.nbt` structure resource, plains biome restriction, custom spacing/separation, and default surface heightmap projection | PASS; canonical JSON preserved the structure/projection/biome/ignored-block values, the copied NBT was byte-identical, and generated structure/structure-set/template-pool JSON matched the canonical generation preview (`/home/ubuntu/devin-evidence/structure-helper/structure-probes-final.log`, `/home/ubuntu/devin-evidence/structure-helper/canonical-generated-inspection.txt`) |
| Positive tag/jigsaw creation | create `ProbePart` and `ProbeJigsaw` with `#minecraft:is_overworld`, explicit start-height provider range, terrain adaptation, and an additional weighted fallback pool using the existing part resource | PASS; canonical/generated JSON preserved the biome tag, uniform start height 64-80, capped center distance, fallback pool, part weight/projection, and processor ignore list (`/home/ubuntu/devin-evidence/structure-helper/canonical-generated-inspection.txt`) |
| Existing-resource and overwrite behavior | create a structure from an already-imported resource, explicitly overwrite it with altered bytes, then restore the visual fixture through another explicit overwrite-capable element | PASS; overwrite was rejected unless `overwriteStructureFile=true`, explicit overwrite/restore round-tripped bytes exactly, and implicit same-target copies were rejected (`/home/ubuntu/devin-evidence/structure-helper/structure-probes-final.log`) |
| Negative validation | duplicate/nested/uppercase/dotted resource names, missing/wrong-extension/empty inputs, collisions, missing existing resources, unknown/external/mixed biome references, item/tag/missing ignored blocks, numeric range and ordering failures, invalid enums/generation steps, invalid/duplicate/empty/missing jigsaw pools and parts, and invalid part weights/projections | PASS; all invalid inputs were rejected before mutation and left element/resource state unchanged (`/home/ubuntu/devin-evidence/structure-helper/structure-probes.json`) |
| Generated-output collision preflight | seed a stale generated structure-set file, then attempt creation | PASS; creation failed before copying the `.nbt` resource or mutating the workspace (`/home/ubuntu/devin-evidence/structure-helper/structure-probes-final.log`) |
| Mutation-time rollback | force one generated worldgen output write to fail after the structure resource copy | PASS; creation reported the missing generated output, removed the new element, removed the copied structure file, and left no partial generated root/template-pool outputs (`/home/ubuntu/devin-evidence/structure-helper/structure-probes-final.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harness | PASS; 80/80 probes passed and 0 failed (`/home/ubuntu/devin-evidence/structure-helper/structure-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/structure-probes-final.log`) |
| Review-edge regression probes | modern `minecraft:snowy_plains` input, explicit `minecraft:plains` with a custom `Plains` biome present, valid existing-structure fallback pool, unresolved mod fallback pool, and external non-empty fallback pool | PASS; 17/17 probes passed, modern vanilla IDs reverse-mapped to generator-internal canonical names and emitted correct modern registry IDs, explicit vanilla IDs were not shadowed by custom biomes, valid fallback pools resolved to the mod namespace, and invalid fallback pools were rejected before mutation (`/home/ubuntu/devin-evidence/structure-helper/structure-reviewedge-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/structure-reviewedge-probes.log`) |
| Cross-generator behavior | manually select the built-in MCP workspace toggle in disposable `datapack-26.3.x`, `datapack-1.21.1`, and `addon-26.5x` workspaces, then create the same structure probe | PASS; both Java datapack generators created canonical structure elements plus byte-identical `.nbt` copies and generated worldgen JSON, while the Bedrock addon rejected structure creation as unsupported before mutation; Compat workspace selection was restored (`/home/ubuntu/devin-evidence/structure-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/structure-helper/cross-generator-probes.log`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `9a65bb44fa9816799a1a09e08d25a057aee462832144168097233ea71016ca7a`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 90 total/65 extension tools including `mcpext_create_structure`, nested start-height/jigsaw schema fields were present, legacy MCP exposed the unchanged 184-tool surface, and no extension duplicates were registered (`/home/ubuntu/devin-evidence/structure-helper/plugin-install-sha256.txt`, `/home/ubuntu/devin-evidence/structure-helper/mcreator-launch-final.log`, `/home/ubuntu/devin-evidence/structure-helper/builtin-registration-final.txt`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/structure-helper/workspace-build-feature.log`, `/home/ubuntu/devin-evidence/structure-helper/workspace-build-clean.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; both structure `.nbt` resources plus worldgen structure, structure-set, and template-pool JSON for all three positive structures and the extra jigsaw pool were packaged (`/home/ubuntu/devin-evidence/structure-helper/jar-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/structure-helper/matrix-final.json`, `/home/ubuntu/devin-evidence/structure-helper/matrix-final-run.log`, `/home/ubuntu/devin-evidence/structure-helper/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/structure-helper/matrix-counts.txt`) |
| Runtime structure registration | launch the feature mod, use RCON `/locate structure` for all three positive structures, and `/place structure compat20263:probe_tower 0 0 6` | PASS; all three custom structures were located in generated world chunks, and the configured structure was placed successfully after heightmap projection (`/home/ubuntu/devin-evidence/structure-helper/locate-structures-rcon.log`, `/home/ubuntu/devin-evidence/structure-helper/verify-inworld-visual.jsonlog`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/structure-helper/structure_generation_5min.mp4` is H.264 1920x1080 at 60 fps for 306.633 seconds, SHA-256 `da513e8acaa0d8f8495a7088aadb3db4bb8c82a1cecd80cf979308e884916ce4`. The screenshot and sampled frames show the generated stone/gold/redstone-lamp probe structure in-world; colored structure pixels persisted through the capture. The structure is intentionally static, so frame-to-frame motion is not the feature oracle; the RCON/locate/place evidence proves configured structure registration. Review-fix generated outputs for the visual `probe_tower` structure are semantically identical to the outputs used for that capture, so the existing visual evidence remains representative (`/home/ubuntu/devin-evidence/structure-helper/structure_generation.png`, `/home/ubuntu/devin-evidence/structure-helper/video-analysis.txt`, `/home/ubuntu/devin-evidence/structure-helper/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/structure-helper/visual-artifact-comparison.txt`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero plugin error lines, zero compat-server severe lines, only unlocked `CompatStone` remains, no probe files/generated outputs remain, and no `build/libs` output remains (`/home/ubuntu/devin-evidence/structure-helper/final-diagnostics.log`, `/home/ubuntu/devin-evidence/structure-helper/cleanup-feature.log`, `/home/ubuntu/devin-evidence/structure-helper/final-gradle-clean.log`) |

Safety note: `mcpext_create_structure` is a typed canonical replacement for loose datapack-structure automation, not a registration of legacy direct-file-write helpers into built-in MCP. It validates generator support, canonical flat resource names, platform-matching nonempty import files, overwrite intent, biome/tag restrictions, concrete ignored blocks, generation-step/terrain/projection/start-height/jigsaw numeric and enum constraints, additional pool definitions including generated fallback-pool references, logical resource collisions, and generated-output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written outputs semantically match the preview, and rolls back the element plus copied or overwritten structure files on failure. Legacy endpoint behavior remains unchanged.

## Built-in MCP biome-generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive overworld biome creation | create `ProbeBiome` with cyan concrete surface, custom `CompatStone` underground block, gravel underwater block, custom sky/fog/grass/foliage/water colors, broad climate ranges, `Caves`/`Ores` default features, and one cow creature spawn entry | PASS; canonical JSON reverse-mapped modern vanilla IDs and custom blocks correctly, generated biome JSON contained the custom colors/climate/natural spawn entry, and the material-rule output referenced both cyan concrete and `compat20263:compat_stone` (`/home/ubuntu/devin-evidence/biome-helper/biome-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/canonical-generated-inspection.txt`) |
| Positive custom-tree biome creation | create `ProbeTreeBiome` with custom oak log/leaves/vine/cocoa tree blocks, two trees per chunk, crit particles, and cave mood sound | PASS; canonical JSON preserved tree type/blocks/particle/sound, generated biome JSON referenced the custom tree placed feature, generated feature/placed-feature JSON contained trunk/leaf/vine/fruit decorators, and decorator Java classes were generated (`/home/ubuntu/devin-evidence/biome-helper/biome-probes-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/canonical-generated-inspection.txt`) |
| Negative validation | invalid duplicate names, item/tag/air/missing custom block references, malformed colors, out-of-range or inverted climate/numeric values, invalid tree types/settings, unsupported default features, invalid sound/particle/entity references, invalid structure enums, and invalid spawn weights/groups/types | PASS; all invalid inputs were rejected before mutation and left workspace element/generated-output state unchanged (`/home/ubuntu/devin-evidence/biome-helper/biome-probes.json`) |
| Generated-output collision preflight | seed a stale generated biome output before creation | PASS; creation failed before mutating the workspace (`/home/ubuntu/devin-evidence/biome-helper/biome-probes-reviewfix.log`) |
| Mutation-time rollback | force a generated biome output write failure after canonical element storage | PASS; creation reported the missing generated output, removed the new element, removed partial generated outputs, and restored the pre-creation state (`/home/ubuntu/devin-evidence/biome-helper/biome-probes-reviewfix.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harness | PASS; 96/96 probes passed and 0 failed (`/home/ubuntu/devin-evidence/biome-helper/biome-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/biome-probes-reviewfix.log`) |
| Review-edge regression probes | alpha-bearing `#80442211` sky color, explicit wildcard `Blocks.STONE`, and modern `minecraft:stone` input | PASS; 7/7 probes passed: alpha input was normalized to the editor-equivalent opaque `#442211` and created successfully, wildcard/tag-mapped `Blocks.STONE` was rejected before mutation, and modern `minecraft:stone` reverse-mapped to concrete `Blocks.STONE#0` (`/home/ubuntu/devin-evidence/biome-helper/biome-reviewedge-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/biome-reviewedge-probes.log`) |
| Cross-generator behavior | use a fresh MCreator instance per disposable `datapack-26.3.x`, `datapack-1.21.1`, and `addon-26.5x` workspace so the first opened window auto-selects for MCP, then create the same biome probe | PASS; both Java datapack generators created canonical biome elements and generated biome JSON with omitted spawn flags coerced false, explicit vanilla-dimension spawn flags were rejected before mutation, custom vines/fruits were rejected because standalone datapacks cannot register custom decorator types, and the Bedrock addon rejected biome creation as unsupported before mutation; Compat workspace selection was restored. Final review-fix probes passed 31/31 (`/home/ubuntu/devin-evidence/biome-helper/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/biome-helper/cross-generator-probes-reviewfix.log`) |
| Plugin load and built-in registration | install final review-fix plugin ZIP SHA-256 `6c1ed4495b7f11396edf27a62b28d370c714cc209c74be14fef0ba48f0e380fc`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 91 total/66 extension tools including `mcpext_create_biome`, climate/tree/spawn schema fields were present, legacy MCP exposed the unchanged 184-tool surface, and no extension duplicates were registered (`/home/ubuntu/devin-evidence/biome-helper/plugin-install-reviewfix-sha256.txt`, `/home/ubuntu/devin-evidence/biome-helper/mcreator-launch-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/builtin-registration-reviewfix.txt`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup/regeneration | PASS; both builds ended `BUILD SUCCESSFUL`. When final fixtures were recreated after a cold Gradle clean, one canonical regeneration refreshed vanilla method extraction before the passing feature build; final generated decorator output compiled cleanly (`/home/ubuntu/devin-evidence/biome-helper/workspace-build-feature-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/workspace-build-clean-reviewfix.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; the feature JAR packaged both biome JSON files, the material-rule JSON, custom tree feature/placed-feature JSON, and all custom tree decorator classes (`/home/ubuntu/devin-evidence/biome-helper/jar-inspection-reviewfix.txt`, `/home/ubuntu/devin-evidence/biome-helper/mod-jar-sha256-reviewfix.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/biome-helper/matrix-reviewfix.json`, `/home/ubuntu/devin-evidence/biome-helper/matrix-reviewfix-run.log`, `/home/ubuntu/devin-evidence/biome-helper/matrix-reviewfix-comparison.txt`, `/home/ubuntu/devin-evidence/biome-helper/matrix-reviewfix-counts.txt`) |
| Runtime biome registration | launch the feature mod and use RCON `/locate biome compat20263:probe_biome` at spawn and distant broad-climate positions | PASS; the custom biome was located at `[0, 68, 64]` at spawn and exactly at the tested `[±5000,64,±5000]` positions, proving registered worldgen placement across the broad climate range (`/home/ubuntu/devin-evidence/biome-helper/verify-locate-biome.jsonlog`, `/home/ubuntu/devin-evidence/biome-helper/verify-locate-biome-far.jsonlog`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/biome-helper/biome_generation_5min.mp4` is H.264 1920x1080 at 60 fps for 306.666667 seconds, SHA-256 `a5c77557a6d305a0c32f480959f2623e391c2f44562a8dc2a2fb96b4c8330f82`. The initial camera position was inside terrain; the documented mid-capture RCON correction moved the camera above the surface, after which later frames and the final screenshot show cyan custom surface terrain plus purple custom sky/fog. Sampled frames at 200s/300s contain 13.61% cyan and 2.49% purple pixels (`/home/ubuntu/devin-evidence/biome-helper/visual-correction-rcon.log`, `/home/ubuntu/devin-evidence/biome-helper/biome_generation.png`, `/home/ubuntu/devin-evidence/biome-helper/video-analysis.txt`, `/home/ubuntu/devin-evidence/biome-helper/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/biome-helper/video-format.txt`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero plugin error lines, zero server/mod exception lines, only unlocked `CompatStone` remains, language keys contain only `item.compat20263.compat_stone`, no probe biome/generated outputs remain, and no `build/libs` output remains (`/home/ubuntu/devin-evidence/biome-helper/final-diagnostics.log`, `/home/ubuntu/devin-evidence/biome-helper/cleanup-feature-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/final-regenerate-reviewfix.log`, `/home/ubuntu/devin-evidence/biome-helper/final-gradle-clean-reviewfix.log`) |

Safety note: `mcpext_create_biome` is a typed canonical replacement for loose datapack-biome automation, not a registration of legacy direct-file-write helpers into built-in MCP. It validates generator support, concrete vanilla/custom surface blocks including wildcard/tag-mapped rejection, opaque biome colors with alpha normalized away, climate/numeric ranges, impossible standalone-datapack spawn flags, generator-registered custom tree decorators, vanilla/custom tree settings, generator-supported default features, sound/particle/entity references, structure-spawn enums, natural spawn entries, logical duplicates, and generated-output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written outputs semantically match the preview, and rolls back the element plus generated outputs on failure. Legacy endpoint behavior remains unchanged.
## Built-in MCP dimension-generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive dimension creation | create minimal, custom-effect, custom-biome/cave-biome, fixed-time/gameplay-behavior, Nether-like, End-like, and Void dimensions | PASS; canonical JSON reverse-mapped modern vanilla blocks/biomes, forced portal/igniter creation off, generated dimension/dimension-type/timeline JSON was written, and canonical/generated outputs remained byte-identical to the visually verified fixture in 21/21 hash comparisons (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/dimension-probes.json`, `/home/ubuntu/devin-evidence/dimension-helper/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/canonical-hash-comparison-final.txt`) |
| Negative validation and rollback | invalid biome/block/tag references, duplicate/external biomes, malformed colors/tags, invalid world-generation/effect choices, numeric range violations, inverted spawn-light limits, unsupported dotted custom block references, stale outputs, and forced mutation-time output failure | PASS; all invalid inputs were rejected before mutation or rolled back completely, including 25/25 review-edge probes for ambiguous vanilla item/block IDs, custom fluids, no-item blocks, portal suffixes, dotted custom elements, noise constraints, and aquifer support (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/dimension-probes.json`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/reviewedge-probes.json`) |
| Probe totals | final-build positive/negative/collision/rollback probe harnesses | PASS; 87/87 core probes plus 25/25 review-edge probes passed through the final installed plugin (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/dimension-probes-console.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/reviewedge-probes-console.log`) |
| Cross-generator behavior | fresh MCreator instance per disposable `datapack-26.3.x`, `datapack-1.21.1`, `neoforge-1.21.1`, and `addon-26.5x` workspace | PASS; 41/41 probes passed. Both Java datapacks created ordinary dimensions; 26.3 accepted `generateAquifers=false` and data-driven custom effects, both 1.21.1 generators rejected impossible `generateAquifers=false`, datapack 1.21.1 rejected unregistered custom effects, NeoForge 1.21.1 emitted custom-effect Java registration, and the Bedrock addon rejected dimensions before mutation (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/cross-generator-probes-console.log`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `885b49bcfb7b4191975aeec61370ef7fc1df9804a1b236ae5092bd0aac7ef5c7`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 92 total/67 extension tools including `mcpext_create_dimension` with the final schema, legacy MCP exposed the unchanged 184-tool surface, and no legacy dimension duplicates were registered (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/plugin-install-sha256.txt`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/mcreator-launch-finalbuild7.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/builtin-registration.txt`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and after final cleanup/regeneration | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/feature-workspace-build-final.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/workspace-build-clean-final.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; the feature JAR packaged dimension and dimension-type JSON for all positive dimensions, fixed/custom-effect timelines, and the prerequisite custom biome (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/jar-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/matrix-final.json`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/matrix-final-run.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/matrix-counts.txt`) |
| Runtime dimension registration | launch the feature mod and use RCON dimension-qualified commands | PASS; `/execute in compat20263:probe_dimension run seed` succeeded, `/locate biome compat20263:dimension_test_biome` found the custom biome at `[0, 68, 64]` inside the custom dimension, plains was absent as expected, and entity data proved the joined player was in `compat20263:probe_dimension` (`/home/ubuntu/devin-evidence/dimension-helper/dimension-rcon-verification.log`, `/home/ubuntu/devin-evidence/dimension-helper/verify-inworld-visual.jsonlog`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/dimension-helper/dimension_generation_5min.mp4` is H.264 1920x1080 at 60 fps for 306.684 seconds, SHA-256 `a09b17de42fdf198f088d19f0e524a0f25a3882a80055677df0d01067b67630d`. Final review changes only hardened validation and produced byte-identical positive canonical/generated outputs in 21/21 hash comparisons, so this visual evidence remains valid (`/home/ubuntu/devin-evidence/dimension-helper/dimension_generation.png`, `/home/ubuntu/devin-evidence/dimension-helper/video-analysis.txt`, `/home/ubuntu/devin-evidence/dimension-helper/video-format.txt`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/canonical-hash-comparison-final.txt`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero plugin error lines, zero server/mod exception lines, only unlocked `CompatStone` remains, language keys contain only `item.compat20263.compat_stone`, no probe dimension/biome/generated outputs remain, and final Gradle clean removed `build/libs` (`/home/ubuntu/devin-evidence/dimension-helper/reviewfix/final-diagnostics.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/cleanup-feature.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/final-regenerate.log`, `/home/ubuntu/devin-evidence/dimension-helper/reviewfix/final-gradle-clean.log`) |

Safety note: `mcpext_create_dimension` is a typed canonical replacement for loose datapack-dimension automation, not a registration of legacy direct-file-write helpers into built-in MCP. It validates generator support, concrete terrain/fluid blocks, individual biome references, world-generation type, custom-effect registration/data-driven support, colors, numeric ranges, spawn-light consistency, unsupported dotted custom block references, and generated-output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written outputs semantically match the preview, and rolls back the element plus generated outputs on failure. Portal/igniter creation remains outside this initial migration slice. Legacy endpoint behavior remains unchanged.
## Built-in MCP dimension portal/igniter bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive portal creation | create default portal/igniter, custom portal frame/particle/sound/luminance/rarity/name, and portal-without-igniter dimensions | PASS; canonical JSON preserved defaults and custom values, generated portal block/shape/teleporter/blockstate/model outputs existed, custom igniter item/model outputs existed only when enabled, generated igniters were assigned to the vanilla tools creative tab, and generated Java contained the expected particle, sound, luminance, rarity, custom-frame, and no unresolved Minecraft-source placeholders (`/home/ubuntu/devin-evidence/dimension-portal/portal-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/dimension-portal/canonical-reviewfix-inspection.txt`) |
| Negative validation and rollback | portal settings without `enablePortal`, missing/nonexistent/path-like textures, item/tag/air/missing-custom frames, invalid luminance/rarity/particle/sound references, disabled-igniter settings, long igniter names, stale generated-output collision, and forced mutation-time write failure | PASS; invalid inputs were rejected before mutation or rolled back completely, including removal of the new element and all partial generated outputs after the forced write failure (`/home/ubuntu/devin-evidence/dimension-portal/portal-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/portal-probes-console.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harnesses | PASS; 70/70 core probes and 19/19 cross-generator probes passed through the final installed plugin (`/home/ubuntu/devin-evidence/dimension-portal/portal-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/cross-generator-probes.json`) |
| Cross-generator behavior | fresh MCreator instance per disposable NeoForge `1.21.1`, Java datapack, and Bedrock addon workspace | PASS; NeoForge `1.21.1` generated complete portal outputs, Java datapack generators rejected portal generation because complete Java mod portal output is unavailable, and the Bedrock addon rejected portal generation before mutation (`/home/ubuntu/devin-evidence/dimension-portal/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/dimension-portal/cross-generator-probes-console.log`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `5c426b002819e59948c7d79f8578369a76f23e0799f4ec0feffe9bcc83276d61`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 92 total/67 extension tools including `mcpext_create_dimension`, typed portal schema fields were present, legacy MCP exposed the unchanged 184-tool surface, and no extension duplicates were registered (`/home/ubuntu/devin-evidence/dimension-portal/plugin-install.sha256`, `/home/ubuntu/devin-evidence/dimension-portal/mcreator-launch-reviewfix.log`, `/home/ubuntu/devin-evidence/dimension-portal/builtin-bridge-check.log`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts, with the visual fixture, and after final cleanup/regeneration | PASS; all builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/dimension-portal/workspace-build-feature.log`, `/home/ubuntu/devin-evidence/dimension-portal/workspace-build-visual.log`, `/home/ubuntu/devin-evidence/dimension-portal/workspace-build-clean.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; the feature JAR packaged portal block/teleporter/shape/igniter classes, blockstates, portal/item models, dimension JSON, dimension-type JSON, and timeline JSON (`/home/ubuntu/devin-evidence/dimension-portal/jar-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/dimension-portal/matrix-final.json`, `/home/ubuntu/devin-evidence/dimension-portal/matrix-final-run.log`, `/home/ubuntu/devin-evidence/dimension-portal/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/dimension-portal/matrix-counts.txt`) |
| Runtime portal transition | launch the feature mod, force-load portal chunks, build the obsidian/portal fixture, join a real client, move the player through the portal, and inspect entity data over RCON | PASS; initial unloaded-chunk fill attempts were diagnosed and corrected with overworld forceloading. Post-movement RCON proved `Dev` was in `compat20263:portal_visual_proof` at `[100.5, 10.0, 116.69999998807907]`, demonstrating real dimension transition through the generated portal rather than command-only teleportation (`/home/ubuntu/devin-evidence/dimension-portal/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/dimension-portal/walk-validation-rcon.log`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/dimension-portal/dimension_portal_5min.mp4` is H.264 1920x1080 at 60 fps for 306.734 seconds, SHA-256 `31619b39b06445066e609d7e26fc9ba15f9ffa8ba09ba4efc671d66e370889d0`. The final screenshot and sampled frames show the generated portal embedded in purple custom-dimension terrain after the portal transition; post-review fixes affected validation, portable output detection, and creative-tab registration but not portal rendering or transition behavior (`/home/ubuntu/devin-evidence/dimension-portal/dimension_portal.png`, `/home/ubuntu/devin-evidence/dimension-portal/video-format.txt`, `/home/ubuntu/devin-evidence/dimension-portal/video-analysis.txt`, `/home/ubuntu/devin-evidence/dimension-portal/video-contact-sheet.jpg`, `/home/ubuntu/devin-evidence/dimension-portal/dimension_portal_5min_ffmpeg.log`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, final build, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero precise plugin error lines, zero server/mod exception lines, only unlocked `CompatStone` remains, no probe portal/generated outputs remain, and final Gradle clean removed `build/libs` (`/home/ubuntu/devin-evidence/dimension-portal/final-diagnostics.log`, `/home/ubuntu/devin-evidence/dimension-portal/generate-test-report.log`, `/home/ubuntu/devin-evidence/dimension-portal/cleanup-feature.log`, `/home/ubuntu/devin-evidence/dimension-portal/final-gradle-clean.log`) |

Safety note: `mcpext_create_dimension` portal support is a typed canonical extension of the canonical dimension pipeline, not registration of legacy direct-file-write helpers into built-in MCP. Portal generation defaults off, is limited to Java-base generators with complete portal output, validates frame/particle/sound/texture/igniter settings before mutation, preflights Minecraft source-code extraction needed by canonical portal templates, verifies written outputs against the no-write canonical preview, and rolls back element/generated outputs on failure. Legacy endpoint behavior remains unchanged.
## Built-in MCP ore-feature generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive ore creation | create default ore, custom `CompatStone`/deepslate/triangular/plains-restricted ore, existing workspace block-tag target ore in both alias and explicit-namespace forms, canonical-editor height-boundary ore, dense visual ore, and duplicate-output fixtures | PASS; canonical Feature XML contained the ore target/state and placement chain, generated configured/placed feature JSON matched requested size/discard/count/height/biome values, NeoForge biome modifiers used `neoforge:add_features`/`underground_ores`, and generated outputs were packaged into the JAR (`/home/ubuntu/devin-evidence/ore-feature/ore-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/ore-feature/jar-inspection.txt`) |
| Negative validation and rollback | invalid ore blocks, malformed/external/missing custom/unknown vanilla/item-only target tags, numeric range violations, inverted heights, invalid distributions/generation steps, tag/external/missing/duplicate biome restrictions, duplicate elements, stale generated-output collisions, and forced mutation-time generation failure | PASS; invalid inputs were rejected before mutation or rolled back completely, including removal of the new element and all partial generated outputs after the forced write failure (`/home/ubuntu/devin-evidence/ore-feature/ore-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/ore-probes.stdout.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harnesses | PASS; 90/90 core probes and 32/32 cross-generator probes passed through the final installed plugin (`/home/ubuntu/devin-evidence/ore-feature/ore-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/cross-generator-probes.json`) |
| Cross-generator behavior | fresh MCreator instance per disposable `neoforge-1.21.1`, `datapack-26.3.x`, `datapack-1.21.1`, and `addon-26.5x` workspace | PASS; `neoforge-1.21.1` created configured/placed ore feature output, both Java datapack generators were rejected before mutation because they do not attach feature elements to biomes, and the Bedrock addon rejected unsupported feature generation before mutation (`/home/ubuntu/devin-evidence/ore-feature/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/ore-feature/crossgen-final.log`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `f8640787b76b655affd717ceedb4ebfd680c169a68f4879288e7c09772671126`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 93 total/68 extension tools including `mcpext_create_ore_feature` with the final typed schema, legacy MCP exposed the unchanged 184-tool surface, and no legacy ore duplicates were registered (`/home/ubuntu/devin-evidence/ore-feature/plugin-install.sha256`, `/home/ubuntu/devin-evidence/ore-feature/mcreator-launch-final.log`, `/home/ubuntu/devin-evidence/ore-feature/builtin-bridge-check.log`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with feature artifacts and `clean build` after final cleanup/regeneration | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/ore-feature/workspace-build-feature-final.log`, `/home/ubuntu/devin-evidence/ore-feature/workspace-build-clean.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; the feature JAR packaged configured ore JSON, placed feature JSON, and NeoForge biome-modifier JSON for all positive ore features (`/home/ubuntu/devin-evidence/ore-feature/jar-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/ore-feature/mcp_matrix_results.json`, `/home/ubuntu/devin-evidence/ore-feature/matrix-final.stdout.log`, `/home/ubuntu/devin-evidence/ore-feature/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/ore-feature/matrix-counts.txt`) |
| Runtime ore generation | launch the feature mod, force-load overworld chunks, scan a generated volume, carve/light a room, and inspect player position over RCON | PASS; the final run force-loaded 20 overworld chunks before generation setup. The pre-join scan replaced 8092 redstone ore blocks and the post-join independent scan replaced 16061 redstone ore blocks with air, proving dense generated ore in two fresh natural volumes; room carve/floor/glowstone commands and player teleport/entity data succeeded (`/home/ubuntu/devin-evidence/ore-feature/worldgen-rcon-verification-final.log`, `/home/ubuntu/devin-evidence/ore-feature/verify-inworld-visual-final.jsonlog`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/ore-feature/ore_feature_final_5min.mp4` is H.264 1920x1080 at 60 fps for 306.483 seconds, SHA-256 `2cb2f13b2fff18db98d09df7c2a6d3cb3504426aa6547f59c33959924157ae25`. Final screenshot and sampled frames show dense visible redstone ore in the carved underground wall (`/home/ubuntu/devin-evidence/ore-feature/ore_feature_final.png`, `/home/ubuntu/devin-evidence/ore-feature/video-format-final.txt`, `/home/ubuntu/devin-evidence/ore-feature/video-analysis-final.txt`, `/home/ubuntu/devin-evidence/ore-feature/video-contact-sheet-final.jpg`, `/home/ubuntu/devin-evidence/ore-feature/ore_feature_final_5min_ffmpeg.log`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, final clean build, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero precise plugin error lines, zero server exception/error lines, only unlocked `CompatStone` remains, no probe ore/generated outputs remain, and final Gradle clean removed `build/libs` (`/home/ubuntu/devin-evidence/ore-feature/final-diagnostics.log`, `/home/ubuntu/devin-evidence/ore-feature/generate-test-report-final.log`, `/home/ubuntu/devin-evidence/ore-feature/postcleanup-validation.log`, `/home/ubuntu/devin-evidence/ore-feature/error-scan-summary.txt`, `/home/ubuntu/devin-evidence/ore-feature/cleanup-verification.txt`, `/home/ubuntu/devin-evidence/ore-feature/final-gradle-clean.log`) |

Safety note: `mcpext_create_ore_feature` is a typed canonical replacement for loose datapack-ore automation, not a registration of legacy direct-file-write helpers into built-in MCP. It validates ore blocks, replacement tags against active-version vanilla block-tag data or workspace tags, biome restrictions, generation-step support, canonical-editor height ranges, height distribution, biome-attachment output support, and generated-output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written outputs semantically match the preview, and rolls back element/generated outputs on failure. Legacy endpoint behavior remains unchanged.

## Built-in MCP block-feature generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive simple-block creation | create default stone simple-block, custom `CompatStone`/triangular/plains-restricted/schedule-tick simple-block, canonical-editor height-boundary feature, dense glowstone visual feature, and duplicate-output fixtures | PASS; canonical Feature XML contained the simple-block state and placement chain, generated configured/placed feature JSON matched requested count/height/biome/schedule-tick values, NeoForge biome modifiers used `neoforge:add_features`/`underground_decoration`, and generated outputs were packaged into the JAR (`/home/ubuntu/devin-evidence/block-feature/block-probes.json`, `/home/ubuntu/devin-evidence/block-feature/canonical-generated-inspection.txt`, `/home/ubuntu/devin-evidence/block-feature/jar-inspection.txt`) |
| Positive block-column creation | create a redstone-block column with count 8, height 7, `UP` direction, tip priority, and dense visual columns | PASS; canonical Feature XML contained the advanced block-column mutator/layer/predicate chain, generated configured feature JSON contained direction/layer/allowed-placement/priority values, and placed feature JSON contained the requested count/height placement (`/home/ubuntu/devin-evidence/block-feature/block-probes.json`, `/home/ubuntu/devin-evidence/block-feature/canonical-generated-inspection.txt`) |
| Negative validation and rollback | invalid feature types, item/tag/air/missing custom block references, numeric range violations, inverted heights, invalid distributions/generation steps, tag/external/missing/duplicate biome restrictions, incompatible simple/column options, invalid column heights/directions, duplicate elements, stale generated-output collisions, and forced mutation-time generation failure | PASS; invalid inputs were rejected before mutation or rolled back completely, including removal of the new element and all partial generated outputs after the forced write failure (`/home/ubuntu/devin-evidence/block-feature/block-probes.json`, `/home/ubuntu/devin-evidence/block-feature/block-probes-reviewfix.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harnesses | PASS; 80/80 core probes and 38/38 cross-generator probes passed through the final installed plugin (`/home/ubuntu/devin-evidence/block-feature/block-probes.json`, `/home/ubuntu/devin-evidence/block-feature/cross-generator-probes.json`) |
| Cross-generator behavior | fresh MCreator instance per disposable `neoforge-1.21.1`, `datapack-26.3.x`, `datapack-1.21.1`, and `addon-26.5x` workspace | PASS; `neoforge-1.21.1` created configured/placed block-column output, rejected unsupported `scheduleTick` before mutation while accepting simple blocks without that option, both Java datapack generators were rejected before mutation because they do not attach feature elements to biomes (including a `CrystalBiomeModifier` regression case whose placed-feature filename contains `biome_modifier`), and the Bedrock addon rejected unsupported feature generation before mutation (`/home/ubuntu/devin-evidence/block-feature/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/block-feature/crossgen-reviewfix.log`, `/home/ubuntu/devin-evidence/block-feature/review-fix-verification.txt`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `9fe3db89e32540566be789ef93dd91038f694a482f6aa68ce5a0fae695463aae`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 94 total/69 extension tools including `mcpext_create_block_feature` with the final typed schema, legacy MCP exposed the unchanged 184-tool surface, and no legacy duplicates were registered (`/home/ubuntu/devin-evidence/block-feature/plugin-install.sha256`, `/home/ubuntu/devin-evidence/block-feature/mcreator-launch-reviewfix.log`, `/home/ubuntu/devin-evidence/block-feature/mcreator-launch-clean-final.log`, `/home/ubuntu/devin-evidence/block-feature/final-launch-workspace-check.log`, `/home/ubuntu/devin-evidence/block-feature/builtin-bridge-check.log`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with visual feature artifacts and `clean build` after final cleanup/regeneration | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/block-feature/workspace-build-visual.log`, `/home/ubuntu/devin-evidence/block-feature/workspace-build-clean.log`) |
| JAR inspection | inspect packaged feature JAR entries | PASS; the feature JAR packaged configured feature JSON, placed feature JSON, and NeoForge biome-modifier JSON for both visual simple-block and block-column features (`/home/ubuntu/devin-evidence/block-feature/jar-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/block-feature/matrix-final.json`, `/home/ubuntu/devin-evidence/block-feature/matrix-final-run.log`, `/home/ubuntu/devin-evidence/block-feature/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/block-feature/matrix-counts.txt`) |
| Runtime block-feature generation | launch the feature mod, force-load overworld chunks, scan generated volumes, carve a chamber, and inspect player position over RCON | PASS; the final run force-loaded 49 overworld chunks before generation setup. The pre-join scan replaced 450 generated redstone blocks in one fresh natural volume; independent post-join scans replaced 535 redstone blocks and 58 glowstone blocks in a second volume plus 53 glowstone blocks in the first volume, proving dense generated block-column and simple-block output. Chamber carve commands and player teleport/entity data succeeded; a live adjustment removed inflowing water and placed an invisible barrier floor for the final capture (`/home/ubuntu/devin-evidence/block-feature/verify-inworld-visual.jsonlog`, `/home/ubuntu/devin-evidence/block-feature/worldgen-scan-rcon.log`, `/home/ubuntu/devin-evidence/block-feature/live-visual-adjustments-rcon.log`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/block-feature/block_feature_5min.mp4` is H.264 1920x1080 at 60 fps for 306.65 seconds, SHA-256 `85877cd96f36e4f537ad64c0263dc933161422e6e53abf6cdd578997185a2215`. Final screenshot and sampled frames show dense visible redstone block columns plus exposed glowstone/simple-block formations in the carved underground chamber (`/home/ubuntu/devin-evidence/block-feature/block_feature.png`, `/home/ubuntu/devin-evidence/block-feature/video-format.txt`, `/home/ubuntu/devin-evidence/block-feature/video-analysis.txt`, `/home/ubuntu/devin-evidence/block-feature/video-contact-sheet.jpg`, `/home/ubuntu/devin-evidence/block-feature/block_feature_5min_ffmpeg.log`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, final clean build, and final Gradle clean | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, zero precise plugin error lines, zero server exception/error lines, only unlocked `CompatStone` remains, no probe feature/generated outputs remain, and final Gradle clean removed `build/libs` (`/home/ubuntu/devin-evidence/block-feature/final-diagnostics.log`, `/home/ubuntu/devin-evidence/block-feature/generate-test-report-final.log`, `/home/ubuntu/devin-evidence/block-feature/postcleanup-validation.log`, `/home/ubuntu/devin-evidence/block-feature/mcreator-launch-clean-final.log`, `/home/ubuntu/devin-evidence/block-feature/error-scan-summary.txt`, `/home/ubuntu/devin-evidence/block-feature/cleanup-verification.txt`, `/home/ubuntu/devin-evidence/block-feature/final-gradle-clean.log`) |

Safety note: `mcpext_create_block_feature` is a typed canonical replacement for the non-ore loose datapack-feature cases, not a registration of legacy direct-file-write helpers into built-in MCP. It validates feature type, concrete blocks, biome restrictions, generation-step support, canonical-editor height ranges, height distribution, feature-specific option applicability, biome-attachment output support, and generated-output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written outputs semantically match the preview, and rolls back element/generated outputs on failure. Legacy endpoint behavior remains unchanged.

## Built-in MCP mcfunction generation bridge verification

| Scenario | Input/action | Result |
|----------|--------------|--------|
| Positive function creation | create a default function and a nested `visual/nested_probe` function preserving comment and blank lines | PASS; canonical Function XML/JSON stored `namespace=mod`, the requested resource path, and exact command text; generated `.mcfunction` output exactly matched canonical input (`/home/ubuntu/devin-evidence/mcfunction/mcfunction-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/canonical-generated-inspection.txt`) |
| Negative validation and rollback | duplicate elements/resource locations, empty or comment-only commands, leading or whitespace-indented slash, embedded newline, control characters, malformed/unsafe resource paths, stale generated outputs, and forced mutation-time write failure | PASS; invalid inputs were rejected before mutation or rolled back completely, including removal of the new element and generated output after the forced write failure (`/home/ubuntu/devin-evidence/mcfunction/mcfunction-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/mcfunction-probes-reviewfix.log`) |
| Probe totals | final-build positive/negative/collision/rollback probe harnesses | PASS; 56/56 core probes passed through the final installed plugin and 57/57 cross-generator probes passed through the final installed plugin (`/home/ubuntu/devin-evidence/mcfunction/mcfunction-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/cross-generator-probes.json`) |
| Cross-generator behavior | fresh MCreator instance per disposable `neoforge-1.21.1`, `datapack-26.3.x`, `datapack-1.21.1`, and `addon-26.5x` workspace | PASS; all four generators emitted canonical function output at the expected Java `data/<namespace>/function/` or Bedrock `functions/` path, Java results returned namespaced `modid:path` identifiers while the Bedrock addon returned namespace-free `path`, duplicate resource locations were rejected, and disposable workspaces were restored (`/home/ubuntu/devin-evidence/mcfunction/cross-generator-probes.json`, `/home/ubuntu/devin-evidence/mcfunction/crossgen-reviewfix.log`) |
| Plugin load and built-in registration | install final plugin ZIP SHA-256 `8a915f217314b9936a0260568b9f03400f685820dc978890954c641d45e63af5`, restart MCreator 2026.3.49611 on GPU `:0`, and enumerate MCP tools | PASS; built-in MCP exposed 95 total/70 extension tools including `mcpext_create_mcfunction` with typed `elementName`/`functionName`/`commands` schema fields, legacy MCP exposed the unchanged 184-tool surface, and no legacy duplicates were registered (`/home/ubuntu/devin-evidence/mcfunction/plugin-install.sha256`, `/home/ubuntu/devin-evidence/mcfunction/mcreator-launch-clean-final.log`, `/home/ubuntu/devin-evidence/mcfunction/builtin-bridge-check.log`, `/home/ubuntu/devin-evidence/mcfunction/final-launch-workspace-check.log`) |
| Direct workspace builds | `GRADLE_USER_HOME=/home/ubuntu/.mcreator/gradle bash gradlew build` with visual function artifacts and `clean build` after final cleanup/regeneration | PASS; both builds ended `BUILD SUCCESSFUL` (`/home/ubuntu/devin-evidence/mcfunction/workspace-build.log`, `/home/ubuntu/devin-evidence/mcfunction/workspace-build-clean.log`) |
| JAR inspection | inspect packaged function JAR entries | PASS; the feature JAR packaged `data/compat20263/function/visual/nested_probe.mcfunction` and `data/compat20263/function/visual/showcase.mcfunction` with exact canonical contents (`/home/ubuntu/devin-evidence/mcfunction/jar-inspection.txt`, `/home/ubuntu/devin-evidence/mcfunction/canonical-generated-inspection.txt`) |
| Legacy regression matrix | full legacy `scripts/mcp_test.py matrix` plus exact persistent-baseline comparison | PASS; 123 ok, 59 expected validation/prerequisite errors, 2 intentional skips, 0 exceptions across 184 legacy tools; exact per-tool status parity had 184/184 matches and 0 differences (`/home/ubuntu/devin-evidence/mcfunction/matrix-final.json`, `/home/ubuntu/devin-evidence/mcfunction/matrix-final-run.log`, `/home/ubuntu/devin-evidence/mcfunction/matrix-comparison.txt`, `/home/ubuntu/devin-evidence/mcfunction/matrix-counts.txt`) |
| Runtime function execution | launch the feature mod, join a real client, execute `function compat20263:visual/showcase` over RCON, and inspect player position | PASS; RCON returned `Running function compat20263:visual/showcase`, the function chat line `MCP visual function showcase activated` appeared in-game, and entity data confirmed the player at `[455.5, 121.0, 426.5]` facing the showcase (`/home/ubuntu/devin-evidence/mcfunction/verify-inworld-visual.jsonlog`) |
| Visual verification | real-display GPU Minecraft client, server/client join, screenshot plus >=5-minute 1080p60 video | PASS; `/home/ubuntu/devin-evidence/mcfunction/mcfunction_visual_5min.mp4` is H.264 1920x1080 at 60 fps for 306.983 seconds, SHA-256 `e3f4252c987da1c0c8d6ebfe957acaa5051a5acf46b11304810efa9f9f830571`. Final screenshot and sampled frames show the function-built blackstone/glowstone/redstone/gold showcase with corner pillars and an active beacon beam; the 5-second frame includes the RCON function activation chat message (`/home/ubuntu/devin-evidence/mcfunction/mcfunction_visual.png`, `/home/ubuntu/devin-evidence/mcfunction/video-format.txt`, `/home/ubuntu/devin-evidence/mcfunction/video-analysis.txt`, `/home/ubuntu/devin-evidence/mcfunction/video-contact-sheet.jpg`, `/home/ubuntu/devin-evidence/mcfunction/mcfunction_visual_5min_ffmpeg.log`) |
| Diagnostics and cleanup | final validation, build diagnostics, generated test report, plugin/server log scan, artifact scan, regeneration, final clean build, and artifact cleanup | PASS; validation `valid=true`/`warningCount=0`, diagnostics `errorCount=0`/`errors=[]`, generated test report errors 0 and recipe parse errors 0, precise final scans found zero plugin/exception/error lines in clean final logs, only unlocked `CompatStone` remains, no probe function/generated outputs remain, and `build/libs` is absent (`/home/ubuntu/devin-evidence/mcfunction/final-diagnostics.log`, `/home/ubuntu/devin-evidence/mcfunction/final-test-report.log`, `/home/ubuntu/devin-evidence/mcfunction/error-scan-summary.txt`, `/home/ubuntu/devin-evidence/mcfunction/cleanup-verification.txt`, `/home/ubuntu/devin-evidence/mcfunction/final-artifact-cleanup.log`) |

Safety note: `mcpext_create_mcfunction` is a typed canonical replacement for loose `.mcfunction` direct-file automation, not a registration of legacy direct-file-write helpers into built-in MCP. It validates generator function support, resource-path safety, command-line shape, executable content, logical resource collisions, exact canonical output path/content, and stale output collisions before mutation. Creation uses MCreator's canonical no-write generation preview plus generated-JSON validation/generation/history checkpoints, verifies written output exactly matches the preview, and rolls back element/generated outputs on failure. Legacy endpoint behavior remains unchanged.
