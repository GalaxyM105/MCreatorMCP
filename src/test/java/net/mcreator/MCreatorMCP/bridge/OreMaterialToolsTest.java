package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class OreMaterialToolsTest {

    @Test public void createOreMaterialToolSchemaAndMetadata() throws Exception {
        Method getName = CreateOreMaterialTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateOreMaterialTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateOreMaterialTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateOreMaterialTool.class.getDeclaredMethod("getDestructiveHint");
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
                "blastingXp", "smeltingCookingTime", "blastingCookingTime")) {
            assertNotNull(CreateOreMaterialTool.Args.class.getField(field), field);
        }
    }
}
