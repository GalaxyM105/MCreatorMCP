package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class VillagerEconomyToolsTest {

    @Test public void createVillagerEconomyToolSchemaAndMetadata() throws Exception {
        Method getName = CreateVillagerEconomyTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateVillagerEconomyTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateVillagerEconomyTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateVillagerEconomyTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("economyName", "currencyItemName", "currencyTexture", "currencyDisplayName",
                "currencyRarity", "currencyStackSize", "professionName", "professionDisplayName", "pointOfInterest",
                "actionSound", "hat", "professionColor", "tradeElementName", "trades")) {
            assertNotNull(CreateVillagerEconomyTool.Args.class.getField(field), field);
        }
    }
}
