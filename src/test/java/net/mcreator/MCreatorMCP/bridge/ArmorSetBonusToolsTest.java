package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ArmorSetBonusToolsTest {

    @Test
    void createArmorSetBonusExposesTypedMetadata() {
        CreateArmorSetBonusTool tool = new CreateArmorSetBonusTool(() -> null);

        assertEquals("mcpext_create_armor_set_bonus", tool.getName());
        assertTrue(tool.getDescription().contains("full-armor-set bonus"));
        assertTrue(tool.getDescription().contains("rolls back procedure creation"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void bonusXmlChecksRequiredSlotsAndChainsActions() {
        String xml = BridgeArmorSetBonus.buildBonusXml("SolarArmor", List.of("helmet", "body", "leggings", "boots"),
                true, "HEALTH_BOOST", 1, 60, true, true, "FLAME", 0.25, 0.5, 0.25, 0.02, 3);

        assertTrue(xml.contains("no_ext_trigger"));
        assertTrue(xml.contains("type=\"entity_get_armor_slot_item\""));
        assertTrue(xml.contains("<field name=\"NUM\">3</field>"));
        assertTrue(xml.contains("<field name=\"NUM\">2</field>"));
        assertTrue(xml.contains("<field name=\"NUM\">1</field>"));
        assertTrue(xml.contains("<field name=\"NUM\">0</field>"));
        assertTrue(xml.contains("<field name=\"value\">CUSTOM:SolarArmor.helmet</field>"));
        assertTrue(xml.contains("<field name=\"value\">CUSTOM:SolarArmor.body</field>"));
        assertTrue(xml.contains("<field name=\"value\">CUSTOM:SolarArmor.legs</field>"));
        assertTrue(xml.contains("<field name=\"value\">CUSTOM:SolarArmor.boots</field>"));
        assertTrue(xml.contains("type=\"logic_binary_ops\""));
        assertTrue(xml.contains("<field name=\"OP\">AND</field>"));
        assertTrue(xml.contains("type=\"logic_negate\""));
        assertTrue(xml.contains("type=\"entity_haspotioneffect\""));
        assertTrue(xml.contains("type=\"entity_potioneffectlevel\""));
        assertTrue(xml.contains("type=\"entity_potioneffectremaining\""));
        assertTrue(xml.contains("type=\"math_binary_ops\""));
        assertTrue(xml.contains("<field name=\"OP\">LT</field>"));
        assertTrue(xml.contains("<field name=\"OP\">LTE</field>"));
        assertTrue(xml.contains("<field name=\"OP\">EQ</field>"));
        assertTrue(xml.contains("type=\"entity_add_potion\""));
        assertTrue(xml.contains("<field name=\"potion\">HEALTH_BOOST</field>"));
        assertTrue(xml.contains("<field name=\"particle\">FLAME</field>"));
        assertTrue(xml.contains("<next><block type=\"spawn_particle_multi\">"));
    }

    @Test
    void bonusXmlNaturalExpiryOmitsPreExpiryRefresh() {
        String xml = BridgeArmorSetBonus.buildBonusXml("SolarArmor", List.of("helmet"), true, "WITHER", 4, 3,
                false, false, null, 0, 0, 0, 0, 1);

        assertTrue(xml.contains("type=\"entity_haspotioneffect\""));
        assertTrue(xml.contains("type=\"entity_potioneffectlevel\""));
        assertTrue(xml.contains("type=\"entity_add_potion\""));
        assertFalse(xml.contains("type=\"entity_potioneffectremaining\""));
        assertFalse(xml.contains("<field name=\"OP\">LTE</field>"));
        assertFalse(xml.contains("<field name=\"OP\">EQ</field>"));
    }

    @Test
    void bonusXmlSupportsParticleOnlyAndAliasesCustomValues() {
        String xml = BridgeArmorSetBonus.buildBonusXml("Escape<Armor", List.of("body"), false, null, 0, 0,
                false, true, "CUSTOM:Sparkle", 0.25, 0, 0.25, 0.02, 3);

        assertFalse(xml.contains("entity_add_potion"));
        assertTrue(xml.contains("<field name=\"value\">CUSTOM:Escape&lt;Armor.body</field>"));
        assertTrue(xml.contains("<field name=\"particle\">CUSTOM:Sparkle</field>"));
        assertTrue(xml.contains("<field name=\"NUM\">0.25</field>"));
        assertTrue(xml.contains("<field name=\"NUM\">0.02</field>"));
    }

    @Test
    void bonusXmlRejectsNoActions() {
        assertThrows(IllegalArgumentException.class, () -> BridgeArmorSetBonus.buildBonusXml("SolarArmor",
                List.of("helmet"), false, null, 0, 0, false, false, null, 0, 0, 0, 0, 1));
    }
}
