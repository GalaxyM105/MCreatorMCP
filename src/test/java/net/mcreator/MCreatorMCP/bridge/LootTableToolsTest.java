package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class LootTableToolsTest {

    @Test public void createLootTableToolSchemaAndMetadata() throws Exception {
        Method getName = CreateLootTableTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateLootTableTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateLootTableTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateLootTableTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "name", "namespace", "type", "lootTableToModify", "pools")) {
            assertNotNull(CreateLootTableTool.Args.class.getField(field), field);
        }
        for (String field : List.of("minRolls", "maxRolls", "hasBonusRolls", "minBonusRolls", "maxBonusRolls",
                "entries")) {
            assertNotNull(CreateLootTableTool.PoolSpec.class.getField(field), field);
        }
        for (String field : List.of("item", "weight", "minCount", "maxCount", "minEnchantmentLevel",
                "maxEnchantmentLevel", "affectedByFortune", "explosionDecay", "silkTouchMode")) {
            assertNotNull(CreateLootTableTool.EntrySpec.class.getField(field), field);
        }
    }
}
