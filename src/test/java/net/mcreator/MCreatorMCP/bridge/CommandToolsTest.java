package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CommandToolsTest {

    @Test public void createCommandToolSchemaAndMetadata() throws Exception {
        Method getName = CreateCommandTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateCommandTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateCommandTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateCommandTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "commandName", "type", "permissionLevel", "procedure",
                "actionCommand", "procedureName")) {
            assertNotNull(CreateCommandTool.Args.class.getField(field), field);
        }
    }
}
