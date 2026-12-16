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

public class CreateDimensionTool extends MCreatorMcpTool<CreateDimensionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new dimension element")
        public String elementName;
        @SchemaDescription("World generation type: normal, nether, end, or void. Defaults to normal")
        @Nullable public String worldGenType;
        @SchemaDescription("Main terrain filler block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to stone")
        @Nullable public String mainFillerBlock;
        @SchemaDescription("Default fluid block. Use a Blocks.* datalist key, vanilla minecraft: block/fluid ID, or custom block/fluid element. Defaults to water")
        @Nullable public String fluidBlock;
        @SchemaDescription("Surface biome references. Use vanilla minecraft: biome IDs, generator biome keys, or custom biome element names; at least one is required")
        public List<String> biomes;
        @SchemaDescription("Optional cave biome references using the same forms as biomes")
        @Nullable public List<String> caveBiomes;

        @SchemaDescription("Sea level from -1024 to 1024. Defaults to 63")
        @Nullable public Integer seaLevel;
        @SchemaDescription("Generate ore veins. Defaults to true")
        @Nullable public Boolean generateOreVeins;
        @SchemaDescription("Generate aquifers where the active generator supports them. Defaults to true; disabling is rejected on legacy generators whose templates always enable aquifers")
        @Nullable public Boolean generateAquifers;
        @SchemaDescription("Horizontal noise size: 1, 2, or 4. Defaults to 1")
        @Nullable public Integer horizontalNoiseSize;
        @SchemaDescription("Vertical noise size: 1, 2, or 4. Defaults to 2")
        @Nullable public Integer verticalNoiseSize;

        @SchemaDescription("Use custom dimension effects. Modern data-driven generators support this directly; legacy formats that reference custom effect Java output require a generator that emits and registers it")
        @Nullable public Boolean useCustomEffects;
        @SchemaDescription("Built-in effects when useCustomEffects is false: overworld, the_nether, or the_end. Defaults to overworld")
        @Nullable public String defaultEffects;
        @SchemaDescription("Enable clouds in custom dimension effects. Defaults to false")
        @Nullable public Boolean hasClouds;
        @SchemaDescription("Cloud height from -2032 to 2031. Defaults to 192")
        @Nullable public Integer cloudHeight;
        @SchemaDescription("Custom effect sky type: NORMAL, NONE, or END. Defaults to NORMAL")
        @Nullable public String skyType;
        @SchemaDescription("Optional custom effect air/fog color as #RRGGBB, #AARRGGBB with ignored alpha, 0xRRGGBB, or integer RGB")
        @Nullable public String airColor;
        @SchemaDescription("Whether sun height affects fog color. Defaults to true")
        @Nullable public Boolean sunHeightAffectsFog;
        @SchemaDescription("Whether custom dimension effects are foggy. Defaults to false")
        @Nullable public Boolean hasFog;

        @SchemaDescription("Respawn anchors work in this dimension. Defaults to false")
        @Nullable public Boolean canRespawnHere;
        @SchemaDescription("Ambient light from 0 to 1. Defaults to 0")
        @Nullable public Double ambientLight;
        @SchemaDescription("Water vaporizes/ultrawarm dimension behavior. Defaults to false")
        @Nullable public Boolean doesWaterVaporize;
        @SchemaDescription("Use a fixed time-of-day. Defaults to false")
        @Nullable public Boolean hasFixedTime;
        @SchemaDescription("Fixed time value from 0 to 24000. Defaults to 0")
        @Nullable public Integer fixedTimeValue;
        @SchemaDescription("Coordinate scale from 0.01 to 1000. Defaults to 1")
        @Nullable public Double coordinateScale;
        @SchemaDescription("Infiniburn tag without '#', such as minecraft:infiniburn_overworld or infiniburn_overworld. Defaults to minecraft:infiniburn_overworld")
        @Nullable public String infiniburnTag;

        @SchemaDescription("Beds work in this dimension. Defaults to false")
        @Nullable public Boolean bedWorks;
        @SchemaDescription("Dimension has skylight. Defaults to false")
        @Nullable public Boolean hasSkyLight;
        @SchemaDescription("Dimension behaves naturally like the overworld. Defaults to false")
        @Nullable public Boolean imitateOverworldBehaviour;
        @SchemaDescription("Piglins are safe in this dimension. Defaults to false")
        @Nullable public Boolean piglinSafe;
        @SchemaDescription("Raids can occur in this dimension. Defaults to false")
        @Nullable public Boolean hasRaids;
        @SchemaDescription("Minimum monster spawn light level from 0 to 15. Defaults to 0")
        @Nullable public Integer minMonsterSpawnLightLimit;
        @SchemaDescription("Maximum monster spawn light level from 0 to 15. Defaults to 7")
        @Nullable public Integer maxMonsterSpawnLightLimit;
        @SchemaDescription("Monster spawn block-light limit from 0 to 15. Defaults to 0")
        @Nullable public Integer monsterSpawnBlockLightLimit;

        @SchemaDescription("Enable a Java-generator portal block and teleporter for this dimension. Defaults to false to preserve the original datapack-oriented helper behavior")
        @Nullable public Boolean enablePortal;
        @SchemaDescription("Generate the portal igniter item when enablePortal is true. Defaults to true when portal generation is enabled")
        @Nullable public Boolean enableIgniter;
        @SchemaDescription("Portal frame block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to obsidian when portal generation is enabled")
        @Nullable public String portalFrame;
        @SchemaDescription("Portal igniter display name. Defaults to the dimension element name when the igniter is generated")
        @Nullable public String igniterName;
        @SchemaDescription("Portal igniter rarity: COMMON, UNCOMMON, RARE, or EPIC. Defaults to COMMON")
        @Nullable public String igniterRarity;
        @SchemaDescription("Portal light emission from 0 to 15. Defaults to 11")
        @Nullable public Integer portalLuminance;
        @SchemaDescription("Portal ambient particle. Use a generator particle key or vanilla minecraft: particle ID. Defaults to portal")
        @Nullable public String portalParticle;
        @SchemaDescription("Optional portal ambient sound. Use a generator sound key or vanilla minecraft: sound ID. Defaults to block.portal.ambient")
        @Nullable public String portalSound;
        @SchemaDescription("Existing workspace block texture name for the portal block. Required when enablePortal is true; do not include .png")
        @Nullable public String portalTexture;
        @SchemaDescription("Existing workspace item texture name for the igniter item. Required when the igniter is generated; do not include .png")
        @Nullable public String igniterTexture;
    }

    public CreateDimensionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_dimension";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical dimension element through MCreator's schema-driven validation and generation pipeline. It validates generator support, biome/block references, world generation type, dimension-effect requirements, colors, numeric ranges, spawn-light consistency, and generated-output collisions before mutation; failed creation rolls back generated element state. Optional portal generation is validated for complete Java-generator portal block, teleporter, igniter, model, texture, particle, sound, and collision behavior before mutation; generators without complete portal output are rejected.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDimension.createDimension(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create dimension: " + e.getMessage());
        }
    }
}
