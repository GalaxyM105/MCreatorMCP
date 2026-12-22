package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class EnchantmentToolsTest {

    @Test public void createEnchantmentToolSchemaAndMetadata() throws Exception {
        Method getName = CreateEnchantmentTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateEnchantmentTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateEnchantmentTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateEnchantmentTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "displayName", "weight", "anvilCost", "maxLevel",
                "supportedSlots", "damageModifier", "supportedItems", "incompatibleEnchantments", "treasure",
                "curse", "generateInLootTables", "villagerTrade")) {
            assertNotNull(CreateEnchantmentTool.Args.class.getField(field), field);
        }
    }
}
