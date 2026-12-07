# MCP Tool Disposition Matrix

Generated: `2026-12-07` from `scripts/generate_tool_disposition.py`.

This matrix is the machine-readable migration baseline for making MCreatorMCP a true extension of MCreator's built-in MCP. It classifies thin duplicate tools for removal while retaining unique or meaningfully higher-level extension and companion capabilities.

## Summary

- Existing unique MCreatorMCP tools: **184**
- Upstream built-in MCP tools: **25**
- Remove/deprecate duplicates: **82**
- Built-in extension candidates: **87**
- Companion/automation tools: **15**

Detailed machine-readable rows are in [`mcp-tool-disposition.json`](mcp-tool-disposition.json).

## Tool rows

| Tool | Disposition | Target | Phase | Upstream replacement |
|---|---|---|---|---|
| `createWorkspace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `buildWorkspace` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | build |
| `getWorkspaceInfo` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace |
| `getWorkspaceSettings` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace WORKSPACE_SETTINGS |
| `updateWorkspaceSettings` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `regenerateCode` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `createModWithTemplate` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `compareElementVersions` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `createBackup` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listBackups` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `restoreBackup` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listElementFolders` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `createElementFolder` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `moveElementsToFolder` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `exportWorkspace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `importWorkspace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listRecentWorkspaces` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `openWorkspace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listInstalledPlugins` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listModAPIs` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `enableModAPI` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `disableModAPI` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listModElements` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace MOD_ELEMENTS |
| `listModElementTypes` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace SUPPORTED_MOD_ELEMENT_TYPES |
| `getElementProperties` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition READ |
| `searchElements` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace filter |
| `deleteElement` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition REMOVE |
| `validateElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `validateWorkspace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `createElement` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createHudOverlay` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createInteractiveGui` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createAchievement` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createArmor` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createArmortrim` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createAttribute` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createBannerpattern` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createBiome` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createBlock` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createCommand` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createDamagetype` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createDimension` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createCode` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createEnchantment` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createFeature` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createFluid` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createFunction` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createGamerule` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createGui` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createItem` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createItemextension` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createKeybind` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createLivingentity` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createLoottable` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createOverlay` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createPainting` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createParticle` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createPlant` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createPotion` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createPotioneffect` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createProjectile` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createRecipe` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createSpecialentity` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createStructure` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createTab` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createTool` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createVillagerprofession` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `createVillagertrade` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD |
| `registerLootTable` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `registerAdvancement` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `registerFunction` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createVariable` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | variable ADD |
| `createProcedureAndAttach` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createTag` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | tag |
| `createCreativeTab` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBeblock` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBebiome` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBeentity` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBeitem` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBescript` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockItem` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockBlock` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockEntity` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockTexturePack` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockResourcePack` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createBedrockBehaviorPack` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `buildBedrockProject` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `exportBedrockAddon` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createBedrockBehaviorJson` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | get_mod_element_schema + mod_element_definition ADD for the active generator |
| `createTextureSet` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createRecipeChain` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createModelFromDefinition` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createSoundEvent` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createParticleEffect` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `updateElementProperties` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition PATCH |
| `updateProcedure` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition PATCH or REPLACE |
| `deleteProcedure` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition REMOVE |
| `cloneElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `renameElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `moveElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `editRecipe` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition PATCH or REPLACE |
| `editAdvancement` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition PATCH or REPLACE |
| `editLootTable` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition PATCH or REPLACE |
| `exportElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `importElement` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `cloneElements` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `renameElements` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `deleteElements` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `searchAndReplace` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `createProcedure` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | mod_element_definition ADD plus Blockly tools |
| `getEventProcedures` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `updateEventProcedure` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `registerEventListener` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `listProcedureTemplates` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `applyProcedureTemplate` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `listProcedures` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace filtered to procedures |
| `createAIBehavior` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `addAIGoal` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createCustomJava` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | project_file_edit plus canonical custom-code element flow |
| `editCustomJava` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | project_file_edit |
| `addMixinStub` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `addGradleDependency` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `editAccessTransformer` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `editServerProperties` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listTexturesByType` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace texture list types |
| `importTexture` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | create_texture IMPORT |
| `deleteTexture` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `listModels` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace model list types |
| `listAnimations` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `importAnimation` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `deleteAnimation` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `importModel` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | import_model |
| `deleteModel` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `getAssetMetadata` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `validateModel` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `convertModel` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `processTexture` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `generateMcmeta` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `convertBlockbenchModel` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `bindCustomModel` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `generateTextureFromPrompt` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `listWorkspaceVariables` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace MOD_VARIABLES |
| `updateVariable` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `deleteVariable` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | variable REMOVE |
| `getLocalizations` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `setLocalization` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `addLanguage` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `updateTag` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | tag |
| `deleteTag` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listTags` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | query_workspace MOD_TAGS |
| `listCreativeTabs` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `updateCreativeTabs` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `switchGenerator` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `listGenerators` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `buildForJavaEdition` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | build |
| `exportResourcePack` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `exportBehaviorPack` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `deployToGameFolder` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `runGradleTask` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `exportModrinth` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
| `runCIBuild` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `runClient` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | run_client |
| `runServer` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `generateTestReport` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `verifyServerLoads` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `verifyClientLoads` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `executeServerCommand` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `runTestScenario` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `verifyInWorld` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `verifyClientInGame` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `publishToModrinth` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `publishToCurseForge` | `companion_automation` | `companion-endpoint` | `phase-7-companion-redesign` | — |
| `createDatapackFeature` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackStructure` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackOre` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackBiome` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackDimension` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackDimensionType` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createDatapackCarver` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `createMcfunction` | `bridge_builtin_extension` | `builtin-mcp` | `phase-5-canonical-helper-rewrite` | — |
| `getLatestLog` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | run_dir_files |
| `getGradleLog` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | read_console or run_dir_files |
| `getBuildProgress` | `remove_duplicate` | `none` | `phase-6-deprecate-then-remove` | build IS_GRADLE_RUNNING |
| `diagnoseBuildErrors` | `bridge_builtin_extension` | `builtin-mcp` | `phase-4-lifecycle-diagnostics` | — |
