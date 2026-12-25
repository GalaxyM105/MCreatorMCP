package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ArmorTrimToolsTest {

    @Test public void createArmorTrimToolSchemaAndMetadata() throws Exception {
        Method getName = CreateArmorTrimTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateArmorTrimTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateArmorTrimTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateArmorTrimTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "name", "item", "armorTextureFile")) {
            assertNotNull(CreateArmorTrimTool.Args.class.getField(field), field);
        }
    }
}
