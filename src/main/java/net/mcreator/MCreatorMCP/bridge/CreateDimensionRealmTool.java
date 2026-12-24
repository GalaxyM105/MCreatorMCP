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

public class CreateDimensionRealmTool extends MCreatorMcpTool<CreateDimensionRealmTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base name for the dimension realm. Defaults derive the dimension, biome, and feature names from this value")
        public String realmName;
        @SchemaDescription("Existing workspace block texture name for the portal block, without .png")
        public String portalTexture;
        @SchemaDescription("Existing workspace item texture name for the portal igniter, without .png")
        public String igniterTexture;

        @SchemaDescription("Optional custom dimension element name. Defaults to realmName")
        @Nullable public String dimensionName;
        @SchemaDescription("Optional custom biome element name. Defaults to <realmName>Biome")
        @Nullable public String biomeName;
        @SchemaDescription("Optional decorative feature element name. Defaults to <realmName>Feature")
        @Nullable public String featureName;

        @SchemaDescription("Optional human-readable biome name")
        @Nullable public String biomeDisplayName;
        @SchemaDescription("Biome surface ground block. Defaults to grass")
        @Nullable public String groundBlock;
        @SchemaDescription("Biome underground block. Defaults to dirt")
        @Nullable public String undergroundBlock;
        @SchemaDescription("Optional biome underwater block")
        @Nullable public String underwaterBlock;
        @SchemaDescription("Optional biome sky color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String skyColor;
        @SchemaDescription("Optional biome fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String fogColor;
        @SchemaDescription("Optional biome grass color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String grassColor;
        @SchemaDescription("Optional biome foliage color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String foliageColor;
        @SchemaDescription("Optional biome water color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String waterColor;
        @SchemaDescription("Optional biome water fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String waterFogColor;
        @SchemaDescription("Biome rain/downfall probability from 0 to 1. Defaults to 0.5")
        @Nullable public Double rainingPossibility;
        @SchemaDescription("Biome temperature from -1 to 2. Defaults to 0.5")
        @Nullable public Double temperature;
        @SchemaDescription("Also add the biome to normal overworld surface generation. Defaults to false so realm biomes stay dimension-local")
        @Nullable public Boolean spawnBiomeInOverworld;
        @SchemaDescription("Also add the biome to overworld cave generation. Defaults to false")
        @Nullable public Boolean spawnBiomeInCaves;
        @SchemaDescription("Also add the biome to Nether generation. Defaults to false")
        @Nullable public Boolean spawnBiomeInNether;
        @SchemaDescription("Biome trees per chunk from 0 to 64. Defaults to 0 for a clearly custom realm landscape")
        @Nullable public Integer treesPerChunk;
        @SchemaDescription("Optional vanilla default feature names such as Caves, Ores, and FrozenTopLayer. Omit for canonical defaults; pass an empty list for none")
        @Nullable public List<String> defaultFeatures;
        @SchemaDescription("Enable ambient biome particles. Defaults to true when particle is supplied, otherwise false")
        @Nullable public Boolean spawnParticles;
        @SchemaDescription("Ambient biome particle reference. Requires or infers spawnParticles=true")
        @Nullable public String particle;
        @SchemaDescription("Ambient biome particle probability from 0 to 100. Defaults to 0.5")
        @Nullable public Double particlesProbability;

        @SchemaDescription("Dimension world generation type: normal, nether, end, or void. Defaults to normal")
        @Nullable public String worldGenType;
        @SchemaDescription("Dimension main terrain filler block. Defaults to end stone")
        @Nullable public String mainFillerBlock;
        @SchemaDescription("Dimension default fluid block. Defaults to water")
        @Nullable public String fluidBlock;
        @SchemaDescription("Dimension sea level from -1024 to 1024. Defaults to -1024 for void realms so they stay empty, otherwise 63")
        @Nullable public Integer seaLevel;
        @SchemaDescription("Use custom dimension visual effects. Defaults to true")
        @Nullable public Boolean useCustomEffects;
        @SchemaDescription("Built-in effects when useCustomEffects is false: overworld, the_nether, or the_end")
        @Nullable public String defaultEffects;
        @SchemaDescription("Enable clouds in custom dimension effects. Defaults to false")
        @Nullable public Boolean hasClouds;
        @SchemaDescription("Cloud height from -2032 to 2031. Defaults to 192")
        @Nullable public Integer cloudHeight;
        @SchemaDescription("Custom effect sky type: NORMAL, NONE, or END. Defaults to NORMAL")
        @Nullable public String skyType;
        @SchemaDescription("Custom effect air/fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB. Defaults to a dark realm purple")
        @Nullable public String airColor;
        @SchemaDescription("Whether sun height affects fog color. Defaults to true")
        @Nullable public Boolean sunHeightAffectsFog;
        @SchemaDescription("Whether custom dimension effects are foggy. Defaults to false")
        @Nullable public Boolean hasFog;
        @SchemaDescription("Respawn anchors work in this dimension. Defaults to false")
        @Nullable public Boolean canRespawnHere;
        @SchemaDescription("Dimension ambient light from 0 to 1. Defaults to 0")
        @Nullable public Double ambientLight;
        @SchemaDescription("Water vaporizes/ultrawarm dimension behavior. Defaults to false")
        @Nullable public Boolean doesWaterVaporize;
        @SchemaDescription("Use a fixed time-of-day. Defaults to false")
        @Nullable public Boolean hasFixedTime;
        @SchemaDescription("Fixed time value from 0 to 24000. Requires hasFixedTime=true. On Minecraft 26.3+ generators fixed time is compatible only with NORMAL custom skies or built-in overworld effects")
        @Nullable public Integer fixedTimeValue;
        @SchemaDescription("Dimension coordinate scale from 0.01 to 1000. Defaults to 1")
        @Nullable public Double coordinateScale;
        @SchemaDescription("Beds work in this dimension. Defaults to false")
        @Nullable public Boolean bedWorks;
        @SchemaDescription("Dimension has skylight. Defaults to true for a visible custom realm")
        @Nullable public Boolean hasSkyLight;

        @SchemaDescription("Portal frame block. Defaults to obsidian")
        @Nullable public String portalFrame;
        @SchemaDescription("Portal igniter display name. Defaults to the dimension element name")
        @Nullable public String igniterName;
        @SchemaDescription("Portal igniter rarity: COMMON, UNCOMMON, RARE, or EPIC. Defaults to RARE")
        @Nullable public String igniterRarity;
        @SchemaDescription("Portal light emission from 0 to 15. Defaults to 11")
        @Nullable public Integer portalLuminance;
        @SchemaDescription("Portal ambient particle. Defaults to portal")
        @Nullable public String portalParticle;
        @SchemaDescription("Portal ambient sound. Defaults to block.portal.ambient")
        @Nullable public String portalSound;

        @SchemaDescription("Create a biome-restricted decorative block feature in the realm. Defaults to true")
        @Nullable public Boolean includeFeature;
        @SchemaDescription("Decorative feature type: simple_block or block_column. Defaults to block_column")
        @Nullable public String featureType;
        @SchemaDescription("Decorative feature block. Defaults to minecraft:glowstone")
        @Nullable public String featureBlock;
        @SchemaDescription("Feature placement attempts per chunk from 1 to 64. Defaults to 16")
        @Nullable public Integer featureCountPerChunk;
        @SchemaDescription("Feature minimum absolute Y level from -2032 to 2031. Defaults to 64; the final range must overlap the selected world type build height")
        @Nullable public Integer featureMinY;
        @SchemaDescription("Feature maximum absolute Y level from -2032 to 2031. Defaults to 96; the final range must overlap the selected world type build height")
        @Nullable public Integer featureMaxY;
        @SchemaDescription("Feature height distribution: uniform or triangular. Defaults to uniform")
        @Nullable public String featureHeightDistribution;
        @SchemaDescription("Feature generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String featureGenerationStep;
        @SchemaDescription("For simple_block only: whether the placed block schedules a block tick. Defaults to false")
        @Nullable public Boolean featureScheduleTick;
        @SchemaDescription("For block_column only: column height from 1 to 64. Defaults to 5")
        @Nullable public Integer featureColumnHeight;
        @SchemaDescription("For block_column only: column direction DOWN, UP, NORTH, SOUTH, WEST, or EAST. Defaults to UP")
        @Nullable public String featureDirection;
        @SchemaDescription("For block_column only: whether layer height priority is applied at the column tip. Defaults to false")
        @Nullable public Boolean featurePrioritizeTip;
    }

    public CreateDimensionRealmTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_dimension_realm";
    }

    @Override public String getDescription() {
        return "Creates an atomic custom dimension realm by composing the canonical biome, dimension/portal, and biome-restricted decorative-feature pipelines. It validates collision-free names, required portal textures, generator support, disabled-input consistency, and feature/effect applicability before mutation; creates the biome, decorative feature, and portal-enabled dimension in dependency order; semantically verifies that the dimension uses the biome and the feature is restricted to it; and rolls back exact created elements atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDimensionRealm.createDimensionRealm(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create dimension realm: " + e.getMessage());
        }
    }
}
