# Quickstart: finding the right tool

The extension surface has 150+ `mcpext_*` tools plus the legacy endpoints, all documented
individually in `MCP_FUNCTIONS.md`. This guide is the discovery path: find the task you
want below, use the listed tools, and follow the linked end-to-end example when one exists.

## Orientation in two minutes

1. **Two servers, two roles.** The legacy plugin endpoint (`http://localhost:5175/mcp`)
   carries workspace lifecycle, builds, exports, and the `verifyInWorld` harness. The
   built-in MCreator MCP bridge (`http://localhost:3025/mcp`) carries the `mcpext_*`
   element-orchestration tools. Composition scripts typically create/open the workspace
   through the legacy endpoint, then write elements through the bridge.
2. **Always rebind before writing.** `mcpext_open_workspace` returns
   `workspaceSelectedForMcp` — hard-stop unless it is true. The built-in MCP serves the
   window whose toolbar MCP toggle is selected, not the last-opened one, so scripted writes
   land in the wrong workspace without this preflight. See any `examples/*-showcase/compose-*.py`.
3. **Everything is canonical.** `mcpext_*` tools never bypass MCreator's schema-driven
   validation/generation: invalid input is rejected before mutation, generated code is
   real generated code, and failed multi-step operations roll back.
4. **Proving it in-game** is what `examples/*/run-inworld-visual.py` scripts are for:
   RCON assertions plus strict 1080p60 synchronized-audio captures through `verifyInWorld`.

## I want to...

### ...make my first visible thing in the world
Fastest path to something on screen: `mcpext_create_texture_set` → `mcpext_create_block`
→ `mcpext_create_ore_feature` so it generates in terrain. For a full scripted pipeline in
a fresh workspace, copy `examples/visible-mod-showcase/`.

### ...add content (blocks, items, tools, armor)
| Task | Tools |
|---|---|
| Block / item / tool / plant | `mcpext_create_block`, `mcpext_create_item`, `mcpext_create_tool`, `mcpext_create_plant` |
| Item flavor variants (food, fuel, ranged) | `mcpext_create_item_extension` |
| Armor set with textures | `mcpext_create_armor_set` (+ set bonus: `mcpext_create_armor_set_bonus`) |
| Full ore→ingot→tools progression | `mcpext_create_material_progression` or `mcpext_create_ore_material` |
| Matching tool families | `mcpext_create_tool_set` |
| Enchantments / potions / effects | `mcpext_create_enchantment`, `mcpext_create_potion`, `mcpext_create_potion_effect` |
| Textures in batch | `mcpext_create_texture_set` (atomic); edit with `mcpext_process_texture`, animate with `mcpext_generate_mcmeta` |
| Custom models | `mcpext_create_json_model`, `mcpext_convert_blockbench_model`, `mcpext_convert_obj_model`, bind with `mcpext_bind_custom_model` |

### ...change how the world generates
| Task | Tools |
|---|---|
| Ores, springs, disks, geodes, lakes, deltas | one tool per vanilla feature shape: `mcpext_create_ore_feature`, `mcpext_create_spring_feature`, `mcpext_create_disk_feature`, `mcpext_create_geode_feature`, ... (28 canonical feature tools, all `mcpext_create_*_feature`) |
| Trees of every vanilla shape | `mcpext_create_tree_feature`, `mcpext_create_cherry_tree_feature`, `mcpext_create_spruce_tree_feature`, ... |
| Caves and canyons carved through terrain | `mcpext_create_carver` |
| Vanilla structures the generator does not template (dungeons, fossils, ice spikes) | `mcpext_create_raw_worldgen_feature` |
| Custom biome / dimension | `mcpext_create_biome`, `mcpext_create_dimension` (or full realm with portal: `mcpext_create_dimension_realm`) |
| Structures with loot | `mcpext_create_structure`, `mcpext_create_treasure_structure` |

### ...create mobs, bosses, and gameplay events
| Task | Tools |
|---|---|
| Creature with animation | `mcpext_create_animated_creature` (AI building blocks: `mcpext_create_ai_behavior`) |
| Natural spawning in the wild | `mcpext_create_natural_spawn` |
| Boss fight | `mcpext_create_boss_encounter`, arena: `mcpext_create_boss_arena` |
| Wave-defense invasion event | `mcpext_create_raid_invasion` |
| Villager trading economy | `mcpext_create_villager_economy` (or atomic pieces: `mcpext_create_villager_profession`, `mcpext_create_villager_trade`) |
| Custom fishing mechanic | `mcpext_create_custom_fishing_mechanic` |

