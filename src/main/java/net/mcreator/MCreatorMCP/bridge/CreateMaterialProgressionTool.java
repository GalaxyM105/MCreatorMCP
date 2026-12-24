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

public class CreateMaterialProgressionTool extends MCreatorMcpTool<CreateMaterialProgressionTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase base material name used for display text and derived element names")
        public String materialName;
        @SchemaDescription("Existing workspace block texture used for the ore, without .png")
        public String oreTexture;
        @SchemaDescription("Existing workspace item texture used for the raw material item, without .png")
        public String rawItemTexture;
        @SchemaDescription("Existing workspace item texture used for the processed crafting material, without .png")
        public String processedItemTexture;

        @SchemaDescription("Ore block element name. Defaults to <materialName>Ore")
        @Nullable public String oreElementName;
        @SchemaDescription("Raw material item element name. Defaults to Raw<materialName>")
        @Nullable public String rawItemElementName;
        @SchemaDescription("Processed material item element name. Defaults to <materialName>Ingot")
        @Nullable public String processedItemElementName;
        @SchemaDescription("Loot-table element name. Defaults to <materialName>OreLoot")
        @Nullable public String lootTableElementName;
        @SchemaDescription("Ore feature element name. Defaults to <materialName>OreFeature")
        @Nullable public String featureElementName;
        @SchemaDescription("Smelting recipe element name. Defaults to <materialName>Smelting")
        @Nullable public String smeltingRecipeElementName;
        @SchemaDescription("Blasting recipe element name. Defaults to <materialName>Blasting")
        @Nullable public String blastingRecipeElementName;

        @SchemaDescription("Human-readable ore display name")
        @Nullable public String oreDisplayName;
        @SchemaDescription("Human-readable raw material display name")
        @Nullable public String rawItemDisplayName;
        @SchemaDescription("Human-readable processed material display name")
        @Nullable public String processedItemDisplayName;
        @SchemaDescription("Rarity applied to the material and equipment: COMMON, UNCOMMON, RARE, or EPIC")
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

        @SchemaDescription("Block tag that the ore can replace. Defaults to stone_ore_replaceables")
        @Nullable public String targetTag;
        @SchemaDescription("Ore vein size from 1 to 64. Defaults to 9")
        @Nullable public Integer veinSize;
        @SchemaDescription("Discard chance when exposed to air, from 0 to 1. Defaults to 0")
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

        @SchemaDescription("Whether to create a furnace smelting recipe. Defaults to true")
        @Nullable public Boolean createSmeltingRecipe;
        @SchemaDescription("Whether to create a blast-furnace recipe. Defaults to true")
        @Nullable public Boolean createBlastingRecipe;
        @SchemaDescription("Smelting experience reward from 0 to 256. Defaults to 0.7")
        @Nullable public Double smeltingXp;
        @SchemaDescription("Blasting experience reward from 0 to 256. Defaults to smeltingXp")
        @Nullable public Double blastingXp;
        @SchemaDescription("Smelting time in ticks from 1 to 1000000. Defaults to 200")
        @Nullable public Integer smeltingCookingTime;
        @SchemaDescription("Blasting time in ticks from 1 to 1000000. Defaults to 100")
        @Nullable public Integer blastingCookingTime;

        @SchemaDescription("Whether to create armor from the processed material. Defaults to true")
        @Nullable public Boolean createArmor;
        @SchemaDescription("Whether to create tools from the processed material. Defaults to true")
        @Nullable public Boolean createTools;
        @SchemaDescription("Whether to create armor and tool crafting recipes. Defaults to true")
        @Nullable public Boolean includeEquipmentRecipes;
        @SchemaDescription("Hex RGB color used for generated armor and tool textures, such as #4CC9F0. Defaults to #6A5ACD")
        @Nullable public String equipmentColor;

        @SchemaDescription("Whether to create the helmet piece. Defaults to true")
        @Nullable public Boolean enableHelmet;
        @SchemaDescription("Whether to create the chestplate piece. Defaults to true")
        @Nullable public Boolean enableBody;
        @SchemaDescription("Whether to create the leggings piece. Defaults to true")
        @Nullable public Boolean enableLeggings;
        @SchemaDescription("Whether to create the boots piece. Defaults to true")
        @Nullable public Boolean enableBoots;
        @SchemaDescription("Human-readable armor display name")
        @Nullable public String armorDisplayName;
        @SchemaDescription("Armor texture template: Standard, Chainmail, or Leather")
        @Nullable public String armorTextureTemplate;
        @SchemaDescription("Armor creative tab datalist key. Defaults to COMBAT")
        @Nullable public String armorCreativeTab;
        @SchemaDescription("Armor durability multiplier from 0 to 1024. Defaults to 15")
        @Nullable public Integer armorMaxDamage;
        @SchemaDescription("Armor enchantability from 1 to 128000. Defaults to 9")
        @Nullable public Integer armorEnchantability;
        @SchemaDescription("Armor toughness from 0 to 1024. Defaults to 0")
        @Nullable public Double armorToughness;
        @SchemaDescription("Armor knockback resistance from 0 to 5. Defaults to 0")
        @Nullable public Double armorKnockbackResistance;
        @SchemaDescription("Whether armor is immune to fire. Defaults to false")
        @Nullable public Boolean armorImmuneToFire;

        @SchemaDescription("Whether to create a sword. Defaults to true")
        @Nullable public Boolean enableSword;
        @SchemaDescription("Whether to create a pickaxe. Defaults to true")
        @Nullable public Boolean enablePickaxe;
        @SchemaDescription("Whether to create an axe. Defaults to true")
        @Nullable public Boolean enableAxe;
        @SchemaDescription("Whether to create a shovel. Defaults to true")
        @Nullable public Boolean enableShovel;
        @SchemaDescription("Whether to create a hoe. Defaults to true")
        @Nullable public Boolean enableHoe;
        @SchemaDescription("Human-readable tool display name")
        @Nullable public String toolDisplayName;
        @SchemaDescription("Tool creative tab datalist key. Defaults to TOOLS")
        @Nullable public String toolCreativeTab;
        @SchemaDescription("Tool usage count/durability from 1 to 128000. Defaults to 450")
        @Nullable public Integer toolUsageCount;
        @SchemaDescription("Tool mining efficiency from 0 to 1024. Defaults to 6")
        @Nullable public Double toolEfficiency;
        @SchemaDescription("Tool enchantability from 1 to 128000. Defaults to 10")
        @Nullable public Integer toolEnchantability;
        @SchemaDescription("Tool harvest tier: WOOD, STONE, IRON, DIAMOND, GOLD, or NETHERITE. Defaults to IRON")
        @Nullable public String toolBlockDropsTier;
        @SchemaDescription("Whether tools are immune to fire. Defaults to false")
        @Nullable public Boolean toolImmuneToFire;
    }

    public CreateMaterialProgressionTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_material_progression";
    }

    @Override public String getDescription() {
        return "Composes a mineable ore, raw/processed material items, loot, world generation, smelting/blasting, armor, tools, and crafting recipes into one cohesive mine-smelt-craft-equip progression through MCreator's canonical schema-driven validation/generation pipelines. It prevalidates derived names, textures, generator support, equipment artifacts, and collisions before mutation; creates elements in dependency order; verifies canonical cross-references; and rolls back created elements, generated equipment textures, and owned repair tags atomically on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeMaterialProgression.createMaterialProgression(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create material progression");
        } catch (Exception e) {
            return completedError("Failed to create material progression: " + e.getMessage());
        }
    }
}
