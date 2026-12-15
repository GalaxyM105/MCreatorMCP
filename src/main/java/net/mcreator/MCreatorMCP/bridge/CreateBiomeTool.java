package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateBiomeTool extends MCreatorMcpTool<CreateBiomeTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new biome element")
        public String elementName;
        @SchemaDescription("Optional human-readable biome name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Surface ground block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to grass")
        @Nullable public String groundBlock;
        @SchemaDescription("Underground block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String undergroundBlock;
        @SchemaDescription("Optional underwater block; defaults to undergroundBlock when omitted")
        @Nullable public String underwaterBlock;

        @SchemaDescription("Optional sky color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String skyColor;
        @SchemaDescription("Optional fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String fogColor;
        @SchemaDescription("Optional grass color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String grassColor;
        @SchemaDescription("Optional foliage color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String foliageColor;
        @SchemaDescription("Optional dry foliage color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String dryFoliageColor;
        @SchemaDescription("Optional water color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String waterColor;
        @SchemaDescription("Optional water fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String waterFogColor;

        @SchemaDescription("Rain/downfall probability from 0 to 1. Defaults to 0.5")
        @Nullable public Double rainingPossibility;
        @SchemaDescription("Biome temperature from -1 to 2. Defaults to 0.5")
        @Nullable public Double temperature;
        @SchemaDescription("Add this biome to normal overworld surface generation. Defaults to true on modded generators; forced false on standalone datapack generators, where true spawn flags are rejected")
        @Nullable public Boolean spawnBiome;
        @SchemaDescription("Add this biome to cave generation. Defaults to false; true is rejected on standalone datapack generators")
        @Nullable public Boolean spawnInCaves;
        @SchemaDescription("Add this biome to Nether generation. Defaults to false; true is rejected on standalone datapack generators")
        @Nullable public Boolean spawnBiomeNether;
        @SchemaDescription("Optional overworld temperature climate range, min/max from -2 to 2")
        @Nullable public ClimatePointSpec genTemperature;
        @SchemaDescription("Optional overworld humidity climate range, min/max from -2 to 2")
        @Nullable public ClimatePointSpec genHumidity;
        @SchemaDescription("Optional overworld continentalness climate range, min/max from -2 to 2")
        @Nullable public ClimatePointSpec genContinentalness;
        @SchemaDescription("Optional overworld erosion climate range, min/max from -2 to 2")
        @Nullable public ClimatePointSpec genErosion;
        @SchemaDescription("Optional overworld weirdness climate range, min/max from -2 to 2")
        @Nullable public ClimatePointSpec genWeirdness;
        @SchemaDescription("Optional depth climate range, min/max from 0 to 1.5")
        @Nullable public ClimatePointSpec genDepth;

        @SchemaDescription("Trees per chunk from 0 to 64. Defaults to 1; use 0 for no biome tree feature")
        @Nullable public Integer treesPerChunk;
        @SchemaDescription("Tree type: vanilla or custom. Defaults to vanilla")
        @Nullable public String treeType;
        @SchemaDescription("Vanilla tree type when treeType is vanilla: Default, Big trees, Birch trees, Savanna trees, Mega pine trees, or Mega spruce trees")
        @Nullable public String vanillaTreeType;
        @SchemaDescription("Custom tree minimum height from 0 to 32. Defaults to 7")
        @Nullable public Integer minHeight;
        @SchemaDescription("Custom tree stem block; required when treeType is custom and treesPerChunk is positive")
        @Nullable public String treeStem;
        @SchemaDescription("Custom tree branch/leaf block; required when treeType is custom and treesPerChunk is positive")
        @Nullable public String treeBranch;
        @SchemaDescription("Optional custom tree vine block; requires a generator that emits and registers custom tree decorator types")
        @Nullable public String treeVines;
        @SchemaDescription("Optional custom tree fruit block; requires a generator that emits and registers custom tree decorator types")
        @Nullable public String treeFruits;
        @SchemaDescription("Optional vanilla default feature names such as Caves, Ores, and FrozenTopLayer. Omit for the canonical defaults; pass an empty list for none")
        @Nullable public List<String> defaultFeatures;

        @SchemaDescription("Optional ambient loop sound, using a vanilla sound ID/key or CUSTOM:<soundEvent>")
        @Nullable public String ambientSound;
        @SchemaDescription("Optional mood sound, using a vanilla sound ID/key or CUSTOM:<soundEvent>")
        @Nullable public String moodSound;
        @SchemaDescription("Mood sound delay from 1 to 30000 ticks. Defaults to 6000")
        @Nullable public Integer moodSoundDelay;
        @SchemaDescription("Optional additions sound, using a vanilla sound ID/key or CUSTOM:<soundEvent>")
        @Nullable public String additionsSound;
        @SchemaDescription("Optional background music sound, using a vanilla sound ID/key or CUSTOM:<soundEvent>")
        @Nullable public String music;
        @SchemaDescription("Spawn ambient particles in this biome")
        @Nullable public Boolean spawnParticles;
        @SchemaDescription("Particle reference when spawnParticles is true, using a datalist key, vanilla minecraft: ID, or CUSTOM:<particle>")
        @Nullable public String particle;
        @SchemaDescription("Ambient particle probability from 0 to 100. Defaults to 0.5")
        @Nullable public Double particlesProbability;

        @SchemaDescription("Optional structure spawning overrides. Omitted values keep MCreator's canonical UI defaults")
        @Nullable public StructureSpawnsSpec structures;
        @SchemaDescription("Optional natural mob spawn entries")
        @Nullable public List<SpawnEntrySpec> spawnEntries;
    }

    public static class ClimatePointSpec {
        @SchemaDescription("Minimum climate value")
        public Double min;
        @SchemaDescription("Maximum climate value; must be greater than or equal to min")
        public Double max;
    }

    public static class StructureSpawnsSpec {
        @Nullable public Boolean spawnStronghold;
        @Nullable public Boolean spawnMineshaft;
        @Nullable public Boolean spawnMineshaftMesa;
        @Nullable public Boolean spawnPillagerOutpost;
        @SchemaDescription("Village type: none, desert, plains, savanna, snowy, or taiga")
        @Nullable public String villageType;
        @Nullable public Boolean spawnWoodlandMansion;
        @Nullable public Boolean spawnJungleTemple;
        @Nullable public Boolean spawnDesertPyramid;
        @Nullable public Boolean spawnSwampHut;
        @Nullable public Boolean spawnIgloo;
        @Nullable public Boolean spawnOceanMonument;
        @Nullable public Boolean spawnShipwreck;
        @Nullable public Boolean spawnShipwreckBeached;
        @Nullable public Boolean spawnBuriedTreasure;
        @SchemaDescription("Ocean ruin type: NONE, COLD, or WARM")
        @Nullable public String oceanRuinType;
        @Nullable public Boolean spawnNetherBridge;
        @Nullable public Boolean spawnNetherFossil;
        @Nullable public Boolean spawnBastionRemnant;
        @Nullable public Boolean spawnEndCity;
        @SchemaDescription("Ruined portal type: NONE, STANDARD, DESERT, JUNGLE, SWAMP, MOUNTAIN, OCEAN, or NETHER")
        @Nullable public String spawnRuinedPortal;
    }

    public static class SpawnEntrySpec {
        @SchemaDescription("Spawnable entity reference using a datalist key such as EntityCow, vanilla minecraft: ID, or custom entity element")
        public String entity;
        @SchemaDescription("Spawn category: monster, creature, ambient, axolotls, undergroundWaterCreature, waterCreature, waterAmbient, or misc")
        public String spawnType;
        @SchemaDescription("Spawn weight from 1 to 1000. Defaults to 20")
        @Nullable public Integer weight;
        @SchemaDescription("Minimum group size from 1 to 128. Defaults to 4")
        @Nullable public Integer minGroup;
        @SchemaDescription("Maximum group size from 1 to 128. Defaults to 4")
        @Nullable public Integer maxGroup;
    }

    public CreateBiomeTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_biome";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical biome element through MCreator's schema-driven validation and generation pipeline. It validates generator support, blocks, colors, sounds, particles, entities, tree settings, climate/numeric ranges, structure enums, default features, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBiome.createBiome(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create biome: " + e.getMessage());
        }
    }
}
