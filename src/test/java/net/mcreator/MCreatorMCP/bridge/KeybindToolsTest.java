package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class KeybindToolsTest {

    @Test public void createKeybindToolSchemaAndMetadata() throws Exception {
        Method getName = CreateKeybindTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateKeybindTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateKeybindTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateKeybindTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "triggerKey", "keyBindingName", "category", "onKeyPressed",
                "onKeyReleased", "pressCommand", "releaseCommand", "pressProcedureName", "releaseProcedureName")) {
            assertNotNull(CreateKeybindTool.Args.class.getField(field), field);
        }
    }
}
