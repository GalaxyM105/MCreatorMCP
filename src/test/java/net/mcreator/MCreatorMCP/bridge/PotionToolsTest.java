package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PotionToolsTest {

    @Test public void createPotionToolSchemaAndMetadata() throws Exception {
        Method getName = CreatePotionTool.class.getDeclaredMethod("getName");
        Method getDescription = CreatePotionTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreatePotionTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreatePotionTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "potionName", "splashName", "lingeringName", "arrowName",
                "effects")) {
            assertNotNull(CreatePotionTool.Args.class.getField(field), field);
        }
        for (String field : List.of("effect", "duration", "infinite", "amplifier", "ambient", "showParticles")) {
            assertNotNull(CreatePotionTool.EffectSpec.class.getField(field), field);
        }
    }
}
