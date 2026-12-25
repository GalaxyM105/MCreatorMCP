package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class SpecialEntityToolsTest {

    @Test public void createSpecialEntityToolSchemaAndMetadata() throws Exception {
        Method getName = CreateSpecialEntityTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateSpecialEntityTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateSpecialEntityTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateSpecialEntityTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "entityType", "displayName", "entityTexture", "itemTexture",
                "primaryColor", "secondaryColor", "creativeTab", "creativeTabs", "rarity", "onTickUpdate",
                "onPlayerCollidesWith")) {
            assertNotNull(CreateSpecialEntityTool.Args.class.getField(field), field);
        }
    }
}
