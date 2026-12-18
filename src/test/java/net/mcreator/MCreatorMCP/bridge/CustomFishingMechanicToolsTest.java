package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomFishingMechanicToolsTest {

    @Test
    void createCustomFishingMechanicExposesTypedMutationMetadata() throws Exception {
        CreateCustomFishingMechanicTool tool = new CreateCustomFishingMechanicTool(() -> null);

        assertEquals("mcpext_create_custom_fishing_mechanic", tool.getName());
        assertTrue(tool.getDescription().contains("custom fishing mechanic"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("mechanicName"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("rodName"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("displayName"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("targetFluid"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("catches"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("lootTable"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("waitTimeMin"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("biteWindowMax"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("reelPullMultiplier"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("durability"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("enchantability"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("enchantments"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("castSound"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("trackingParticle"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("texture"));
        assertNotNull(CreateCustomFishingMechanicTool.Args.class.getField("overwrite"));
        assertNotNull(CreateCustomFishingMechanicTool.CatchEntry.class.getField("item"));
        assertNotNull(CreateCustomFishingMechanicTool.CatchEntry.class.getField("weight"));
        assertNotNull(CreateCustomFishingMechanicTool.CatchEntry.class.getField("count"));
        assertNotNull(CreateCustomFishingMechanicTool.EnchantmentEntry.class.getField("enchantment"));
        assertNotNull(CreateCustomFishingMechanicTool.EnchantmentEntry.class.getField("level"));
    }
}
