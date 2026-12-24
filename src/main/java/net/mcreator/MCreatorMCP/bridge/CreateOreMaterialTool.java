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

public class CreateOreMaterialTool extends MCreatorMcpTool<CreateOreMaterialTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base material name used for optional display text and derived element names")
        public String materialName;
        @SchemaDescription("Existing workspace block texture used for the ore, without .png")
        public String oreTexture;
        @SchemaDescription("Existing workspace item texture used for the raw material item, without .png")
        public String rawItemTexture;
        @SchemaDescription("Existing workspace item texture used for the processed material item, without .png")
        public String processedItemTexture;

        @SchemaDescription("Ore block element name. Defaults to <materialName>Ore")
        @Nullable public String oreElementName;
        @SchemaDescription("Raw material item element name. Defaults to Raw<materialName>")
        @Nullable public String rawItemElementName;
        @SchemaDescription("Processed material item element name. Defaults to <materialName>Ingot")
        @Nullable public String processedItemElementName;
        @SchemaDescription("Loot-table element name. Defaults to <materialName>OreLoot; its resource path remains blocks/<ore registry name>")
        @Nullable public String lootTableElementName;
        @SchemaDescription("Ore feature element name. Defaults to <materialName>OreFeature")
        @Nullable public String featureElementName;
        @SchemaDescription("Smelting recipe element name. Defaults to <materialName>Smelting")
        @Nullable public String smeltingRecipeElementName;
        @SchemaDescription("Blasting recipe element name. Defaults to <materialName>Blasting")
        @Nullable public String blastingRecipeElementName;

        @SchemaDescription("Human-readable ore display name. Defaults to a readable form of oreElementName")
        @Nullable public String oreDisplayName;
        @SchemaDescription("Human-readable raw material display name. Defaults to a readable form of rawItemElementName")
        @Nullable public String rawItemDisplayName;
        @SchemaDescription("Human-readable processed material display name. Defaults to a readable form of processedItemElementName")
        @Nullable public String processedItemDisplayName;
        @SchemaDescription("Rarity applied to the ore and material items: COMMON, UNCOMMON, RARE, or EPIC")
        @Nullable public String materialRarity;
        @SchemaDescription("Creative tab datalist key for the ore block. Defaults to DECORATIONS")
        @Nullable public String oreCreativeTab;

        @SchemaDescription("Ore hardness. Defaults to 3")
        @Nullable public Double oreHardness;
        @SchemaDescription("Ore blast resistance. Defaults to 3")
        @Nullable public Double oreResistance;
        @SchemaDescription("Required vanilla tool tier: NONE, STONE, IRON, or DIAMOND. Defaults to STONE")
        @Nullable public String vanillaToolTier;
        @SchemaDescription("Whether the correct tool is required for drops. Defaults to true")
        @Nullable public Boolean requiresCorrectTool;
        @SchemaDescription("Minimum ore experience dropped when mined, from 0 to 1024. Defaults to 0")
        @Nullable public Integer oreXpAmountMin;
        @SchemaDescription("Maximum ore experience dropped when mined, from 0 to 1024. Defaults to oreXpAmountMin")
        @Nullable public Integer oreXpAmountMax;

        @SchemaDescription("Minimum raw material items dropped without Silk Touch, from 1 to 64. Defaults to 1")
        @Nullable public Integer rawDropCountMin;
        @SchemaDescription("Maximum raw material items dropped without Silk Touch, from 1 to 64. Defaults to rawDropCountMin")
        @Nullable public Integer rawDropCountMax;
        @SchemaDescription("Whether Fortune affects raw material drops. Defaults to true")
        @Nullable public Boolean affectedByFortune;
        @SchemaDescription("Whether explosion decay applies to raw material drops. Defaults to true")
        @Nullable public Boolean explosionDecay;
        @SchemaDescription("Whether Silk Touch drops the ore block instead of raw material. Defaults to true")
        @Nullable public Boolean silkTouchDropsOre;

        @SchemaDescription("Block tag that the ore can replace, such as stone_ore_replaceables or an existing workspace block tag. Defaults to stone_ore_replaceables")
        @Nullable public String targetTag;
        @SchemaDescription("Ore vein size from 1 to 64. Defaults to 9")
        @Nullable public Integer veinSize;
        @SchemaDescription("Discard chance when the ore is exposed to air, from 0 to 1. Defaults to 0")
        @Nullable public Double discardChanceOnAirExposure;
        @SchemaDescription("Ore vein placement attempts per chunk from 1 to 64. Defaults to 10")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Minimum absolute Y level from -2032 to 2031. Defaults to 0")
        @Nullable public Integer minY;
        @SchemaDescription("Maximum absolute Y level from -2032 to 2031. Defaults to 64")
        @Nullable public Integer maxY;
        @SchemaDescription("Height distribution: uniform or triangular. Defaults to uniform")
        @Nullable public String heightDistribution;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation")
        @Nullable public List<String> restrictionBiomes;

        @SchemaDescription("Whether to create a furnace smelting recipe from raw material to processed material. Defaults to true")
        @Nullable public Boolean createSmeltingRecipe;
        @SchemaDescription("Whether to create a blast-furnace recipe from raw material to processed material. Defaults to true")
        @Nullable public Boolean createBlastingRecipe;
        @SchemaDescription("Smelting experience reward from 0 to 256. Defaults to 0.7")
        @Nullable public Double smeltingXp;
        @SchemaDescription("Blasting experience reward from 0 to 256. Defaults to smeltingXp")
        @Nullable public Double blastingXp;
        @SchemaDescription("Smelting time in ticks from 0 to 1000000. Defaults to 200")
        @Nullable public Integer smeltingCookingTime;
        @SchemaDescription("Blasting time in ticks from 0 to 1000000. Defaults to 100")
        @Nullable public Integer blastingCookingTime;
    }

    public CreateOreMaterialTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_ore_material";
    }

    @Override public String getDescription() {
        return "Composes a custom ore block, raw material item, processed material item, block loot table, ore generation feature, and optional smelting/blasting recipes into one cohesive ore-material progression through MCreator's canonical schema-driven validation/generation pipelines. It validates generator support, textures, names, mining/drop/generation/cooking inputs, references, and collisions through the composed canonical helpers; creates elements in dependency order; verifies canonical wiring; rejects generators without complete ore-feature biome attachment before mutation; and rolls back all created elements atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeOreMaterial.createOreMaterial(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create ore material");
        } catch (Exception e) {
            return completedError("Failed to create ore material: " + e.getMessage());
        }
    }
}
