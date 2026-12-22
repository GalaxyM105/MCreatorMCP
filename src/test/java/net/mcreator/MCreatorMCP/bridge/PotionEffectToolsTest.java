package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PotionEffectToolsTest {

    @Test public void createPotionEffectToolSchemaAndMetadata() throws Exception {
        Method getName = CreatePotionEffectTool.class.getDeclaredMethod("getName");
        Method getDescription = CreatePotionEffectTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreatePotionEffectTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreatePotionEffectTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "displayName", "iconTexture", "color", "particle",
                "onAddedSound", "instant", "category", "renderInInventory", "renderInHUD", "curedByHoney",
                "attributeModifiers")) {
            assertNotNull(CreatePotionEffectTool.Args.class.getField(field), field);
        }
        for (String field : List.of("attribute", "amount", "operation")) {
            assertNotNull(CreatePotionEffectTool.AttributeModifierSpec.class.getField(field), field);
        }
    }
}
