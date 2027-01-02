# MCreator MCP Integration Plugin

A lightweight Model Context Protocol (MCP) server implementation for MCreator that enables LLM applications to interact with MCreator workspaces, build projects, manage mod elements, and access workspace resources.

## Development environment setup

The plugin compiles with a Java 25 toolchain while its Gradle 8.7 wrapper must launch on an older JVM. Register a Java 25 installation in your user-level `~/.gradle/gradle.properties` (never in the committed project `gradle.properties`, which is shared with CI): `org.gradle.java.installations.paths=/path/to/jdk25`. On the development VM this points at the JDK bundled with the MCreator installation. The wrapper itself can launch on the system Java 21.

## Project status and provenance

This repository began as a fork of [`modpotato/MCreatorMCP`](https://github.com/modpotato/MCreatorMCP/). It has since been expanded and changed enough that it is maintained as its own independent project and repository rather than as a lightweight downstream copy. That independence is about project direction and maintenance: it does not erase upstream authorship or licensing. The upstream MIT copyright and permission notice remains preserved in [LICENSE](LICENSE), and upstream provenance is also documented in [NOTICE](NOTICE).

MCreatorMCP is an unofficial, independent extension for MCreator. It is not affiliated with, endorsed by, or sponsored by Pylo.

## Features

### 🛠️ **Direct Integration**
- Native MCP server implementation without external dependencies
- Direct MCreator API integration for optimal performance
- JSON-RPC 2.0 protocol compliance according to MCP specification
- No separate JAR processes or IPC overhead

### 🔧 **Core Tools**
- **Workspace Management**: Build, regenerate code, get info, settings
- **Element Operations**: List, create, edit, delete mod elements
- **Testing**: Run Minecraft client/server with mods
- **Resources**: Access workspace overview, elements, project structure

### 🌐 **Multiple Transport Support**
- **HTTP**: `http://localhost:<port>/mcp` (standard MCP protocol)
- **SSE**: `http://localhost:<port>/mcp/sse` (legacy compatibility)
- **Stdio**: Traditional MCP client support
- **Health**: `http://localhost:<port>/health` (monitoring)

### 📊 **Rich Resources**
- Complete workspace overview with metadata and statistics
- Project structure and file organization
- Live workspace statistics and element information
- Configuration and build information

## Quick Start

### Prerequisites
- Java 25 (the bundled MCreator JDK is sufficient)
- MCreator 2026.x install (the validated development baseline is currently 2026.3.51715; use `scripts/install_latest_mcreator.sh` for controlled side-by-side installation)
- Git (for development)

### Installation

**From a release (recommended for users):** download `MCreatorMCP.zip` from the
[GitHub releases page](../../releases), remove any existing `MCreatorMCP*.zip` copies from
your MCreator plugins folder (`~/.mcreator/plugins/` on Linux/macOS), copy the new zip in,
then restart MCreator and enable Java plugins in preferences. The removal step matters:
MCreator's plugin loader keeps only the first copy of a plugin id it finds and silently
ignores duplicates, so a leftover older copy can shadow the update — the same applies to
copies inside the MCreator installation's own `plugins/` directory, which take precedence
over the user plugins folder. Release zips are built in CI
against the exact MCreator version named in the release notes; the plugin metadata pins
that supported version, so a zip built for one MCreator version will not load on another.

**From source (for development):**

1. **Install or select the validated MCreator baseline and build the plugin**:
   ```bash
   git clone <repository-url>
   cd MCreatorMCP1
   scripts/install_latest_mcreator.sh
   ./gradlew jar
   ```

   The build reads `lib/mcreator.jar` from `/home/ubuntu/repos/mcreator-current` and writes the matching MCreator major version into the packaged plugin metadata.

   The installer uses authenticated GitHub release metadata and never replaces the validated baseline by default. It installs new releases in version/build-specific side-by-side directories and leaves an existing `/home/ubuntu/repos/mcreator-current` baseline unchanged unless an explicit verified `--tag` is passed together with `--set-current` after migration verification; on a clean machine with no existing baseline it initializes that symlink. Do not treat mcreator.net/Cloudflare HTTP 403 responses as release evidence; the authenticated GitHub latest-release API is authoritative.

2. **Install Plugin**:
   - Copy `build/libs/MCreatorMCP.zip` to your MCreator plugins folder
   - Or use `./gradlew runMCreatorWithPlugin` for development

3. **Enable Java Plugins** in MCreator preferences

4. **Start MCreator** - the MCP server will start automatically

### Finding the right tool

Once connected, read `docs/QUICKSTART.md` — a task-oriented map of the 150+ tool surface
("I want to..." → exact tools → working example), including the verification-harness
requirements learned empirically across the showcase compositions.

### Connecting LLM Clients

The MCP server exposes endpoints at (default port 5175 unless dynamically selected):
- **HTTP**: `http://localhost:<port>/mcp` (standard MCP protocol)
- **SSE**: `http://localhost:<port>/mcp/sse` (legacy compatibility)
- **Stdio**: Connect directly via stdin/stdout for traditional MCP clients
- **Health Check**: `http://localhost:<port>/health`

Configure your MCP-compatible client to connect to one of these endpoints. The HTTP server is intended for local clients: it binds to loopback, does not use wildcard CORS, and rejects browser requests whose `Origin` is not localhost/loopback. Non-browser MCP clients that do not send an `Origin` header can still connect locally.

### Built-in MCreator MCP bridge

When MCreator's built-in MCP integration is enabled, the plugin also registers non-duplicate extension tools directly into MCreator's built-in server at `http://localhost:3025/mcp` (or the configured built-in MCP port). The current bridge includes health/metadata, workspace and single-element validation, headless code regeneration, diagnostics, typed element-folder organization, backup/history, localization, workspace settings/mod-API, variable/tag/creative-tab metadata, application metadata, generator/workspace lifecycle, workspace archive, canonical element lifecycle, batch element lifecycle/search-and-replace, HUD overlay creation, interactive GUI creation, canonical particle/sound asset helpers, atomic texture-set creation, canonical in-place texture processing/animation metadata, safe canonical texture/model/animation/sound-event deletion helpers, read-only canonical asset metadata/model validation helpers, canonical JSON custom-model creation, Blockbench cuboid-model conversion/import, Wavefront OBJ bounding-cuboid conversion/import, plus existing JSON/OBJ/Java model binding, canonical Java model-animation import/binding, canonical biome, worldgen structure, dimension creation, ore-feature worldgen generation, simple-block/block-column feature generation, and simple-tree/random-patch/geode/lake/delta/huge-fungus/spring/huge-mushroom/disk/replace-sphere/root-system/block-column/vegetation-patch/cherry-tree/mangrove-tree/spruce-tree/pine-tree/azalea-tree/bamboo/forest-rock/seagrass/underwater-magma/block-pile/waterlogged-vegetation-patch/no-op feature generation, canonical custom-fluid, basic-block, basic-item, basic-tool, item-extension, basic-plant, basic-advancement, basic-enchantment, basic-potion-effect, basic-potion, keybind, command, creative-tab, special-entity, music-disc, painting, banner-pattern, armor-trim, and damage-type generation, canonical game-rule and attribute generation, canonical basic-loot-table and villager-profession generation, canonical living-entity AI behavior and boss-combat attribute helpers, high-level boss-encounter, boss-arena, treasure-structure, projectile-ability wand, elemental-weapon, armor-set, armor-set-bonus, tool-set, animated-creature, villager-economy, ore-material, material-progression, and dimension-realm orchestration, canonical procedure/event/template helpers, project/runtime configuration tools, canonical Bedrock behavior JSON authoring, and export packaging helpers. Gradle dependency, access-transformer, server-properties, and Mixin-stub helpers are available as `mcpext_add_gradle_dependency`, `mcpext_edit_access_transformer`, `mcpext_edit_server_properties`, and `mcpext_add_mixin_stub`. Procedure helpers include `mcpext_get_event_procedures`, `mcpext_update_event_procedure`, `mcpext_create_procedure_and_attach`, `mcpext_list_procedure_templates`, and `mcpext_apply_procedure_template`; `mcpext_create_recipe_chain` creates generator-aware, strictly validated, atomically rolled-back linked recipe sequences, `mcpext_create_texture_set` creates validated/resized/animated flat-canonical texture batches atomically without overwriting existing outputs, `mcpext_process_texture` safely resizes/pads/recolors/rotates existing textures with prevalidated `.mcmeta` compatibility and byte-verified rollback, `mcpext_generate_mcmeta` creates or updates validated vanilla vertical-strip animation metadata with generator-aware Bedrock rejection and byte-verified rollback, `mcpext_create_json_model` creates validated custom cuboid JSON models and atomically binds them to block/item render definitions without overwriting existing outputs, `mcpext_convert_blockbench_model` converts validated native/exported Blockbench cuboid sources through the same canonical model pipeline with extension-based native/exported semantics, project-resolution UV scaling, single-axis rotation conversion, disabled-face handling, strict texture-id mapping, and rollback, `mcpext_convert_obj_model` converts validated Wavefront OBJ sources into simple bounding-cuboid canonical models with strict index/bounds/UV validation and rollback, and `mcpext_bind_custom_model` strictly validates and binds existing canonical JSON/OBJ/Java models through checkpointed element generation. `mcpext_import_animation` imports canonical Java model animations non-destructively, and `mcpext_bind_animation` binds validated animation subanimations to living entities, blocks, or items through checkpointed element generation, including validated logic-returning procedure conditions, LivingEntity boolean synced-data conditions, and explicit update-in-place migration for existing bindings. `mcpext_create_animated_creature` atomically orchestrates animation import or deterministic pulse/spin generation, canonical living-entity AI/boss creation, and animation binding with target-part validation and rollback. `mcpext_create_biome` creates validated canonical biome elements with concrete-block/color/climate/tree/feature/sound/particle/spawn validation, datapack spawn-flag and tree-decorator generator checks, generated-output collision protection, and atomic rollback. `mcpext_create_structure` creates validated canonical worldgen structure elements with optional structure-file import, biome/start-height/jigsaw-pool/fallback-pool validation, generated-output collision protection, and atomic rollback. `mcpext_create_dimension` creates validated canonical dimension elements with world-generation/biome/block/effect/behavior validation, optional Java-generator portal/igniter generation with complete output and texture validation, generated-output collision protection, data-driven or Java-registered custom-effect support checks, and atomic rollback. `mcpext_create_ore_feature` creates validated canonical ore feature elements with concrete-block/active-version vanilla-or-workspace replacement-tag/biome/generation-step validation, canonical ore and placement XML, biome-attachment output requirements, generated-output collision protection, cross-generator output checks, and atomic rollback. `mcpext_create_block_feature` creates validated canonical simple-block or block-column feature elements with concrete-block/biome/generation-step and feature-specific option validation, canonical feature and placement XML, biome-attachment output requirements, generated-output collision protection, cross-generator output checks, and atomic rollback. `mcpext_create_random_patch_feature` creates validated canonical random-patch features with concrete blocks, tries/spread/count controls, placement-condition/generation-step/biome validation, canonical simple-random-selector or legacy nested random-patch output verification, surface-heightmap placement, generated-output collision protection, and atomic rollback. `mcpext_create_geode_feature` creates validated canonical layered geode features with concrete shell/filling/crystal blocks including hollow air filling, scale/invalid-block/rarity/height validation, canonical modern or legacy geode output verification, biome attachment, generated-output collision protection, and atomic rollback. `mcpext_create_lake_feature` creates validated canonical lake features with lava/custom-fluid fills and solid non-fluid barrier blocks, rarity/generation-step/biome validation, vanilla-water/waterlogged/non-fluid fill and fluid-barrier rejection, canonical modern or legacy lake output verification, surface-heightmap placement, biome attachment, generated-output collision protection, and atomic rollback. `mcpext_create_delta_feature` creates validated canonical delta features with concrete contents/rim blocks, codec-capped size/rim-size/rarity/heightmap/generation-step/biome validation, canonical modern primitive-string or legacy object/wrapped delta output verification, surface-heightmap plus downward solid-scan placement, biome attachment, generated-output collision protection, and atomic rollback. `mcpext_create_dimension_realm` atomically composes a canonical custom biome, a biome-restricted visible simple-block/block-column feature, and a portal/igniter-enabled custom dimension through generated-JSON validation/generation, with Java-generator preflight, collision-free composed-name validation, portal-texture validation, feature/effect/fixed-time applicability checks, feature-range overlap with the selected world height, semantic dimension/biome wiring verification, datapack/Bedrock premutation rejection, and exact-element rollback. `mcpext_create_keybind` creates validated canonical key bindings with trigger/category/procedure validation, optional server-command press/release procedures, shared key-mapping/network/localization verification, cross-generator category handling, and atomic rollback. `mcpext_create_command` creates validated canonical basic commands with unique literals, type/permission controls, existing-procedure or generated execute-command behavior, dependency-aware semantic verification, generated-output collision protection, cross-generator rejection, and atomic rollback. `mcpext_create_special_entity` creates validated canonical boats, chest boats, rafts, and chest rafts with generated or existing correctly dimensioned textures, creative tabs/rarity/procedure hooks, collision-safe texture copies, modern custom-entity or legacy boat-type enum-extension verification, cross-generator rejection, and atomic rollback. `mcpext_create_painting` creates validated canonical paintings with generated deterministic or existing workspace textures, exact dimension/texture validation, atomic collision-safe texture writes, painting-variant/placeable-tag/localization verification, cross-generator rejection, and atomic rollback. `mcpext_create_mcfunction` creates validated canonical Function elements with safe resource-path/command validation, exact `.mcfunction` output verification across Java and Bedrock generators, generated-output collision protection, and atomic rollback. `mcpext_create_projectile` creates validated canonical projectile elements with concrete non-air item/block references, sound/model/procedure dependency validation, custom JAVA renderer animation-contract checks, generated-output collision protection and canonical-preview verification, entity registry/generated-registration-field collision protection, and atomic rollback. `mcpext_create_armor_set` creates validated canonical armor sets with selectable pieces, armor-maker texture generation with correct saturation/lightness locking, combat/repair/rarity/sound controls, optional shaped recipes, concrete-material plus grouped/tag and generator-matched vanilla-recipe-shadow validation, generated-output collision protection and canonical-preview verification, item-registry collision protection, and atomic rollback. `mcpext_create_armor_set_bonus` creates a canonical armor-tick procedure for an existing armor element that checks configurable required pieces, upgrades weaker matching potion effects, keeps continuous effects refreshed near expiry, lets countdown-driven effects reach natural expiry before reapplication, and/or emits server-visible particles while the set is worn, validates effect/particle references and occupied anchors before mutation, and refuses to overwrite existing armor tick procedures. `mcpext_create_tool` creates validated canonical basic swords, pickaxes, axes, shovels, hoes, and multitools with existing item textures, per-type combat/mining/durability/repair/crafting-remainder controls, concrete or explicit-tag repair validation with `TAG:mod:` namespace resolution and wheat crop-to-seed normalization, grouped vanilla-key plus file-only/raw-hash shared vanilla-tag protection, managed repair-tag and vanilla tool-tag verification, modern tag or legacy inline repair-ingredient output handling, generated-output collision protection, and atomic rollback. `mcpext_create_tool_set` creates validated canonical sword/pickaxe/axe/shovel/hoe sets with selectable tools, procedural distinct item icons, per-tool combat overrides, optional standard shaped recipes, concrete-material plus grouped/tag and generator-matched vanilla tool-recipe-shadow validation, preexisting workspace repair-tag namespace-alias protection, translation/mirror-aware shaped recipe-input validation with conservative tag overlap handling, exact single-item-array handling, and active flat/nested generated-JSON inspection for code-locked recipes, generated-output collision protection and canonical-preview verification, item-registry collision protection, material-name-compatible set bases, and atomic rollback. `mcpext_create_fluid` creates validated canonical WATER/LAVA-family custom fluids with optional animated procedural still/flowing and bucket textures, optional placeable bucket generation, physics/visual/fog/particle/sound/procedure controls, registry/texture/generated-output collision protection, canonical-preview verification, and atomic rollback. `mcpext_create_block` creates validated canonical ordinary blocks and common vanilla-shaped bases with face-specific textures, physical/visual/drop/redstone properties, canonical editor ranges, concrete generator-supported custom-drop validation, conditional item/drop/unbreakable consistency checks, shape-aware face-texture applicability checks, armor runtime-alias-aware registry collision protection, canonical-preview verification, and atomic rollback. `mcpext_create_item` creates validated canonical ordinary items with item/GUI textures, built-in Normal/Tool models, creative-tab/rarity/tooltip settings, stack/durability/melee/crafting behavior, concrete or tag repair inputs, and optional food behavior, plus conditional durability/crafting/food/melee/use-animation validation, armor/custom-Java-aware registry collision protection, generated-output/repair-tag collision protection that preserves configured tags, canonical-preview verification, and atomic rollback. `mcpext_create_item_extension` creates validated canonical fuel, composter, and dispenser-behavior extensions for concrete existing items or item-form blocks, with fixed/procedural burn-time controls, procedure return/dependency validation, runtime-identity same-item overlap protection, generated boat/raft dispenser overwrite rejection, shared registration/generated-output collision protection, modern provider or legacy data-map semantic verification, generated-output snapshots, and atomic rollback. `mcpext_create_plant` creates validated canonical normal, double, and growapable plants with cross/crop built-in models, tinting, suspicious-stew, physical/visual/item/drop/placement, and optional world-generation controls, plus conditional type/item/drop/world-generation validation, armor/custom-Java-aware registry collision protection, generated-output collision protection, canonical-preview verification, and atomic rollback. `mcpext_create_advancement` creates validated canonical basic advancements with display/icon/background/parent/frame controls, basic item/block/biome/dimension/recipe/tick/custom triggers, XP/function/loot-table/recipe rewards, generated data-output validation for referenced rewards and recipes, generated-output collision protection, canonical-preview verification, and atomic rollback. `mcpext_create_enchantment` creates validated canonical basic enchantments with generator-aware equipment slots, rarity/anvil/level/damage-protection controls, generator-supported concrete item or single-tag inputs, grouped-item rejection with runtime-ID concrete subtype resolution, mapped vanilla/custom incompatible enchantment references, managed tag/localization verification, generated-output collision protection, canonical-preview verification, and atomic rollback. `mcpext_create_potion_effect` creates validated canonical basic potion effects with existing/flexible effect-icon handling, color/category/render/honey controls, optional particle/sound references, per-level attribute modifiers, instant-effect applicability validation, generated-output/icon-copy collision protection, canonical-preview verification, multi-generator output-shape verification, and atomic rollback. `mcpext_create_loot_table` creates validated canonical basic loot tables with type-aware paths, bounded pools/rolls, concrete active-generator-mapped non-tag vanilla/custom entries, count/enchantment/fortune/silk-touch controls, optional NeoForge global-loot-modifier generation, Java/Bedrock output-shape verification, generated-output collision protection, and atomic rollback. `mcpext_create_villager_profession` creates validated canonical custom villager professions with workstation/POI uniqueness, action-sound, hat, generated or supplied 64x64 normal/zombified overlay textures, managed-tag/generated-output collision protection with exact byte-identical recreation reuse, modern trade-set or legacy registration verification, and atomic rollback that restores preexisting byte-identical final texture copies. `mcpext_create_villager_trade` creates validated canonical villager and wandering-trader trades with profession/custom-item validation, deterministic vanilla/custom profession resolution, level/category/count/XP/price controls, modern data-driven JSON/tag or legacy Java registration verification, generated-output and managed-tag collision protection, and atomic rollback. `mcpext_create_custom_fishing_mechanic` creates validated NeoForge 26.3 custom fishing rods/mechanics for lava, water, custom fluids, or fluid tags without manual Java, generating managed hook behavior, item registration/assets, optional catch loot, timing/reel/durability/enchantability/initial-enchantment/sound/particle configuration, collision protection, and atomic rollback. `mcpext_create_boss_encounter` atomically orchestrates canonical projectile, ranged boss entity, boss-bar/combat, and optional command-procedure generation with prevalidated references/ranges/generated-output collisions, rejection of non-targeting Bat AI bases, and ownership-aware localization-preserving rollback. `mcpext_create_boss_arena` atomically composes that boss encounter with canonical worldgen structure generation: it synthesizes a validated modern structure NBT arena, optionally embeds the boss at the arena center, validates concrete arena blocks/generation settings/collisions, and rolls back created elements on failure. `mcpext_create_treasure_structure` atomically composes canonical chest loot-table and worldgen structure generation: it synthesizes a full-volume modern structure NBT with explicit interior/doorway air, floor/wall/roof/light blocks, and one chest block entity referencing the created loot table, validates names/dimensions/blocks/facing/loot/generation settings/collisions, and rolls back created elements on failure. `mcpext_create_game_rule` creates validated canonical boolean/integer game rules with category/default/display/description controls, shared registration/localization verification, legacy-modern name-shape handling, vanilla legacy-name collision protection, rollback localization restoration, generated-output collision protection, and atomic rollback. `mcpext_create_projectile_wand` atomically composes a canonical projectile, a ranged wand item, and optional cast/impact/trail command procedures with texture/tab/rarity/durability/charge-mode validation, generated-output overwrite protection, semantic output verification, and rollback. `mcpext_delete_texture`, `mcpext_delete_model`, `mcpext_delete_animation`, and `mcpext_delete_sound_event` safely delete canonical workspace assets only after reference scanning, companion/generated-resource resolution, exact generated JSON/OBJ/Java/Bedrock copy validation, writability validation, shared sound-file preservation, and snapshot rollback preparation. `mcpext_get_asset_metadata` read-only inspects canonical textures/models including companion resources, armor pairs, dimensions, and texture mappings; `mcpext_validate_model` read-only validates JSON/OBJ model sources with inheritance-aware warnings and strict canonical Wavefront parsing; `mcpext_list_animations` strictly read-only inventories canonical Java animation resources with deterministic syntax-aware subanimation metadata, suppressing partially recovered parser output from selectable entries when Java syntax errors exist. Export packaging tools include `mcpext_export_resource_pack`, `mcpext_export_behavior_pack`, `mcpext_export_bedrock_addon`, and `mcpext_export_modrinth`; the Bedrock addon exporter validates canonical manifest/module/dependency structure and writes a nested-`.mcpack` `.mcaddon` atomically. Batch lifecycle tools include `mcpext_clone_elements`, `mcpext_rename_elements`, `mcpext_delete_elements`, and `mcpext_search_and_replace`. Extension tools use the `mcpext_` prefix so they cannot be confused with upstream MCreator tools or legacy MCreatorMCP duplicate tools. If built-in MCP is disabled, the legacy localhost plugin endpoint continues to run independently.

### Controlled MCreator migration workflow

Autonomous development stays on the pinned validated MCreator baseline while feature work is active. Latest-stable detection happens only at safe item boundaries through `gh api repos/MCreator/MCreator/releases/latest`; migration testing uses separate side-by-side installations and isolated workspaces. Baseline switching is autonomous only for low-risk stable patch/build updates after the full tiered plugin, MCP inventory, regression-matrix, canonical-output, audio-regression, and representative NVIDIA GPU verification pipeline passes with no unresolved upstream semantic changes. Major generator/format/tool-surface changes or ambiguous results require explicit approval. During migration checks, upstream built-in MCP tools are inventoried and compared against `docs/MCP_TOOL_DISPOSITION.md`; `mcpext_*` helpers are soft-deprecated only when a stable upstream typed replacement is objectively equivalent or superior, and hard removal requires a separate focused PR after a full migration cycle. Approval-required decisions use safe checkpoints, fresh current evidence, and explicit rollback plans; silence or elapsed time is never approval. The complete operational rules are in `.devin/skills/mcreator-mcp-development/SKILL.md`.

### Cold-Start MCreator from the IDE (optional)

Use the standalone MCP launcher when MCreator is not running yet:

```bash
python3 launcher/mcp_launcher.py
```

Default launcher endpoints:
- **HTTP**: `http://localhost:5176/mcp`
- **Health**: `http://localhost:5176/health`

The launcher exposes `launchMCreator`, `openMCreator`, `listMCreatorInstallations`, `getMCreatorStatus`, and `stopMCreator`. After `launchMCreator` starts MCreator and the plugin, all other tool and resource calls are transparently proxied to the plugin at `http://localhost:5175/mcp`.

## Visual Verification and GPU Display

Client-facing verification (`verifyInWorld` with client evidence and `verifyClientInGame`) is designed for a real Xorg display backed by the NVIDIA GPU. Set `MCP_DISPLAY` (normally `:0`) when the default `DISPLAY` is not correct. Do not use Xvfb, llvmpipe, or Wayland for final visual proof: black, frozen, or wrong-content video is a failure, not a pass. Realtime recording starts after client join/load when possible. On NVIDIA Xorg displays the preferred path is a dedicated NvFBC pipeline: a tiny standalone helper JVM with realtime scheduling grabs NV12 frames at a fixed cadence outside the IDE process (so IDE GC pauses cannot stall capture) and pipes them directly into ffmpeg, with honest constant-frame-rate output timestamps backed by fail-closed pump statistics that count driver-level missed display frames. The fallback is x11grab passthrough timestamps. Both paths use bounded input queues, hardware H.264/NVENC when a real probe succeeds, deterministic zero-latency libx264 fallback, and best-effort capture-process priority. The first 30 seconds are intentional startup/chunk-upload warmup and are excluded before proof timing; `captureSeconds` is the post-warmup proof duration, and recorded `verifyInWorld` post-join commands run just after that warmup boundary so their effects are part of the deliverable proof. `verifyInWorld` and `verifyClientInGame` fail closed when final ffmpeg queue/drop/duplicate statistics, NvFBC pump statistics (missed display frames) when that path is active, 1920x1080/60 media shape, encoded-frame counts, packet timestamps, long gaps, concentrated timing irregularities, or every-frame central-crop visual-motion checks show material capture loss or a frozen capture. Motion validation decodes with explicit passthrough timing so ffmpeg cannot synthesize frames that are absent from the saved proof. Long review evidence should use `captureSeconds` of at least 300 so the resulting 1920x1080/60 fps MP4 is at least five minutes long. Sound-producing scene proofs and capture-stress-style proofs must additionally pass `recordAudio=true`: the recorder then captures a synchronized stereo PulseAudio monitor track in the same ffmpeg process on both the NvFBC and x11grab paths (large dedicated realtime audio input queue, small fragments, AAC), refuses to start when no monitor source exists, and validation requires a stereo stream whose duration matches the video within one second, whose start offset aligns with the video, and whose full-track volume scan is non-silent — failing closed whenever any audio metric is unavailable. On VMs where the inherited `XDG_RUNTIME_DIR` has an empty `pulse/` directory, capture child processes receive an explicit `PULSE_SERVER` resolved from libpulse's per-user runtime symlink so game audio and capture reach the same server.

For sound-producing extension features, `scripts/audio_regression.py` is the reusable audio regression harness. It inventories every `mcpext_*` tool, statically checks sound assets/manifests/registry/localization wiring, captures synchronized 1920x1080/60 Xorg video plus PulseAudio monitor audio, and writes a machine-readable matrix beneath `~/devin-evidence/audio-regression/`. Dynamic proofs use a deterministic lit high-platform scene; the harness waits for precapture desktop pixels to prove that scene is visible before recording, then validates central gameplay frames across the full capture for brightness, contrast, color/sky and controlled-platform content, edge detail, and temporal motion so mostly black, in-terrain, underwater, obscured, or frozen proofs fail even when audio passes. The synchronized capture uses the same passthrough/NVENC-or-zero-latency-fallback realtime pipeline, enlarged audio input queue, small PulseAudio fragments, and 10-second trimmed warmup; full-video smoothness validation checks exact ffmpeg queue/drop/duplicate statistics, every packet timestamp, frame count, timing gaps/bursts, and every consecutive-frame visual diff in the post-warmup proof, failing closed when metrics are unavailable. Run it with `python3 scripts/audio_regression.py --dynamic --duration 315` after starting MCreator with the plugin loaded. It requires `ffmpeg`/`ffprobe`, PulseAudio monitor access, Python NumPy/Pillow, `wmctrl` for client-window activation, and `xdotool` for client input. OpenAL/SoundSystem device failures are not exempt when sound is the behavior under test. New or changed sound-producing extension features must extend this harness and pass it as part of their normal merge verification; new non-audio-bearing tools must instead be inventoried with exact not-audio-bearing reasons. When only non-audio inventory coverage changed, `--skip-static --reuse-dynamic-report` may refresh the machine-readable matrix from the existing passing static/dynamic evidence instead of recording an unnecessary long capture; reuse is accepted only when the dynamic report carries the current strict visible-scene/smoothness report schema and validation keys, so stale pre-upgrade proofs fail closed and require recapture. Workspace validation resolves `CUSTOM:<sound>` references against workspace sound events rather than mod elements, so valid custom sounds pass while missing sounds remain invalid. Dynamic captures reset only harness-marked dedicated disposable fixture workspace worlds; any other pre-existing workspace requires the explicit `--allow-world-reset` opt-in. Repeat runs first delete same-suffix fixture sound events through `mcpext_delete_sound_event`, then recreate exact fixture names without suffix accumulation; deletion failures are fail-closed and shared `.ogg` files are preserved. The harness refuses to delete or replace a fixture-named `.ogg` referenced by another sound event and fails closed if ownership metadata cannot be inspected.

The legacy endpoint regression harness is `scripts/mcp_test.py`. Its `matrix` mode seeds deterministic positive-path fixtures into an isolated probe workspace (created per run, original workspace restored afterward) and sweeps all 184 legacy tools, comparing per-tool statuses exactly against the canonical baseline at `~/devin-evidence/audio-regression/legacy-matrix-baseline.json` — any status difference is a regression. Fixture-dependent tools are routed to positive-path arguments through per-tool overrides, server/client-dependent probes use fast deterministic negative overrides so no status depends on boot timing, the `buildWorkspace` probe fails closed when the built jar is missing seeded fixture content, and incomplete fixture seeding hard-fails the sweep rather than running degraded. Its `matrix-deep` mode verifies the seven server/client-dependent tools positively in one serial pass — workspace build, `verifyInWorld` server-only RCON round-trips, `runTestScenario`, a `runServer`/`executeServerCommand` bracket, `runCIBuild`, and `verifyClientInGame` with its real client-boot video oracle — validating response content rather than mere error absence. The `verifyInWorld` phase additionally asserts in-world fixture behavior through non-vacuous `execute if` RCON probes — the fixture block places and is detectable, the fixture entity summons and is detectable, the fixture mcfunction resolves — run as post-join commands with a player online, because entity data only loads in entity-ticking chunks and positional commands need forceloaded chunks without players. Never run matrix modes concurrently with each other or with in-world captures: they boot game servers on shared default ports. The `mcpext_*` extension surface has its own parallel regression harness, `scripts/mcpext_matrix.py` (`run` then `compare`), which sweeps every extension tool in an isolated probe workspace and compares per-tool statuses exactly against the repo-resident baseline at `scripts/mcpext-matrix-baseline.json`. The sweep creates positive-path fixtures (typed texture batch, wav/ogg audio, dedicated point-of-interest blocks), exercises all composition, worldgen, mutation, export, and workflow tools, upgrades environment-determined outcomes to strict negative assertions (bedrock tools must reject on a NeoForge generator, missing-fixture validations must fail), builds the entire generated workspace with gradle as a compile check over ~120 elements, and skips only the four tools that irreversibly replace the probe workspace itself (`switch_generator`, `restore_backup`, `import_workspace`, `create_workspace`). Determinism is verified as zero per-tool status diffs across consecutive runs. Because an open IDE window repopulates a deleted workspace from memory, MCreator must be restarted fresh (no workspace windows open) before each run; the harness hard-stops if probe workspace creation fails or the probe workspace is not the MCP-selected workspace.

The Bedrock addon surface has a dedicated end-to-end harness, `scripts/bedrock_e2e_verify.py`, because archive inspection alone cannot catch Bedrock schema drift: it builds entity/item/block behavior content through `mcpext_create_bedrock_behavior_json` in a disposable unique-modid addon workspace (hermetic across repeated runs even with stale IDE windows open), exports through `mcpext_export_bedrock_addon`, installs both packs into a fresh Bedrock Dedicated Server world, and boots the real server. Verification asserts the pack enters the world pack stack with zero content errors naming the addon — the strict BDS schema validator, not the harness, is the oracle — then proves in-world behavior through server-console commands: a ticking area, `summon` of the custom entity, `setblock` of the custom block, and `testfor` entity persistence, each paired with non-vacuous negative controls (bogus identifiers must produce syntax errors, proving the engine genuinely resolves the custom ones). Console I/O writes commands straight into the server process stdin pipe, and probe windows are generous because fresh-world chunk generation starves command processing for tens of seconds. Run it with `python3 scripts/bedrock_e2e_verify.py --bds-dir <extracted bedrock-server dir>` after starting MCreator fresh with the plugin loaded; the harness mutates the BDS directory's `server.properties` and world contents, so point it at a disposable copy. The Bedrock server download (minecraft.net) filters curl's default user agent — use a browser UA string. Repeat runs on the same BDS copy are hermetic except for the accumulated world; delete the world folder for a fully clean rerun.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for a beginner-oriented map of the plugin, central request flows, and MCreator-specific terminology. The built-in-MCP extension migration baseline is tracked in [docs/MCP_TOOL_DISPOSITION.md](docs/MCP_TOOL_DISPOSITION.md).

## Architecture

### Simplified Direct Integration
```
┌─────────────────┐     Direct      ┌─────────────────┐
│   MCreator      │◄───────────────►│   LLM Client    │
│   + MCP Plugin  │    MCP Protocol │   (Editor/Agent)│
└─────────────────┘                 └─────────────────┘

Optional cold-start path:
┌─────────────────┐     MCP         ┌─────────────────┐     MCP         ┌─────────────────┐
│   MCP Launcher  │────────────────►│   MCreator      │──────────────►│   LLM Client    │
│   (launcher/)   │                 │   + MCP Plugin  │   proxy       │   (Editor/Agent)│
└─────────────────┘                 └─────────────────┘               └─────────────────┘
```

- **MCreator Plugin**: Contains integrated MCP server with direct API access
- **Standalone Launcher**: Optional Python process that can start MCreator and proxy to the plugin
- **Direct Integration**: No IPC overhead, immediate MCreator API access
- **Clean Architecture**: Lightweight, fast, and maintainable

Note: Ports are dynamically selected to avoid conflicts. Check the plugin status dialog or logs for the actual port.

### Project Structure
```
MCreatorMCP/
├── launcher/
│   └── mcp_launcher.py              # Standalone MCP launcher / cold-start proxy
├── src/main/java/net/mcreator/MCreatorMCP/
│   ├── MCreatorMCP.java              # Main plugin entry point and lifecycle owner
│   ├── MCPToolsService.java          # Workspace/element/build/asset tools
│   ├── McpAdvancedToolsService.java  # Compound workflows, procedures, AI, templates
│   ├── McpLifecycleToolsService.java # Lifecycle, RCON, CI, in-world verification
│   ├── McpPublishingAndVerificationService.java # Logs, diagnostics, publishing, client checks
│   ├── McpExtraToolsService.java     # Tags, backups, generators, model conversion
│   ├── McpDisplayHelper.java         # GPU display and video evidence helper
│   └── mcp/                          # MCP protocol implementation
│       ├── McpServer.java            # Core MCP server
│       ├── JsonRpcMessage.java       # JSON-RPC message handling
│       ├── McpTypes.java             # MCP protocol data types
│       ├── McpHttpTransport.java     # HTTP/SSE transport
│       └── McpStdioTransport.java    # Stdio transport
├── build.gradle                     # Plugin build configuration
└── settings.gradle                  # Project setup
```

## Available Tools

The legacy plugin endpoint currently exposes **184 tools** across workspace, element, asset, build, localization, validation, tags, creative tabs, backups, generators, procedures, procedure templates, lifecycle, folders, fine-grained editing, texture/model processing, prompt-driven texture generation, in-game verification, publishing, datapack/Bedrock helpers, log streaming, CI automation, workspace import/export, addon/plugin integration, custom model binding, build-error diagnostics, element JSON export/import, bulk element operations, advanced mob AI, full Code element editing, build-system hooks, and workspace opening. Call the `tools/list` endpoint to receive the full live list with JSON input schemas. The standalone launcher adds `launchMCreator`, `openMCreator`, `listMCreatorInstallations`, `getMCreatorStatus`, and `stopMCreator` for cold-starting MCreator.

### Workspace Management
- `buildWorkspace()` - Build the current workspace
- `getWorkspaceInfo()` - Get detailed workspace information
- `getWorkspaceSettings()` - Get all workspace settings
- `updateWorkspaceSettings(settings)` - Update workspace settings
- `regenerateCode()` - Regenerate code without building
- `exportWorkspace(outputPath, includeRunDir?)` - Export the current workspace to a shareable `.zip`
- `importWorkspace(zipPath, targetFolder?)` - Import a workspace `.zip` (extract only; open with `openWorkspace` or restart MCreator)
- `listRecentWorkspaces()` - List recently opened MCreator workspaces
- `openWorkspace(workspacePath)` - Open an MCreator workspace from a cold start or from an already loaded workspace

### Element Discovery & Search
- `listModElements(elementType?)` - List mod elements with optional filtering
- `listModElementTypes()` - List all available element types
- `getElementProperties(elementName)` - Get all properties of a mod element as JSON
- `searchElements(query)` - Search mod elements by name or type
- `deleteElement(elementName)` - Delete mod element
- `validateElement(elementName)` - Validate a mod element
- `validateWorkspace()` - Validate the entire workspace

### Generic & Typed Element Creation
- `createElement(elementType, elementName, properties?)` - Create any mod element with a rich JSON property object
- `createHudOverlay(elementName, text?, labels?, images?, ...)` - Create a visible in-game HUD overlay using beginner-friendly labels/images in MCreator's 427x240 design grid
- `createItem`, `createBlock`, `createTool`, `createArmor`, `createEnchantment`, `createPotion`, `createLivingentity`, `createRecipe`, `createParticle`, `createFluid`, `createBiome`, `createDimension`, `createAchievement`, `createLoottable`, `createFunction`, `createCommand`, `createFeature`, `createStructure`, `createPlant`, `createProjectile`, `createVillagerprofession`, `createVillagertrade`, `createPotioneffect`, `createAttribute`, `createKeybind`, `createDamagetype`, `createPainting`, `createBannerpattern`, `createGui`, `createOverlay`, `createGamerule`, `createItemextension`, `createArmortrim`, `createCode`, ... — one shortcut per registered `ModElementType`
- `createBedrockItem`, `createBedrockBlock`, `createBedrockEntity` — Bedrock Edition aliases (where the generator supports them)
- `registerLootTable`, `registerAdvancement`, `registerFunction` — data-pack style helpers

### Texture & Asset Management
- `listTexturesByType(type?)` - List textures, optionally filtered by type
- `importTexture(textureName, sourcePath, textureType)` - Import a PNG texture
- `deleteTexture(textureName, textureType)` - Delete a texture
- `listModels()` - List custom models
- `importModel(modelName, sourcePath)` - Import a model file; Java entity models are stored under the active generator's Java-model key
- `bindCustomModel(elementName, modelName, modelType, sourcePath?, modelDefinition?, texture?)` - Bind an imported/generated JSON/OBJ/Java model to a block or item (writes the companion `.json.textures` mapping for JSON models)
- `deleteModel(modelName)` - Delete a model
- `getAssetMetadata(assetName, assetType)` - Get asset metadata

### Installed Plugins & Mod APIs
- `listInstalledPlugins()` - List all installed MCreator plugins and generators
- `listModAPIs()` - List API plugins/addons available for the current generator
- `enableModAPI(apiId)` / `disableModAPI(apiId)` - Enable or disable an API dependency (e.g. `mcreator_link`)

### Workspace Variables & Localization
- `listWorkspaceVariables()` - List all workspace variables
- `createVariable(variableName, variableType, scope, defaultValue?)` - Create a variable
- `updateVariable(variableName, variableType?, scope?, defaultValue?)` - Update a variable
- `deleteVariable(variableName)` - Delete a variable
- `getLocalizations(language?)` - Get localization strings
- `setLocalization(key, language, value)` - Set a localization string
- `addLanguage(languageCode)` - Add a new language

### Build, Export, Deploy & Testing
- `buildForJavaEdition(includeClient?, includeServer?)` - Build Java Edition mod and return JAR path
- `exportResourcePack(outputPath)` - Copy built resources to a folder
- `exportBehaviorPack(outputPath)` - Copy built data resources to a folder
- `deployToGameFolder(editionType, gameFolderPath)` - Copy the built JAR to a `mods` folder
- `runClient()` - Start the Minecraft client
- `runServer()` - Start the Minecraft server

### Log Streaming, Build Progress & Diagnostics
- `getLatestLog(lines?, logName?)` - Tail `run/logs/latest.log` or `debug.log`
- `getGradleLog(lines?)` - Tail the Gradle runserver/build log
- `getBuildProgress(maxChars?)` - Return the current Gradle console status (`READY`/`RUNNING`/`ERROR`) and the tail of its output
- `diagnoseBuildErrors(logName?, lines?)` - Parse a build/server log and return categorized errors with per-line suggested fixes

### Procedures, Events & Workflows
- `createProcedure(elementName, xml?)` - Create a reusable Blockly procedure
- `createProcedureAndAttach(procedureName, elementName, eventType, xml?)` - Create a procedure and immediately attach it to an element event in one call
- `listProcedureTemplates()` - List available procedure templates (`empty`, `give_item`, `send_message`, `execute_command`, `set_block`, `spawn_entity`, `apply_potion`, `if_then`, `if_else`, `repeat`, `set_variable`, `math_operation`, `message`, `kill_entity`, `explode`, `play_sound`)
- `applyProcedureTemplate(templateName, elementName, eventType, procedureName?, values?)` - Create a procedure from a named template and attach it to an element event
- `getEventProcedures(elementName)` - List all event/procedure hooks on a mod element
- `updateEventProcedure(elementName, eventType, procedureName?, xml?)` - Attach or update an event procedure
- `registerEventListener(elementName, eventType, actionDefinition)` - Alias for `updateEventProcedure` using an action definition object
- `createModWithTemplate(templateName, modName, modId, author?, version?, properties?)` - Create a complete mod from a template (`basic_item`, `ore_set`, `techmod_base`, `armor_set`, `full_biome`, `dimension_mod`)
- `createTextureSet(setName, textureDefinitions, outputFormat?)` - Create multiple textures at once, optionally with `.mcmeta` animation files
- `createRecipeChain(recipeName, recipes, outputFormat?)` - Create multiple linked recipes
- `createModelFromDefinition(modelName, modelType, modelDefinition)` - Generate a JSON block/item model
- `createSoundEvent(soundName, audioFile, category, subtitleKey?)` - Register a new sound event
- `createParticleEffect(particleName, texture?, animationDef?, physics?)` - Create a particle effect
- `updateElementProperties(elementName, properties)` - Update properties of an existing mod element

### Bedrock Edition Support
- `createBedrockTexturePack(packName, version, description)` - Create a Bedrock texture pack folder with `manifest.json`
- `createBedrockResourcePack(packName, version, description, properties?)` - Create a Bedrock resource pack folder
- `createBedrockBehaviorPack(packName, version, description, properties?)` - Create a Bedrock behavior pack folder
- `createBedrockBehaviorJson(packName, elementType, elementName, properties?)` - Write a Bedrock behavior pack JSON definition for an item/block/entity
- `createBedrockItem`, `createBedrockBlock`, `createBedrockEntity` - Bedrock element aliases (where supported by the generator)
- `buildBedrockProject(packName?)` - Package resource and behavior packs into `.mcpack` files
- `exportBedrockAddon(packName?, outputPath?)` - Package Bedrock resource and behavior pack folders into a combined `.mcaddon` file

### Datapack-Only Worldgen
- `createDatapackFeature(featureName, featureType?, target?, state?, count?)` - Write a vanilla datapack `configured_feature` + `placed_feature` JSON pair directly into the workspace data folder
- `createDatapackStructure(structureName, nbtName?, biomeTag?, spacing?, separation?, salt?)` - Write a vanilla datapack `structure` + `template_pool` + `structure_set` JSON set directly into the workspace data folder
- `createDatapackOre(oreName, blockState?, replaceableTag?, veinSize?, count?, heightRange?, discardChance?)` - Write a vanilla datapack `configured_feature` + `placed_feature` ore pair directly into the workspace data folder
- `createDatapackBiome(biomeName, hasPrecipitation?, temperature?, downfall?, skyColor?, fogColor?, waterColor?, waterFogColor?, carvers?, features?, spawners?)` - Write a vanilla datapack `biome` JSON directly into the workspace data folder
- `createDatapackDimension(dimensionName, dimensionType?, generatorType?, noiseSettings?, biomeSource?, flatLayers?)` - Write a vanilla datapack `dimension` JSON directly into the workspace data folder
- `createDatapackDimensionType(dimensionTypeName, ambientLight?, bedWorks?, coordinateScale?, effects?, hasCeiling?, hasRaids?, hasSkylight?, height?, logicalHeight?, minY?, ultrawarm?, natural?, piglinSafe?, respawnAnchorWorks?, infiniburn?, monsterSpawnLightLevel?)` - Write a vanilla datapack `dimension_type` JSON directly into the workspace data folder
- `createDatapackCarver(carverName, carverType?, replaceableTag?, probability?, yMin?, yMax?, lavaLevel?)` - Write a vanilla datapack `configured_carver` JSON directly into the workspace data folder
- `createMcfunction(functionName, commands)` - Write a datapack `.mcfunction` file directly into the workspace data folder

### Publishing
- `publishToModrinth(apiToken, projectId, versionNumber, changelog?, loaders?, gameVersions?, releaseType?, filePath?)` - Publish the built JAR to Modrinth
- `publishToCurseForge(apiToken, projectId, displayName, changelog?, releaseType?, gameVersionIds?, filePath?)` - Publish the built JAR to CurseForge

### Versioning & Test Reports
- `compareElementVersions(elementName, version1?, version2?)` - Compare an element between workspace backups (`current`, `latest`, or backup name)
- `generateTestReport(logPath?)` - Parse the latest client/server log and produce a summary of errors, warnings, missing textures, and recipe errors

### Tags, Creative Tabs, Backups & Generators
- `createTag(tagType, tagName, entries)` / `updateTag(tagType, tagName, entries)` / `deleteTag(tagType, tagName)` / `listTags(tagType?)` - Manage data tags (items, blocks, entities, functions, biomes, etc.)
- `createCreativeTab(tabName, displayName, icon, showSearch?)` / `updateCreativeTabs(tabName, elementNames)` / `listCreativeTabs()` - Manage custom creative inventory tabs
- `createBackup(backupName?)` / `listBackups()` / `restoreBackup(backupName)` - Workspace local-history checkpoints
- `listGenerators()` / `switchGenerator(generatorName)` - Switch the active generator plugin (e.g. `neoforge-1.21.1`, `datapack-1.21.1`, `addon-26.1x`)

### Element Lifecycle & Fine-Grained Editing
- `cloneElement(sourceElementName, newElementName, properties?)` - Duplicate an existing element with optional overrides
- `renameElement(elementName, newName)` - Rename an element in the workspace
- `moveElement(elementName, folderPath)` - Move an element to a workspace folder
- `listElementFolders()` - List the workspace folder tree
- `createElementFolder(folderName, parentPath?)` - Create a folder for organizing elements
- `moveElementsToFolder(elementNames, folderPath?)` - Move multiple elements to a folder in one call
- `editRecipe(elementName, properties)` - Modify an existing recipe's type, inputs, and output
- `editAdvancement(elementName, properties)` - Modify an existing advancement's display, criteria, and rewards
- `editLootTable(elementName, properties)` - Modify an existing loot table's type and pools/entries

### Texture/Model Pipeline & In-Game Verification
- `processTexture(textureName, textureType, operations)` - Resize, pad, and recolor workspace textures
- `generateMcmeta(textureName, textureType, frameTime?, interpolate?, frames?)` - Create `.mcmeta` animation metadata
- `generateTextureFromPrompt(prompt, textureName, textureType, width?, height?, imageUrl?, apiProvider?, apiKey?, uvTemplatePath?, seed?)` - Generate textures from a direct `imageUrl`, Pollinations, HuggingFace, or a fallback placeholder
- `convertBlockbenchModel(sourcePath, modelName)` - Convert a Blockbench JSON model into a workspace model
- `executeServerCommand(command, rconHost?, rconPort?, rconPassword?)` - Send an RCON command to a running server
- `runTestScenario(scenarioName, commands, rconPassword?, rconPort?, timeoutSeconds?)` - Start a server, run commands, and return a log summary
- `verifyClientInGame(timeoutSeconds?, outputPath?, commands?, recordVideo?, videoPath?)` - Launch the Minecraft client on the configured display and capture screenshot/video evidence
- `verifyInWorld(commands, postJoinCommands?, includeClientScreenshot?, joinServer?, recordVideo?, recordAudio?, captureSeconds?, videoPath?, scenarioName?, timeoutSeconds?, rconPassword?, serverPort?, outputPath?)` - Start a server, execute commands via RCON, optionally QuickPlay-join a client, and capture in-world screenshot/video evidence
- `generateTestReport(logPath?)` - Parse a client/server log and return errors/warnings

### CI / Automation
- `runCIBuild(timeoutSeconds?)` - Regenerate code, build the JAR, start the server, and run a smoke-test command
- `exportModrinth(outputPath, summary?)` - Package the built JAR into a Modrinth `.mrpack`

### Element Export/Import, Bulk Operations & Build Hooks
- `exportElement(elementName, outputPath?)` - Export a mod element's JSON to a file
- `importElement(inputPath, newName?, properties?)` - Import a mod element from a JSON file (uses `_type`/`type`/`properties.type` and workspace `fromJSONtoGeneratableElementOrNull`)
- `cloneElements(mappings, properties?)` - Clone multiple elements in one call
- `renameElements(mappings)` - Rename multiple elements in one call
- `deleteElements(elementNames)` - Delete multiple elements in one call
- `searchAndReplace(search, replace, elementNames?, useRegex?, localizations?)` - Search/replace across element JSON and optionally localization entries
- `addGradleDependency(configuration, dependency, mcreatorDependency?)` - Add a Gradle dependency to `build.gradle`
- `editAccessTransformer(entries, replace?)` - Manage `META-INF/accesstransformer.cfg`
- `editServerProperties(properties, replace?)` - Read or write `run/server.properties`

### Advanced Mob AI, Code Elements & Real Asset Generation
- `createAIBehavior(...)` - Create a `LivingEntity` with AI base, behavior/creature type, combat stats, and ranged settings
- `addAIGoal(elementName, ...)` - Update an existing mob's AI base, attack, and ranged settings
- `createCustomJava(className, code?, packageSubPath?)` - Create a `CustomElement`/Java class in the mod package
- `editCustomJava(className, code)` - Overwrite an existing custom Java source file
- `addMixinStub(className, targetClass, code?)` - Write a Mixin stub under the `mixin` subpackage
- `generateTextureFromPrompt(prompt, textureName, textureType, width?, height?, imageUrl?, apiProvider?, apiKey?, uvTemplatePath?, seed?)` - Generate textures from an `imageUrl`, Pollinations, HuggingFace, or a fallback placeholder

### Expanded Procedure Template Library
- `listProcedureTemplates()` - List templates
- `applyProcedureTemplate(templateName, elementName, eventType, procedureName?, values?)` - Create and attach a procedure from templates including `empty`, `give_item`, `send_message`, `execute_command`, `set_block`, `spawn_entity`, `apply_potion`, `if_then`, `if_else`, `repeat`, `set_variable`, `math_operation`, `message`, `kill_entity`, `explode`, `play_sound`

### Model Validation & Conversion
- `validateModel(sourcePath)` - Validate a `.json` or `.obj` model file
- `convertModel(sourcePath, modelName, modelType, texture?)` - Convert an OBJ model into a Minecraft JSON model or copy an existing JSON model into the workspace

## Resources

### Available Resources
- `workspace://overview` - Complete workspace overview with metadata
- `workspace://elements` - All mod elements with properties and details
- `workspace://structure` - Project directory structure and organization

## Element Property Reference

`createElement` and the typed `create*` shortcuts accept an optional `properties` object. Property keys are matched to `GeneratableElement` fields (with aliases for common names). The following are commonly used keys for major Java Edition element types.

### Common properties
| Key | Type | Description |
|-----|------|-------------|
| `name` | string | Display/localized name |
| `texture` | string / object | Main texture name or `{all: "name", top: "...", side: "...", item: "..."}` |
| `creativeTabs` | array of strings | Creative tab entries |
| `rarity` | string | `COMMON`, `UNCOMMON`, `RARE`, `EPIC` |

### Item properties
| Key | Type | Description |
|-----|------|-------------|
| `stackSize` | int | Max stack size (1-64) |
| `isFood` | bool | Is edible |
| `nutritionalValue` / `foodHealAmount` | int | Food hunger restored |
| `saturation` / `foodSaturation` | float | Food saturation |
| `enchantability` | int | Enchantability |
| `immuneToFire` / `fireResistant` | bool | Is fireproof |
| `isBurnable` | bool | Burns in furnace |
| `creativeTabs` | array | Creative tab names |

### Block properties
| Key | Type | Description |
|-----|------|-------------|
| `hardness` | float | Mining hardness (-1 for unbreakable) |
| `resistance` | float | Blast resistance |
| `luminance` | int | Light level 0-15 |
| `slipperiness` | float | Friction (0.6 default, 0.98 for ice) |
| `soundOnStep` / `soundType` | string | `STONE`, `WOOD`, `METAL`, `GRAVEL`, etc. |
| `toolForHarvest` / `toolClass` | string | `Pickaxe`, `Axe`, `Shovel`, `Hoe` |
| `harvestLevel` / `toolLevel` | int | 0=hand, 1=wood, 2=stone, 3=iron, 4=diamond |
| `isFlammable` | bool | Can catch fire |
| `flammability` | int | Burn chance |
| `fireSpreadSpeed` | int | Fire spread speed |
| `drops` | string / object | `{item: "minecraft:diamond", count: 1}` |
| `hasTransparency` | bool | Whether the block is translucent |
| `transparencyType` | string | `SOLID`, `CUTOUT`, `CUTOUT_MIPPED`, `TRANSLUCENT` |
| `renderType` / `render` | int/string | `10`/`solid`, `12`/`cutout`, `cutout_mipped`, `translucent`, `json`, `obj`, `java` |
| `rotationMode` / `rotation` | string | `none`, `y_axis`, `all_axis`, `block_y_axis`, `block_all_axis`, `log` |
| `tintType` / `tint` | string | `No tint`, `Grass`, `Foliage`, `Water`, `Default foliage` |
| `texture` / `textures` | string/object | Single texture name, or `{top, bottom, side, front, back, left, right, all}` |
| `customModelName` / `model` | string | Custom model name for `json`/`obj`/`java` render types |
| `particleTexture` / `particle` | string | Particle texture name |
| `itemTexture` / `item` | string | Item/inventory texture name (defaults to block texture if omitted) |

### Tool / Armor / Food
| Key | Type | Description |
|-----|------|-------------|
| `material` / `armorMaterial` | string | `WOOD`, `STONE`, `IRON`, `DIAMOND`, `GOLD`, `NETHERITE` |
| `attackDamage` / `damageModifier` | float | Attack damage |
| `attackSpeed` | float | Attack speed |
| `efficiency` | float | Mining speed |
| `repairItems` | array of strings | Items that repair the tool/armor |
| `armorValues` | int[4] | Helmet, body, leggings, boots protection values |
| `armorDurability` / `maxDamage` | int/array | Durability per piece |
| `knockbackResistance` | float | Knockback resistance |

### Recipe properties
| Key | Type | Description |
|-----|------|-------------|
| `recipeType` | string | `Crafting`, `Smelting`, `Blasting`, `Smoking`, `Campfire cooking`, `Stone cutting`, `Smithing`, `Brewing` |
| `inputs` | array | Ingredients (item names, tags, or maps) |
| `output` | string/map | Result item or `{item: "...", count: N}` |
| `experience` | float | XP for smelting recipes |
| `cookingTime` / `cookTime` | int | Ticks to cook |

### Fluid, Biome, Dimension, Mob, etc.
The property applier maps JSON keys to every `GeneratableElement` field by reflection, so you can pass any documented MCreator field name. Use `getElementProperties(elementName)` to inspect the exact JSON structure of an existing element.

## Game-rule and HUD-overlay depth example

`examples/rules-overlay-depth/` is the verification-depth reference for the two remaining element types: `mcpext_create_game_rule` and `mcpext_create_hud_overlay`. The custom boolean rule is proven behaviorally in-world — `/gamerule rulesoverlay:probe_banner_rule` resolves and reads back the default `true` (the command errors for unregistered rules, so resolution is non-vacuous), a bogus rule name is rejected with a syntax error as negative control, and both toggle directions persist across read-backs — while the distinctive top-center "PROBE BANNER ACTIVE" overlay renders throughout the strict 1080p60 synchronized-audio capture.

## Abyssfall capstone boss-battle example

`examples/abyssfall-showcase/` is the integration capstone: a single mod exercising the high-level orchestration primitives together rather than in isolation — `mcpext_create_boss_arena` (naturally generating obsidian arena structure with an embedded ranged boss, purple boss bar, custom-particle aura and arrival burst), `mcpext_create_raid_invasion` (four escalating waves cycling custom cultists and husks), `mcpext_create_natural_spawn` (the same cultist spawning naturally across the overworld), `mcpext_create_projectile_wand` (the player's epic counter-weapon), and `mcpext_create_particle_effect` (the ambient abyssal mote woven through everything). In-world verification is non-vacuous end to end: the arena is located through `/locate structure` 430 blocks from spawn (natural worldgen — nothing is placed by hand), the embedded boss is present at full health, four naturally spawned cultists are proven before the raid trigger (raid mobs are all tagged, so untagged cultists can only be natural spawns), the invasion escalates 1/2/3/4 through culled wave clears to victory, the wand visibly drains the boss bar, and the strict 305-second 1080p60 synchronized-audio capture passes with zero low-motion windows while showing the draining purple boss bar, wave announcements, particle rain, and projectile exchanges.

## Particle and projectile depth example

`examples/fx-depth/` extends interaction-proof coverage to custom particle effects and projectiles in flight: a vivid emissive particle spawned continuously through the vanilla `/particle` command (server-accepted and visibly rendering in the strict capture), plus a projectile wand whose bolt's impact is verified server-side through the wand `impactCommand` placing a gold block nothing else in the scene can produce — a non-vacuous impact oracle — inside the same strict 1080p60 synchronized-audio capture pattern as the GUI/fluid example.

## Interactive GUI and fluid depth example

`examples/gui-fluid-depth/` is a verification-depth reference for the two element types whose behavior is inherently interactive rather than observable: `mcpext_create_interactive_gui` and `mcpext_create_fluid`. It composes a right-clickable block that opens an interactive GUI whose button runs a server-side procedure, plus a custom fogged fluid, then proves both in-world inside a strict 1080p60 synchronized-audio capture: xdotool right-clicks the block (GUI visibly opens), clicks the button at deterministic guiScale-2 pixel coordinates (RCON verifies exactly 3 diamonds appear in an initially empty inventory), and submerges the player in the fluid (anchored-eyes `execute if block` probes return `Test passed` with the green fog visible in the capture). The script encodes two non-obvious semantics verified against generated code: GUI component x/y are MCreator WYSIWYG-canvas coordinates (427x240 with the panel centered, so a 176x90 panel starts at canvas (126,75)), not panel-relative; and interaction timing must be gated on the capture actually recording, since verifyInWorld begins recording several seconds after the player joins.

## Visible-mod showcase example

`examples/clockwork-showcase/` is the fifth reference composition, emphasizing the workspace management/utility tools in scripted workflows on top of a brass/steampunk material progression: element folders, move-to-folder, clone/rename workflows, creative tab ordering, localizations, game rules, keybinds, commands, mcfunctions, gear items, chained recipe chains, workspace backup/validation, and modrinth `.mrpack` export, alongside the boss-encounter/villager-economy pipeline, verified by the same strict 1080p60 synchronized-audio in-world proof.

`examples/verdant-showcase/` is the fourth reference composition, covering the player-experience slice of the orchestration surface in a fresh workspace: `mcpext_create_plant` (worldgen Verdantbloom flowers), `mcpext_create_potion_effect` + `mcpext_create_potion` (Verdantgrace effect and brew), `mcpext_create_enchantment` (Photosynthesis treasure enchantment), `mcpext_create_music_disc` (custom music disc), and `mcpext_create_hud_overlay` (in-game banner text verified rendering in the capture) alongside the shared material-progression/villager-economy pipeline, verified by the same strict 1080p60 synchronized-audio in-world proof.

`examples/frostreach-showcase/` is the third reference composition, covering another distinct slice of the orchestration surface in a fresh workspace: `mcpext_create_projectile_wand` (Frostbolt Wand), `mcpext_create_animated_creature` (pulse-animated Frostbiter creature), and `mcpext_create_treasure_structure` (biome-restricted FrostShrine ice structure with weighted chest loot) alongside the shared material-progression/dimension-realm/villager-economy pipeline, verified by the same strict 1080p60 synchronized-audio in-world proof.

`examples/emberlands-showcase/` is the second reference composition, deliberately exercising a different slice of the orchestration surface in a fresh workspace: canonical worldgen features (`mcpext_create_ore_feature` Cinderite veins and `mcpext_create_spring_feature` lava springs restricted to the custom dimension biome), `mcpext_create_armor_set_bonus` (full-set fire resistance), and `mcpext_create_elemental_weapon` (fire-aspect Firebrand sword) alongside the shared material-progression/dimension-realm/boss-encounter/villager-economy pipeline, verified by the same strict 1080p60 synchronized-audio in-world proof.

`examples/visible-mod-showcase/` is a repeatable end-to-end pipeline that composes a coherent visible mod in a fresh empty workspace purely through the canonical `mcpext_*` orchestration surface: procedural texture generation, atomic texture-set creation, a full ore material progression, a custom dimension with a lit portal, a boss encounter, a lava-fishing mechanic, and a villager economy, followed by RCON-driven in-world verification and a strict 1080p60 synchronized-audio video proof. It is the reference for how the orchestration tools chain together (`CUSTOM:` cross-references, currency aliases, structured trades) and encodes the workspace-selection preflight (`workspaceSelectedForMcp`) required before any scripted composition writes.

## Example JSON Payloads

### Create a customized item
```json
{
  "name": "createItem",
  "arguments": {
    "elementName": "Ruby",
    "properties": {
      "name": "Ruby",
      "stackSize": 64,
      "rarity": "RARE",
      "creativeTabs": ["MATERIALS"],
      "isFood": false
    }
  }
}
```

### Create a block with drops
```json
{
  "name": "createBlock",
  "arguments": {
    "elementName": "SapphireOre",
    "properties": {
      "name": "Sapphire Ore",
      "texture": "sapphire",
      "hardness": 3,
      "resistance": 3,
      "toolForHarvest": "Pickaxe",
      "harvestLevel": 2,
      "drops": { "item": "minecraft:diamond", "count": 1 },
      "creativeTabs": ["BUILDING_BLOCKS"]
    }
  }
}
```

### Create a crafting recipe
```json
{
  "name": "createRecipe",
  "arguments": {
    "elementName": "RubyFromCoal",
    "properties": {
      "recipeType": "Crafting",
      "inputs": ["minecraft:coal", "minecraft:coal", "minecraft:coal", "minecraft:coal"],
      "output": { "item": "Ruby", "count": 1 }
    }
  }
}
```

### Create a tool
```json
{
  "name": "createTool",
  "arguments": {
    "elementName": "SapphirePickaxe",
    "properties": {
      "name": "Sapphire Pickaxe",
      "texture": "iron_tool",
      "toolType": "Pickaxe",
      "material": "DIAMOND",
      "efficiency": 8,
      "attackDamage": 5,
      "enchantability": 15,
      "repairItems": ["minecraft:iron_ingot"]
    }
  }
}
```

### Update workspace settings
```json
{
  "name": "updateWorkspaceSettings",
  "arguments": {
    "settings": {
      "modName": "My MCP Mod",
      "version": "1.0.0",
      "author": "AI Agent"
    }
  }
}
```

### Build and deploy
```json
{
  "name": "buildForJavaEdition",
  "arguments": { "includeClient": true, "includeServer": true }
}
```

## Configuration

The MCP server is automatically configured by the plugin with sensible defaults:

- **HTTP Port**: Auto-selected starting from 5175
- **Transport Methods**: HTTP, SSE, and Stdio enabled by default
- **Workspace Integration**: Automatic detection when MCreator workspace loads
- **Tool Registration**: All MCreator tools automatically registered

No additional configuration needed - just install and run!

## Development

### Building
```bash
# Build the plugin
./gradlew jar

# Run MCreator with plugin
./gradlew runMCreatorWithPlugin

# Clean build
./gradlew clean build
```

### Debugging
- Plugin logs: MCreator console output
- MCP Protocol: Enable DEBUG logging in MCreator console
- Network traffic: Monitor HTTP endpoints with browser dev tools

### Testing Tools
```bash
# Test MCP endpoints
curl http://localhost:<port>/health
curl -X POST http://localhost:<port>/mcp \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test-client","version":"1.0"}}}'
```

## Troubleshooting

### Common Issues

**MCP Server won't start**:
- Check Java 25 is available (or use the JDK bundled with MCreator)
- Verify the HTTP port is free (default 5175). The plugin will auto-select a free port.
- Check MCreator console for errors

**Tools not working**:
- Ensure MCreator workspace is loaded
- Check plugin status via "MCP Server Status" menu
- Restart MCP server if needed

**Client connection issues**:
- Try different transport methods (HTTP vs SSE vs Stdio)
- Browser clients must use a localhost/loopback `Origin`; non-local browser origins are intentionally rejected for DNS-rebinding protection
- Verify MCP client protocol version compatibility

### Monitoring
- Health checks: `http://localhost:<port>/health`
- Plugin status: "MCP Server Status" menu in MCreator
- Console logs: Enable DEBUG logging in MCreator

## Contributing

1. Fork the repository
2. Create a feature branch
3. Implement changes with tests
4. Update documentation
5. Submit a pull request

## License

This repository is licensed under the **GNU General Public License v3.0 or
later (GPL-3.0-or-later)** - see the [LICENSE](LICENSE) file for details.

MCreatorMCP began as a fork of the upstream
[`modpotato/MCreatorMCP`](https://github.com/modpotato/MCreatorMCP/) project.
The upstream plugin metadata identifies `modpotato` as the author; the upstream
repository was distributed with an MIT license file naming Pylo. That MIT
copyright and permission notice is preserved in [LICENSE](LICENSE). This
repository does not independently claim that Pylo authored the upstream plugin.

MCreatorMCP is an independent, unofficial integration for MCreator. It is not
affiliated with, endorsed by, or sponsored by Pylo. "MCreator" is a trademark
of Pylo; references in this repository are nominative references to the
separate MCreator application. No MCreator logo or official branding is used.

Third-party license texts and notices are in [licenses/](licenses/) and
[NOTICE](NOTICE).

## Links

- [MCreator](https://mcreator.net/) - Minecraft mod creation platform
- [Model Context Protocol](https://modelcontextprotocol.io/) - Protocol specification
- [MCreator Plugin Development](https://mcreator.net/wiki/developing-mcreator-plugins) - Plugin development guide