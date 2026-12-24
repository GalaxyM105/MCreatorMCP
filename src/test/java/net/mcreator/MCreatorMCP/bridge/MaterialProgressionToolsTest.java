package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class MaterialProgressionToolsTest {

    @Test public void createMaterialProgressionToolSchemaAndMetadata() throws Exception {
        Method getName = CreateMaterialProgressionTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateMaterialProgressionTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateMaterialProgressionTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateMaterialProgressionTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("materialName", "oreTexture", "rawItemTexture", "processedItemTexture",
                "oreElementName", "rawItemElementName", "processedItemElementName", "lootTableElementName",
                "featureElementName", "smeltingRecipeElementName", "blastingRecipeElementName", "oreDisplayName",
                "rawItemDisplayName", "processedItemDisplayName", "materialRarity", "oreCreativeTab", "oreHardness",
                "oreResistance", "vanillaToolTier", "requiresCorrectTool", "oreXpAmountMin", "oreXpAmountMax",
                "rawDropCountMin", "rawDropCountMax", "affectedByFortune", "explosionDecay", "silkTouchDropsOre",
                "targetTag", "veinSize", "discardChanceOnAirExposure", "countPerChunk", "minY", "maxY",
                "heightDistribution", "restrictionBiomes", "createSmeltingRecipe", "createBlastingRecipe", "smeltingXp",
                "blastingXp", "smeltingCookingTime", "blastingCookingTime", "createArmor", "createTools",
                "includeEquipmentRecipes", "equipmentColor", "enableHelmet", "enableBody", "enableLeggings",
                "enableBoots", "armorDisplayName", "armorTextureTemplate", "armorCreativeTab", "armorMaxDamage",
                "armorEnchantability", "armorToughness", "armorKnockbackResistance", "armorImmuneToFire",
                "enableSword", "enablePickaxe", "enableAxe", "enableShovel", "enableHoe", "toolDisplayName",
                "toolCreativeTab", "toolUsageCount", "toolEfficiency", "toolEnchantability", "toolBlockDropsTier",
                "toolImmuneToFire")) {
            assertNotNull(CreateMaterialProgressionTool.Args.class.getField(field), field);
        }
    }
}
