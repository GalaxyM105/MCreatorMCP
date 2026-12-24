package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PaintingToolsTest {

    @Test public void createPaintingToolSchemaAndMetadata() throws Exception {
        Method getName = CreatePaintingTool.class.getDeclaredMethod("getName");
        Method getDescription = CreatePaintingTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreatePaintingTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreatePaintingTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "texture", "width", "height", "title", "author",
                "primaryColor", "secondaryColor")) {
            assertNotNull(CreatePaintingTool.Args.class.getField(field), field);
        }
    }
}
