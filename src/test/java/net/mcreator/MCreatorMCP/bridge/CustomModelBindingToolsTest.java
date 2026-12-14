package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CustomModelBindingToolsTest {

    @Test
    void bindCustomModelExposesTypedNonDestructiveMetadata() {
        BindCustomModelTool tool = new BindCustomModelTool(() -> null);

        assertEquals("mcpext_bind_custom_model", tool.getName());
        assertTrue(tool.getDescription().contains("generated-JSON validation/update pipeline"));
        assertTrue(tool.getDescription().contains("does not import or copy model files"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void resourceModelNamesAreFlatCanonicalNames() {
        assertEquals("shrine_core", BridgeCustomModelBinding.normalizeResourceModelName("shrine_core", "json"));
        assertEquals("shrine_core", BridgeCustomModelBinding.normalizeResourceModelName("shrine_core.json", "json"));
        assertEquals("shrine_obj", BridgeCustomModelBinding.normalizeResourceModelName("shrine_obj.obj", "obj"));
        assertEquals("_lantern", BridgeCustomModelBinding.normalizeResourceModelName("_lantern", "json"));
        assertEquals("-lantern", BridgeCustomModelBinding.normalizeResourceModelName("-lantern", "json"));
        assertEquals(".lantern", BridgeCustomModelBinding.normalizeResourceModelName(".lantern", "json"));

        assertThrows(IllegalArgumentException.class,
                () -> BridgeCustomModelBinding.normalizeResourceModelName("nested/model", "json"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeCustomModelBinding.normalizeResourceModelName("UpperCase", "json"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeCustomModelBinding.normalizeResourceModelName("shrine.geo", "json"));
        assertThrows(IllegalArgumentException.class,
                () -> BridgeCustomModelBinding.normalizeResourceModelName("shrine.geo.json", "json"));
    }

    @Test
    void javaModelNamesUseCanonicalImportedClassNames() {
        assertEquals("ModelShrineCore", BridgeCustomModelBinding.normalizeJavaModelName("ModelShrineCore"));
        assertEquals("ModelShrineCore", BridgeCustomModelBinding.normalizeJavaModelName("ModelShrineCore.java"));

        assertThrows(IllegalArgumentException.class, () -> BridgeCustomModelBinding.normalizeJavaModelName("shrine_core"));
        assertThrows(IllegalArgumentException.class, () -> BridgeCustomModelBinding.normalizeJavaModelName("nested/ModelShrine"));
    }

    @Test
    void onlyVanillaParentsUseBuiltinInheritedTextureContracts() {
        assertTrue(BridgeCustomModelBinding.isVanillaModelParent("block/cube"));
        assertTrue(BridgeCustomModelBinding.isVanillaModelParent("minecraft:block/cube"));
        assertTrue(BridgeCustomModelBinding.isVanillaModelParent(":block/cube"));
        assertFalse(BridgeCustomModelBinding.isVanillaModelParent("examplemod:block/cube"));
        assertFalse(BridgeCustomModelBinding.isVanillaModelParent("compat20263:custom/cube"));
    }

    @Test
    void textureMappingValidationIsExplicitForTexturedModelsOnly() {
        assertEquals("default", BridgeCustomModelBinding.normalizeTextureMapping(null, false));
        assertEquals("alt", BridgeCustomModelBinding.normalizeTextureMapping("alt", false));
        assertNull(BridgeCustomModelBinding.normalizeTextureMapping(null, true));

        assertThrows(IllegalArgumentException.class, () -> BridgeCustomModelBinding.normalizeTextureMapping("Alt", false));
        assertThrows(IllegalArgumentException.class, () -> BridgeCustomModelBinding.normalizeTextureMapping("default", true));
    }
}
