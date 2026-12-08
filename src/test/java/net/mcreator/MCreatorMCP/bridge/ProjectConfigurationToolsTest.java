package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectConfigurationToolsTest {

    @Test
    void addGradleDependencyExposesTypedMutationMetadata() {
        AddGradleDependencyTool tool = new AddGradleDependencyTool(() -> null);

        assertEquals("mcpext_add_gradle_dependency", tool.getName());
        assertTrue(tool.getDescription().contains("Maven dependency"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void editAccessTransformerExposesTypedMutationMetadata() {
        EditAccessTransformerTool tool = new EditAccessTransformerTool(() -> null);

        assertEquals("mcpext_edit_access_transformer", tool.getName());
        assertTrue(tool.getDescription().contains("accesstransformer.cfg"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void editServerPropertiesExposesTypedMutationMetadata() {
        EditServerPropertiesTool tool = new EditServerPropertiesTool(() -> null);

        assertEquals("mcpext_edit_server_properties", tool.getName());
        assertTrue(tool.getDescription().contains("server.properties"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void addMixinStubExposesTypedMutationMetadata() {
        AddMixinStubTool tool = new AddMixinStubTool(() -> null);

        assertEquals("mcpext_add_mixin_stub", tool.getName());
        assertTrue(tool.getDescription().contains("Mixin class stub"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }
}
