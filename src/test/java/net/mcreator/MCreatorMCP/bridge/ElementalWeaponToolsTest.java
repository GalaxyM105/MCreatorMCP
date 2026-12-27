package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementalWeaponToolsTest {

    @Test
    void createElementalWeaponSchemaExposesCanonicalInputs() throws Exception {
        CreateElementalWeaponTool tool = new CreateElementalWeaponTool(() -> null);

        assertEquals("mcpext_create_elemental_weapon", tool.getName());
        assertTrue(tool.getDescription().contains("schema-driven generated-JSON pipeline"));
        assertTrue(tool.getDescription().contains("damage-type"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("elementName"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("texture"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("displayName"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("element"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("damageTypeName"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("procedureName"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("effectDamage"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("fireSeconds"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("frozenTicks"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("visualOnlyLightning"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("spawnParticles"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("particle"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("rarity"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("creativeTab"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("usageCount"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("damageVsEntity"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("attackSpeed"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("normalDeathMessage"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("itemDeathMessage"));
        assertNotNull(CreateElementalWeaponTool.Args.class.getField("playerDeathMessage"));
    }

}
