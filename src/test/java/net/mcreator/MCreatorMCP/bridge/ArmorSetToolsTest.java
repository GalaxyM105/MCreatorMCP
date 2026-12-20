package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorSetToolsTest {

    @Test
    void createArmorSetExposesTypedMutationMetadata() throws Exception {
        CreateArmorSetTool tool = new CreateArmorSetTool(() -> null);

        assertEquals("mcpext_create_armor_set", tool.getName());
        assertTrue(tool.getDescription().contains("armor set"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateArmorSetTool.Args.class.getField("setName"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("material"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("textureTemplate"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("color"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("includeRecipes"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("enableHelmet"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("enableBody"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("enableLeggings"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("enableBoots"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("maxDamage"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("damageValueHelmet"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("damageValueBody"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("damageValueLeggings"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("damageValueBoots"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("enchantability"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("toughness"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("knockbackResistance"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("equipSound"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("rarity"));
        assertNotNull(CreateArmorSetTool.Args.class.getField("immuneToFire"));
    }
}
