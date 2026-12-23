package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class VillagerProfessionToolsTest {

    @Test public void createVillagerProfessionToolSchemaAndMetadata() throws Exception {
        Method getName = CreateVillagerProfessionTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateVillagerProfessionTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateVillagerProfessionTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateVillagerProfessionTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "displayName", "pointOfInterest", "actionSound", "hat",
                "professionTexture", "zombifiedProfessionTexture", "color")) {
            assertNotNull(CreateVillagerProfessionTool.Args.class.getField(field), field);
        }
    }
}
