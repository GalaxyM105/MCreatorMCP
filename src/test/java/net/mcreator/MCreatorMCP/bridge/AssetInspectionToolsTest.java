package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AssetInspectionToolsTest {

    @Test
    void getAssetMetadataExposesTypedReadOnlyMetadata() {
        GetAssetMetadataTool tool = new GetAssetMetadataTool(() -> null);

        assertEquals("mcpext_get_asset_metadata", tool.getName());
        assertTrue(tool.getDescription().contains("canonical metadata"));
        assertTrue(tool.getDescription().contains("armor layer pairs"));
        assertTrue(tool.getDescription().contains("texture mappings"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void validateModelExposesTypedReadOnlyMetadata() {
        ValidateModelTool tool = new ValidateModelTool(() -> null);

        assertEquals("mcpext_validate_model", tool.getName());
        assertTrue(tool.getDescription().contains("JSON validation"));
        assertTrue(tool.getDescription().contains("simple-cuboid conversion compatibility"));
        assertTrue(tool.getDescription().contains("without modifying the workspace"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }
}
