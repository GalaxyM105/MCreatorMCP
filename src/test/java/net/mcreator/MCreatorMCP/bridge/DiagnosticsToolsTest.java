package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiagnosticsToolsTest {

    @Test
    void validateWorkspaceExposesHonestMutationMetadata() {
        ValidateWorkspaceTool tool = new ValidateWorkspaceTool(() -> null);

        assertEquals("mcpext_validate_workspace", tool.getName());
        assertTrue(tool.getDescription().contains("automatic corrections"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void validateElementExposesTypedMutationMetadata() {
        ValidateElementTool tool = new ValidateElementTool(() -> null);

        assertEquals("mcpext_validate_element", tool.getName());
        assertTrue(tool.getDescription().contains("one mod element"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void regenerateCodeExposesDestructiveMutationMetadata() {
        RegenerateCodeTool tool = new RegenerateCodeTool(() -> null);

        assertEquals("mcpext_regenerate_code", tool.getName());
        assertTrue(tool.getDescription().contains("without starting a Gradle build"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void diagnoseBuildErrorsExposesReadOnlyTypedMetadata() {
        DiagnoseBuildErrorsTool tool = new DiagnoseBuildErrorsTool(() -> null);

        assertEquals("mcpext_diagnose_build_errors", tool.getName());
        assertTrue(tool.getDescription().contains("categorized errors"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }
}
