package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class VillagerTradeToolsTest {

    @Test public void createVillagerTradeToolSchemaAndMetadata() throws Exception {
        Method getName = CreateVillagerTradeTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateVillagerTradeTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateVillagerTradeTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateVillagerTradeTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "profession", "trades")) {
            assertNotNull(CreateVillagerTradeTool.Args.class.getField(field), field);
        }
        for (String field : List.of("price1", "countPrice1", "price2", "countPrice2", "offer", "countOffer",
                "level", "maxTrades", "xp", "priceMultiplier")) {
            assertNotNull(CreateVillagerTradeTool.TradeSpec.class.getField(field), field);
        }
    }
}
