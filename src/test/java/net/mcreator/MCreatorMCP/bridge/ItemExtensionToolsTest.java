package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class ItemExtensionToolsTest {

    @Test public void createItemExtensionToolSchemaAndMetadata() throws Exception {
        Method getName = CreateItemExtensionTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateItemExtensionTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateItemExtensionTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateItemExtensionTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "item", "enableFuel", "fuelBurnTime", "fuelPowerProcedure",
                "fuelSuccessCondition", "compostLayerChance", "hasDispenseBehavior", "dispenseSuccessCondition",
                "dispenseResultItemstack")) {
            assertNotNull(CreateItemExtensionTool.Args.class.getField(field), field);
        }
    }
}