### ...add mechanics, logic, and interactivity
| Task | Tools |
|---|---|
| Logic on events (block right-click, entity tick, ...) | `mcpext_apply_procedure_template` for common patterns; `mcpext_update_event_procedure` with Blockly XML for custom logic; inspect with `mcpext_get_event_procedures` |
| Reusable procedure then attach | `mcpext_create_procedure_and_attach` |
| Interactive GUI with buttons/slots | `mcpext_create_interactive_gui` — **coordinates are WYSIWYG-canvas positions, not panel-relative**; see `examples/gui-fluid-depth/` |
| HUD text/overlays | `mcpext_create_hud_overlay` |
| Custom fluids | `mcpext_create_fluid` |
| Keybinds / commands / game rules | `mcpext_create_keybind`, `mcpext_create_command`, `mcpext_create_game_rule` |
| Loot tables and drop injection | `mcpext_create_loot_table` (`lootTableToModify` injects into vanilla tables) |
| mcfunction scripts | `mcpext_create_mcfunction` |
| Recipes in chains | `mcpext_create_recipe_chain` |
| Projectiles / weapons / wands | `mcpext_create_projectile`, `mcpext_create_projectile_wand`, `mcpext_create_elemental_weapon` |

### ...organize and manage the workspace
| Task | Tools |
|---|---|
| Folders / rename / clone | `mcpext_create_element_folder`, `mcpext_move_elements_to_folder`, `mcpext_rename_element(s)`, `mcpext_clone_element(s)` |
| Localization | `mcpext_add_language`, `mcpext_set_localization`, `mcpext_get_localizations` |
| Backup / restore / history | `mcpext_create_backup`, `mcpext_list_backups`, `mcpext_restore_backup`, `mcpext_compare_element_versions` |
| Validate / regenerate / diagnose | `mcpext_validate_workspace`, `mcpext_validate_element`, `mcpext_regenerate_code`, `mcpext_diagnose_build_errors` |
| Creative tabs / variables / tags | `mcpext_create_creative_tab`, `mcpext_update_creative_tab_order`, `mcpext_update_variable`, `mcpext_delete_tag` |
| Workspace settings / mod APIs | `mcpext_update_workspace_settings`, `mcpext_enable_mod_api` |
| Search-and-replace across elements | `mcpext_search_and_replace` |

### ...ship it or target Bedrock
| Task | Tools |
|---|---|
| Export mod / modrinth pack | legacy export tools, `mcpext_export_modrinth` |
| Bedrock behavior packs | `mcpext_create_bedrock_behavior_json` → `mcpext_export_bedrock_addon` (Java-only tools reject Bedrock generators before mutation) |
| End-to-end Bedrock verification | `scripts/bedrock_e2e_verify.py` — boots a real Bedrock Dedicated Server |

### ...prove it works in-game
`verifyInWorld` (legacy endpoint) boots server+client, runs setup commands, accepts
post-join commands, records strict smoothness-validated video with synchronized audio,
and answers RCON probes. Non-obvious requirements, all learned empirically:

- It runs commands in whichever workspace the legacy endpoint currently serves — do the
  `getWorkspaceInfo` preflight first (`examples/gui-fluid-depth/run-inworld-visual.py`).
- Recording starts ~11 s after the player joins: input-driven interaction timelines must
  gate on the capture actually recording, not on join time.
- Inventory assertions must parse SNBT `count: N` entries, not count id-string occurrences.
- `execute if`-style oracle probes are non-vacuous only when you assert on the parsed
  `Test passed`/`Test failed` response text, never on echoed command output.
- On a fresh boot, create the `$XDG_RUNTIME_DIR/pulse/native` symlink bridge BEFORE the
  client starts — capture infrastructure creates it lazily at first recording, and a client
  booted earlier runs mute (OpenAL device-open failure), failing the synchronized-audio
  gate with digital silence.
- Strict-capture scenes need frame-to-frame motion inside the center analysis crop: a
  static scene with effects near the frame edge fails the low-motion oracle even when the
  proof content is perfect. Continuous particle bursts plus slow camera rotation in the
  hold stage are the reliable pattern.

## Reference compositions (working, in-world-proven)

- `examples/visible-mod-showcase/` — full pipeline: materials, dimension, boss, lava fishing, villager economy
- `examples/emberlands-showcase/` — worldgen features, armor set bonus, elemental weapon
- `examples/frostreach-showcase/` — projectile wand, animated creature, treasure structure
- `examples/verdant-showcase/` — plants, potions, enchantments, music disc, HUD overlay
- `examples/clockwork-showcase/` — workspace-management/utility tools in scripted workflows
- `examples/gui-fluid-depth/` — interactive GUI click-chain and fluid submersion verification
- `examples/fx-depth/` — particle effects and projectile-in-flight verification
- `examples/abyssfall-showcase/` — capstone boss battle: arena worldgen, raid waves, natural spawns, wand combat in one mod
- `examples/rules-overlay-depth/` — game-rule behavioral proof (resolution/toggle/persistence) and HUD overlay rendering
